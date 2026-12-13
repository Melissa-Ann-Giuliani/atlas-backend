# RF-41 — specification index: Notificar que algún dato específico perteneciente al docente debe ser modificado para corregirlo

## Source artifacts

| File | Purpose |
| ---- | ------- |
| `raw-requirement.md` | Requerimiento original de notificación de error en datos del docente (RF-41) |
| `open-questions.md` | Registro de decisiones acordadas (B1: A/Híbrido BD+Email, B2: A/Catálogo completo `CampoDocente`, B3: A/Unión `AdminUnidad`+`AdminGlobal`, R1: A/`AUDITOR` global, R2: A/`descripcion` opcional + valor actual, R3: A/`409 Conflict` duplicados, M1: A/Validación explícita `activo` y typo corregido) |
| `spec-01-notificar-error-dato-docente.md` | Endpoint `POST /api/docentes/{docenteId}/notificar-error`, catálogo `CampoDocente`, validación RBAC (`DOCENTE` self-only / `AUDITOR`), resolución de destinatarios (`AdminUnidad` + `AdminGlobal`), persistencia en `alertas_correccion` y envío de email vía `EmailService` |
| `spec-02-consulta-gestion-alertas-correccion.md` | Bandeja de alertas de corrección para administradores (`GET /api/alertas-correccion` y `PATCH /api/alertas-correccion/{id}/estado`) con aislamiento por unidad para `ADMIN_UNIDAD` |
| `solution-diagrams.md` | Diagramas de secuencia, clases y flujo de resolución de destinatarios / ciclo de vida |

---

## Field mapping (contract ↔ Core)

### Request Body: `POST /api/docentes/{docenteId}/notificar-error` (`spec-01`)

| Contract Field | Java Type | Required | Descripción |
| -------------- | --------- | -------- | ----------- |
| `campo` | `CampoDocente` (Enum) | Sí | Identificador del campo erróneo perteneciente al docente (catálogo completo B2). |
| `descripcion` | `String` (max 500) | No | Detalle adicional u observación opcional sobre el error o valor correcto sugerido (R2). |
| `referenciaId` | `Integer` | No | ID opcional del registro específico cuando `campo` refiere a una sección múltiple (`DESIGNACION`, `CARGO`, `FUNCION`, `LICENCIA`, `DOCUMENTACION`). |

### Response: `201 Created` (`AlertaCorreccionResponseDTO` en `spec-01`)

| Contract Field | Java Type | Domain Field | Descripción |
| -------------- | --------- | ------------ | ----------- |
| `id` | `Integer` | `AlertaCorreccion.id` | Identificador único de la alerta registrada. |
| `docenteId` | `Integer` | `AlertaCorreccion.docente.id` | ID del docente afectado. |
| `docenteNombreCompleto` | `String` | `AlertaCorreccion.docente` | Apellido y nombre del docente. |
| `campo` | `String` | `AlertaCorreccion.campo` | Código del campo reportado (`CampoDocente`). |
| `campoEtiqueta` | `String` | `CampoDocente.etiqueta` | Nombre legible del campo en español (ej. `"CUIL"`, `"Domicilio"`). |
| `valorActual` | `String` | `AlertaCorreccion.valorActual` | Valor actualmente almacenado para ese campo al momento del reporte (nullable). |
| `descripcion` | `String` | `AlertaCorreccion.descripcion` | Observación ingresada por el reportante (nullable). |
| `estado` | `String` | `AlertaCorreccion.estado` | Estado inicial `PENDIENTE`. |
| `fechaCreacion` | `LocalDateTime` | `AlertaCorreccion.fechaCreacion` | Marca temporal de creación de la alerta (ISO-8601). |
| `reportadoPor` | `UsuarioResumenDTO` | `AlertaCorreccion.reportadoPor` | ID, username, nombre, apellido y rol del usuario (`DOCENTE` o `AUDITOR`) que notificó el error. |
| `destinatariosNotificados` | `Integer` | *(calculado)* | Cantidad de administradores (`AdminUnidad` + `AdminGlobal`) a los que se despachó la alerta. |

### Query Parameters: `GET /api/alertas-correccion` (`spec-02`)

| Contract Parameter | Java Type | Default | Descripción |
| ------------------ | --------- | ------- | ----------- |
| `estado` | `EstadoAlertaCorreccion` | `null` | Filtro opcional por estado (`PENDIENTE`, `RESUELTA`, `DESCARTADA`). |
| `docenteId` | `Integer` | `null` | Filtro opcional por docente. |
| `unidadId` | `Integer` | `null` | Filtro opcional por unidad (efectivo solo para `ADMIN_GLOBAL`; forzado a su unidad para `ADMIN_UNIDAD`). |
| `page` / `size` | `Integer` | `0` / `20` | Parámetros estándar de paginación Spring Data (`Pageable`), ordenado por `fechaCreacion DESC`. |

---

## Execution Order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-notificar-error-dato-docente.md` | Crear enum `CampoDocente`, tabla/entidad `AlertaCorreccion`, servicio de notificación con RBAC y resolución de destinatarios, método en `EmailService` y endpoint `POST /api/docentes/{docenteId}/notificar-error` | `open-questions.md` (resueltas) |
| 2 | `spec-02-consulta-gestion-alertas-correccion.md` | Exponer endpoints de bandeja de alertas (`GET /api/alertas-correccion`, `PATCH /api/alertas-correccion/{id}/estado`) para `ADMIN_GLOBAL` y `ADMIN_UNIDAD` | `spec-01-notificar-error-dato-docente.md` |

---

## Suggested Increments / Backbone

1. **Slice 1 (Notificación de Error — `spec-01`, Walking Skeleton / MVP):** Permitir que un `DOCENTE` (desde su propio perfil) o un `AUDITOR` (desde el listado/detalle de docentes) notifique un campo erróneo específico, validando RBAC y campo válido, persistiendo la alerta en `alertas_correccion` y enviando el email de alerta a los `AdminUnidad` correspondientes y a todos los `AdminGlobal` activos.
2. **Slice 2 (Bandeja y Resolución — `spec-02`):** Permitir que `ADMIN_GLOBAL` y `ADMIN_UNIDAD` consulten las alertas pendientes dentro de su alcance y las marquen como `RESUELTA` o `DESCARTADA` tras corregir los datos del docente (RF-31).
