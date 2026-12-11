# Open Questions Document — RF-12

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-01: Estado de la licencia y alcance de la condición "no tener otra licencia activa"

**Context:** Actualmente la tabla `licencias` (`init-atlas-db.sql`) no posee una columna `licencia_estado`; el sistema infiere si una licencia está activa consultando `designacion_estado_actual = 'Licencia'` y el rango de fechas. Sin embargo, RF-12 crea una *solicitud* que queda pendiente de aprobación/rechazo por administración. Si no se define el nuevo campo de estado ni si una solicitud `PENDIENTE` también bloquea nuevas solicitudes (y si el bloqueo es por docente o por designación), la validación principal de RF-12 quedará ambigua y podría corromper `GET /api/licencias`.

**Options:**

- [x] **A)** Agregar `licencia_estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'` (`PENDIENTE`, `APROBADA`, `RECHAZADA`, `FINALIZADA`) y bloquear una nueva solicitud si el **docente** tiene cualquier licencia `APROBADA` vigente **o** `PENDIENTE` (en cualquiera de sus designaciones).
- [ ] **B)** Agregar `licencia_estado` igual que en A, pero bloquear únicamente si la **designación seleccionada** tiene una licencia `APROBADA` vigente o `PENDIENTE` (permitiendo licencias independientes en otras designaciones del mismo docente).
- [ ] **C)** Agregar `licencia_estado` igual que en A, pero bloquear solo si existe una licencia `APROBADA` vigente (permitiendo múltiples solicitudes `PENDIENTE` simultáneas).

- [ ] **Other:** ______

**Notes:**

---

### B2 — spec-01: Persistencia de "Observaciones o comentarios"

**Context:** El requerimiento lista `"Observaciones o comentarios"` como campo de entrada, pero la tabla `licencias` en `init-atlas-db.sql` y la entidad `Licencia.java` no tienen ninguna columna para almacenar observaciones. Sin definir dónde persistirlo, el dato se perdería al crear la solicitud.

**Options:**

- [x] **A)** Agregar la columna `licencia_observaciones VARCHAR(500)` (nullable) a la tabla `licencias` y el campo `observaciones` a `Licencia.java`.
- [ ] **B)** Agregar la columna `licencia_observaciones TEXT` (nullable) a la tabla `licencias` sin límite fijo de 500 caracteres.
- [ ] **C)** Almacenar las observaciones únicamente en `tramites.tramite_descripcion` (sin modificar la tabla `licencias`).

- [ ] **Other:** ______

**Notes:**

---

### B3 — spec-01: Datos del docente y cargo en el formulario de entrada

**Context:** El requerimiento enumera como entrada: `N° de Legajo`, `Apellido y Nombre`, `Departamento/Centro/Instituto`, `Categoría`, `Dedicación` y `Carácter`. En el modelo de datos actual, todos estos datos ya existen en `Docente`, `Designacion` y `Cargo`. Aceptarlos como texto libre desde el cliente permitiría inconsistencias o suplantación de datos.

**Options:**

- [x] **A)** Derivar todos esos datos automáticamente en el backend a partir del `Docente` autenticado y el `designacionId` seleccionado (el frontend los muestra precargados en modo solo lectura).
- [ ] **B)** Derivarlos del `Docente` autenticado y un `cargoId` seleccionado (en lugar de `designacionId`), resolviendo la `Designacion` a partir del `Cargo`.
- [ ] **C)** Recibirlos en el payload y validarlos contra los datos persistidos en BD, rechazando con `400 Bad Request` si no coinciden.

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-01: Validación de `cantidadDias`, `fechaFin` y tope de `motivos_licencias.motivo_l_dias_corresp`

**Context:** El requerimiento pide `Fecha de comienzo`, `Cantidad de Días` y `Fecha de Finalización`, y la tabla `motivos_licencias` tiene la columna `motivo_l_dias_corresp`. Si no se define la regla de cálculo y validación entre estos tres valores, el frontend y el backend pueden divergir (ej. días corridos vs. hábiles, o superar el máximo del motivo).

**Options:**

- [x] **A)** El backend recibe `fechaInicio` y `cantidadDias`, calcula `fechaFinEstim = fechaInicio.plusDays(cantidadDias - 1)` (días corridos) y valida `cantidadDias <= motivo.diasCorresp` (si `diasCorresp > 0`).
- [ ] **B)** El backend recibe `fechaInicio`, `cantidadDias` y `fechaFinEstim`, valida coherencia (`fechaFinEstim >= fechaInicio`) y valida `cantidadDias <= motivo.diasCorresp`.
- [ ] **C)** No validar `cantidadDias` contra `motivo.diasCorresp` al solicitar (dejar esa validación a criterio de administración al aprobar).

- [ ] **Other:** ______

**Notes:**

---

### R2 — spec-01: Mecanismo de carga de archivos adjuntos

**Context:** `ArchivoService.guardarArchivo(MultipartFile, tipoTramite, tramiteId)` ya existe en el proyecto. Si no se define si los adjuntos viajan en la misma petición de solicitud o en un endpoint separado, el contrato HTTP con el frontend deberá rehacerse.

**Options:**

- [x] **A)** Endpoint único `POST /api/licencias/solicitar` con `multipart/form-data` (`solicitud` como JSON + `archivos` como lista opcional de `MultipartFile`), todo en la misma transacción.
- [ ] **B)** Dos pasos: `POST /api/licencias/solicitar` (`application/json`) devuelve `licenciaId`, y luego el frontend sube archivos vía `POST /api/archivos` (`tipoTramite = "LICENCIA"`, `tramiteId = licenciaId`).

- [ ] **Other:** ______

**Notes:**

---

### R3 — spec-01: Notificaciones y registro en historial de trámites (`tramites`)

**Context:** La salida indica *"Al docente se le informa que la solicitud ha sido enviada a administración, y será notificado ante su aprobación o rechazo"*. No está definido si al enviar la solicitud también se debe enviar un email inmediato a los administradores de la unidad / globales y registrar un registro en `tramites`.

**Options:**

- [x] **A)** Devolver el mensaje en la respuesta HTTP, registrar el trámite en `tramites` (`SOLICITUD_LICENCIA`, estado `PENDIENTE`) y enviar notificación por email a los `ADMIN_UNIDAD` de la unidad correspondiente (o `ADMIN_GLOBAL` si no hay).
- [ ] **B)** Devolver el mensaje en la respuesta HTTP y registrar el trámite en `tramites`, sin envío de email al crear la solicitud (solo al aprobar/rechazar).
- [ ] **C)** Solo devolver el mensaje en la respuesta HTTP (sin `tramites` ni `EmailService` en este RF).

- [ ] **Other:** ______

**Notes:** En el frontend, se le muestra al admin global o de unidad, si hay docentes con licencias pendientes, en forma de modal al iniciar sesión y acceder al dashboard

---

## Minor inconsistencies

---

### M1 — spec-01: `N° de Resolución` en el momento de la solicitud

**Context:** El requerimiento incluye `N° de Resolución` entre los campos que ingresa el docente, pero habitualmente el número de resolución lo asigna administración al aprobar la licencia (`licencia_nro_resolucion` es nullable en `init-atlas-db.sql`).

**Options:**

- [ ] **A)** Mantener `nroResolucion` como campo **opcional** en la solicitud (`null` permitido, máximo 20 caracteres).
- [x] **B)** Omitirlo del formulario de solicitud del docente y reservarlo exclusivamente para la instancia de aprobación administrativa.
- [ ] **C)** Hacerlo obligatorio en la solicitud del docente.

- [ ] **Other:** ______

**Notes:**

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec | Impact | Short description | Decision |
|----|------|--------|-------------------|----------|
| B1 | 01 | Blocker | Estado de licencia (`PENDIENTE`) y alcance del bloqueo por licencia activa/pendiente | **A** |
| B2 | 01 | Blocker | Columna para persistir `Observaciones o comentarios` | **A** |
| B3 | 01 | Blocker | Derivación automática vs. entrada manual de datos de docente y cargo | **A** |
| R1 | 01 | Risk | Regla de validación de `cantidadDias`, `fechaFinEstim` y `motivo.diasCorresp` | **A** |
| R2 | 01 | Risk | Contrato HTTP para carga de archivos adjuntos (`multipart` vs. 2 pasos) | **A** |
| R3 | 01 | Risk | Envío de emails a administración y registro en tabla `tramites` | **A** |
| M1 | 01 | Minor | Obligatoriedad de `nroResolucion` al momento de solicitar | **B** |
