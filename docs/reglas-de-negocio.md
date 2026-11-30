# Reglas de Negocio, Auditoría y Notificaciones — ATLAS Backend

Este documento reúne las reglas de dominio principales implementadas en los servicios de ATLAS, los procesos automáticos y los eventos que disparan auditoría o correos electrónicos.

---

## 1. Ciclo de vida de un Cargo (`CargoService`)

Un cargo representa una plaza docente dentro de una `Unidad` académica con una `Categoria`, `Dedicacion`, `Caracter` y `Origen`.

```mermaid
stateDiagram-v2
    [*] --> Libre : "Alta de cargo / Subcargo"
    Libre --> Asignado : "Designación o vinculación"
    Asignado --> Licencia : "Licencia activa"
    Licencia --> Asignado : "Vencimiento de licencia"
    Libre --> Dado_de_baja : "Baja lógica (Admin Global)"
    Asignado --> Dado_de_baja : "Baja lógica (Admin Global)"
```

### Reglas clave
- **Alta (`POST /api/cargos`)**: nace siempre en estado `Libre`. El `codigo` debe ser único. Si el usuario es `Admin de Unidad`, solo puede crear cargos en su propia unidad.
- **Modificación (`PUT /api/cargos/{id}`)**: registra en `cambios` cada campo modificado (`fechaCreacion`, `origen`, `caracter`, `categoria`, `dedicacion`).
- **Subdivisión (`POST /api/cargos/subdividir`)**: permite dividir un cargo origen en subcargos (referenciados por `cargo_origen_division`), creando los nuevos subcargos en estado `Libre` y actualizando las `horasOcupadas` del cargo padre.
- **Baja lógica (`PATCH /api/cargos/{id}/baja`)**: exclusiva de `ADMIN_GLOBAL`. Cambia el estado a `Dado de baja` (los listados activos excluyen `estado = 'Dado de baja'`).

---

## 2. Designaciones, Funciones y Vencimientos (`DesignacionService`, `FuncionService`)

### Alta y vinculación
- **Registro (`POST /api/designaciones`)**:
  - No se permite duplicar el mismo `nroResolucion` para el mismo docente.
  - Si se informa `fechaFin`, no puede ser anterior a `fechaInicio`.
  - Si incluye `cargoId`, valida que el `Admin de Unidad` pertenezca a la unidad del cargo, cambia el cargo a `Asignado`, marca la designación como `Activo` y pasa al docente a estado `Activo`.
- **Vinculación posterior (`PATCH /api/designaciones/{id}/cargo`)**: asocia un cargo libre a una designación existente y actualiza el cargo a `Asignado`.
- **Asignación de funciones (`POST /api/cargos/{cargoId}/funciones`)**: `FuncionService` asigna funciones (materia + horas + tipo) al cargo, actualiza las horas ocupadas, asegura que el docente quede `Activo` y dispara la notificación completa por correo.

### Redesignación (`POST /api/designaciones/{id}/redesignar`)
- Marca la designación origen como `Renovada`.
- Crea una nueva designación en estado `Activa`, reasigna el cargo (`Asignado`), actualiza funciones si corresponde y mantiene al docente en estado `Activo`.
- Registra la operación en auditoría (`cambios`).

### Alertas de vencimiento (`GET /api/designaciones/vencimientos` y `/resumen`)
`DesignacionService` define dos umbrales constantes para clasificar vencimientos próximos:
- **Próximo a vencer**: `UMBRAL_VENCIMIENTO_DIAS = 30` días.
- **Crítico**: `UMBRAL_CRITICO_DIAS = 7` días.

---

## 3. Licencias y sincronización automática (`LicenciaService`, `LicenciaExpirationService`)

### Definición unificada de licencia activa vs. vencida
Para evitar inconsistencias entre el dashboard (`/api/inicio/mapa-docente`), el listado de docentes (`/api/docentes`) y el listado de licencias (`/api/licencias`), `LicenciaExpirationService` centraliza la regla:

- **Fecha efectiva de fin**: `COALESCE(fechaFin, fechaFinEstim)` (`fechaFin` tiene prioridad; si es nula, se usa `fechaFinEstim`).
- **Licencia activa en una fecha `today`**:
  1. La designación asociada está en estado `Licencia`.
  2. `fechaInicio <= today`.
  3. La fecha efectiva de fin es nula o `today <= fechaFinEfectiva`.
- **Licencia vencida**: tiene fecha efectiva de fin y `fechaFinEfectiva < today`.

### Sincronización automática
`LicenciaExpirationService.sincronizarLicenciasVencidas()` corre automáticamente en dos momentos:
1. **Al iniciar la aplicación** (`ApplicationReadyEvent`), controlado por `atlas.licencias.sync-on-startup` (por defecto `true`; desactivado en tests).
2. **Diariamente por cron** (`@Scheduled`), configurado en `atlas.licencias.expiration-cron` (por defecto `0 5 0 * * *`, a las 00:05).

Cuando todas las licencias de una designación en estado `Licencia` están vencidas (y no hay ninguna activa):
- La `Designacion` vuelve a `Activo`.
- Los `Cargo` vinculados que estén en estado `Licencia` vuelven a `Asignado`.
- El `Docente` vuelve a `Activo` si no tiene ninguna otra licencia activa en otra designación.

---

## 4. Renuncias y Subrogancias

- **`renuncia`** (`Renuncia`, `MotivoRenuncia`, `RenunciaService`): modela la finalización anticipada de una designación con número de resolución, fecha de presentación, fecha efectiva y motivo.
- **`subrogancia`** (`Subrogancia`, `SubroganciaService`): modela coberturas temporales sobre un `Cargo` con número de resolución y período (`fechaInicio` / `fechaFin`).

*(Actualmente ambos módulos cuentan con capa de entidad, repositorio y servicio preparados para exposición o integración en flujos de trámites).*

---

## 5. Auditoría de operaciones (`CambioService`)

Toda operación relevante de escritura registra uno o más eventos en la tabla `cambios` con:
- **Tipo de operación (`TipoOperacion`)**: `ALTA`, `MODIFICACION` o `BAJA`.
- **Qué cambió**: `tablaAfectada`, `campoAfectado`, `valorAnterior`, `valorNuevo`.
- **Contexto**: `fechaHora`, `usuario` responsable, `usuarioAfectado` (opcional) y `unidad` académica (opcional, usada para filtrar visibilidad de `Admin de Unidad`).

Ejemplos auditados: alta/modificación/subdivisión/baja de cargos, alta/vinculación/redesignación de designaciones, asignación de funciones, y altas/modificaciones/bajas de usuarios, materias y cátedras.

El historial se consulta paginado con filtros dinámicos (`CambioSpecification`) en `GET /api/cambios` y se exporta en PDF o Excel en `GET /api/cambios/exportar`.

---

## 6. Notificaciones por correo (`EmailService`)

Todos los correos se envían de forma **asíncrona** (`@Async`) mediante `JavaMailSender` para no bloquear las respuestas HTTP. Los eventos que disparan correos son:

| Evento | Método en `EmailService` | Contenido principal |
| :--- | :--- | :--- |
| Reseteo de contraseña (autogestión o por Admin Global) | `sendProvisionalPassword` | Contraseña provisoria con validez de 24 hs. |
| Alta de usuario (`AdminGlobal`, `AdminUnidad`, `Auditor`, `Docente`) | `sendWelcomeAdminGlobal`, `sendWelcomeAdminUnidad`, `sendWelcomeAuditor`, `sendWelcomeDocente` | Bienvenida según rol + contraseña provisoria (24 hs). |
| Aprobación de designación simple | `sendDesignacionNotification` | Número de resolución y fechas de vigencia. |
| Confirmación de designación completa con funciones | `sendDesignacionCompletaNotification` | Resolución, fechas, cargo, unidad, dedicación, horas ocupadas y detalle de funciones/materias asignadas. |

---

## 7. Exportaciones (`ExportService`)

Los listados principales (`/api/docentes/exportar`, `/api/cargos/exportar`, `/api/licencias/exportar`, `/api/designaciones/vencimientos/exportar`, `/api/usuarios/exportar`, `/api/cambios/exportar`) admiten el parámetro `formato=pdf` o `formato=xlsx`, aplicando los mismos filtros y restricciones por unidad que los listados en pantalla.
