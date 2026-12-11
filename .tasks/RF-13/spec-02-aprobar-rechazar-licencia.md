# User Story Description

Once an administrator reviews a pending leave request, they must be able to **approve** or **reject** it. Approving a leave request enforces all business preconditions (registered teacher with active designation/cargo, valid parameterized reason, no overlap within the same designation), assigns or auto-generates the resolution number, transitions the leave to `APROBADA`, updates the teacher/designation/cargo status to `"Licencia"` (immediately if `fechaInicio <= today`, or automatically on `fechaInicio` via `LicenciaExpirationService`), returns the enriched institutional DTO for frontend document rendering/printing (`spec-03`), updates `TramiteService`, and notifies the teacher by email. Rejecting transitions the leave to `RECHAZADA`, optionally persists `motivoRechazo`, preserves the teacher's active status, updates `TramiteService`, and notifies the teacher by email.

---

# Story (INVEST)

```
**As** a Global Administrator or Academic Unit Administrator
**I want** to approve or reject a pending teacher leave request after verifying all eligibility conditions
**So that** approved leaves automatically update institutional statuses at the appropriate start date and provide official printable data, while rejected requests inform the teacher without altering their active status.
```

---

# Analysis

## Approach

Vertical slice covering transactional approval, rejection, and scheduled activation of future-dated leaves:
1. **Schema & Entity Update (`B3-B`)**:
   - Add nullable column `licencia_motivo_rechazo VARCHAR(500)` to `licencias` (`init-atlas-db.sql`) and field `motivoRechazo` to `Licencia.java`.
2. **Approve Endpoint (`PUT /api/licencias/{id}/aprobar`)**:
   - Restricted to `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, `ADMIN_DE_UNIDAD`.
   - Accepts optional request body `AprobarLicenciaRequest` with optional `nroResolucion` (`@Size(max = 20)`).
   - Executes inside `@Transactional(rollbackFor = Exception.class)`:
     1. Load `Licencia` by `id` (`404 Not Found` if missing).
     2. Verify `ADMIN_UNIDAD` unit scope against the designation's `Cargo.unidad` (`403 Forbidden` if out of scope).
     3. Verify `Licencia.estado` is `"PENDIENTE"` (`409 Conflict` if already `APROBADA`, `RECHAZADA`, or `FINALIZADA`).
     4. Validate business preconditions:
        - Teacher (`Docente`) exists and is registered.
        - Associated `Designacion` is active (`"Activo"`) and has at least one linked `Cargo` (`400 Bad Request` otherwise).
        - `MotivoLicencia` exists in `motivos_licencias` (`400 Bad Request` if invalid).
        - **Overlap check (`R2-B`)**: No other `APROBADA` leave exists for the **same `Designacion`** (`designacionId = solicitud.designacionId`, `id != solicitud.id`) whose date range `[fechaInicio, COALESCE(fechaFin, fechaFinEstim)]` overlaps with `[solicitud.fechaInicio, solicitud.fechaFinEstim]`; reject with `409 Conflict` if an intersection exists.
     5. **Resolution number (`B1-B`)**: If `request.nroResolucion` is provided and non-blank, trim and assign it; otherwise auto-generate a unique institutional code `LIC-<id>/<year>` (within 20 chars).
     6. Set `Licencia.estado = "APROBADA"` and save.
     7. **Status transition (`B2-B`)**:
        - If `!licencia.getFechaInicio().isAfter(LocalDate.now())` (`fechaInicio <= today`): immediately set `Designacion.designacionEstadoActual = "Licencia"`, linked `Cargo.estado = "Licencia"`, and `Docente.estado = "Licencia"`.
        - If `licencia.getFechaInicio().isAfter(LocalDate.now())` (future start date): keep `Designacion`, `Cargo`, and `Docente` in `"Activo"` / `"Asignado"` until `fechaInicio` arrives.
     8. **Procedure history (`R3-A`)**: Update existing `TipoTramite.SOLICITUD_LICENCIA` to `EstadoTramite.FINALIZADO` and register a new `TipoTramite.LICENCIA` with `EstadoTramite.VIGENTE`, `nroResolucion`, and responsible user = approving administrator.
     9. **Notification**: Send approval email notification asynchronously via `EmailService` to `docente.emailInstitucional` (fallback `docente.correo`).
     10. **Printable response (`R1`)**: Return `200 OK` with `GestionLicenciaResponseDTO` embedding the enriched `LicenciaDetailDTO` (plus `aprobadoPor` / `fechaEmision`) for immediate frontend document rendering/printing (`spec-03`).
3. **Scheduled Activation of Future-Dated Approved Leaves (`B2-B`)**:
   - Extend `LicenciaExpirationService` (`sincronizarLicenciasVencidas` / new helper invoked on `ApplicationReadyEvent` and daily `@Scheduled` cron) to also **activate** `APROBADA` leaves whose `fechaInicio <= today` and `COALESCE(fechaFin, fechaFinEstim) >= today` when their `Designacion` is still `"Activo"`, transitioning `Designacion`, linked `Cargo(s)`, and `Docente` to `"Licencia"`.
4. **Reject Endpoint (`PUT /api/licencias/{id}/rechazar`)**:
   - Restricted to `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, `ADMIN_DE_UNIDAD`.
   - Accepts optional request body `RechazarLicenciaRequest` with optional `motivoRechazo` (`@Size(max = 500)`, **B3-B**).
   - Executes inside `@Transactional(rollbackFor = Exception.class)`:
     1. Load `Licencia` by `id` (`404 Not Found`) and verify `ADMIN_UNIDAD` unit scope (`403 Forbidden`).
     2. Verify `Licencia.estado` is `"PENDIENTE"` (`409 Conflict` otherwise).
     3. Set `Licencia.estado = "RECHAZADA"` and persist `motivoRechazo` (trimmed, or `null` if blank).
     4. Do **NOT** modify `Designacion`, `Cargo`, or `Docente` statuses.
     5. **Procedure history (`R3-A`)**: Update existing `TipoTramite.SOLICITUD_LICENCIA` to `EstadoTramite.ANULADO`.
     6. **Notification**: Send rejection email notification asynchronously via `EmailService` to the teacher (including `motivoRechazo` if provided).

### In-Scope
- `licencia_motivo_rechazo` schema and entity column.
- `PUT /api/licencias/{id}/aprobar` and `PUT /api/licencias/{id}/rechazar`.
- Business rule enforcement (designation active, valid reason, same-designation date overlap, pending-only transitions, unit scoping).
- Immediate (`fechaInicio <= today`) and scheduled (`fechaInicio > today`) status transitions to `"Licencia"`.
- Integration with `TramiteService` and `EmailService`.

### Out-of-Scope
- Backend binary PDF generation (handled by frontend via enriched DTO per **R1** / `spec-03`).
- Editing leave dates or reason during approval (if needed, the administrator rejects and the teacher resubmits).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/licencia/Licencia.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaController.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaService.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaExpirationService.java`<br>`src/main/java/com/atlas/atlas_backend/notification/EmailService.java`<br>`src/main/java/com/atlas/atlas_backend/tramite/TramiteService.java`<br>`init-atlas-db.sql` |
| **Method / mapping** | New `PUT /api/licencias/{id}/aprobar` and `PUT /api/licencias/{id}/rechazar` in `LicenciaController`; scheduled activation in `LicenciaExpirationService` |

---

# Context

- Raw requirement: [raw-requirement.md](./raw-requirement.md)
- Open questions & blockers: [open-questions.md](./open-questions.md) (`B1: B`, `B2: B`, `B3: B`, `R1: Other`, `R2: B`, `R3: A` — all resolved)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)
- Index: [index-spec.md](./index-spec.md)
- Related specs: [spec-01-listar-revisar-solicitudes-licencia.md](./spec-01-listar-revisar-solicitudes-licencia.md), [spec-03-generar-imprimir-documentacion-licencia.md](./spec-03-generar-imprimir-documentacion-licencia.md)

---

# Acceptance Criteria

### Scenario 1: Happy path — Approve a pending leave starting today or earlier (with manual `nroResolucion`)
- **Given** an authenticated `ADMIN_GLOBAL` (or `ADMIN_UNIDAD` of the request's unit)
- **And** a `PENDIENTE` leave request `id = 10` exists with `fechaInicio <= today`, active `Designacion` (`"Activo"`), linked `Cargo` (`"Asignado"`), valid `MotivoLicencia`, and no overlapping `APROBADA` leave on the same `Designacion`
- **When** the administrator sends `PUT /api/licencias/10/aprobar` with `{ "nroResolucion": "RES-LIC-2026/01" }`
- **Then** the system returns `200 OK` with `GestionLicenciaResponseDTO` (`estado = "APROBADA"`, `nroResolucion = "RES-LIC-2026/01"`, and enriched printable details)
- **And** `Licencia.estado` is persisted as `"APROBADA"` with `nroResolucion = "RES-LIC-2026/01"`
- **And** `Designacion.designacionEstadoActual`, linked `Cargo.estado`, and `Docente.estado` are immediately updated to `"Licencia"`
- **And** `TramiteService` updates `SOLICITUD_LICENCIA` to `FINALIZADO` and creates `LICENCIA` in `VIGENTE`
- **And** an approval email notification is sent to the teacher via `EmailService`

### Scenario 2: Happy path — Approve a pending leave with empty `nroResolucion` and future `fechaInicio`
- **Given** an authenticated `ADMIN_GLOBAL`
- **And** a valid `PENDIENTE` leave request `id = 11` with `fechaInicio > today`
- **When** the administrator sends `PUT /api/licencias/11/aprobar` with `{}` (or `nroResolucion = null`)
- **Then** the system returns `200 OK` with `Licencia.estado = "APROBADA"` and an auto-generated `nroResolucion` matching `LIC-11/<YYYY>`
- **And** `Designacion.designacionEstadoActual`, `Cargo.estado`, and `Docente.estado` remain `"Activo"` / `"Asignado"` until `fechaInicio`
- **And** when `LicenciaExpirationService` runs on or after `fechaInicio`, it transitions `Designacion`, `Cargo`, and `Docente` to `"Licencia"`

### Scenario 3: Happy path — Reject a pending leave request (with optional `motivoRechazo`)
- **Given** an authenticated `ADMIN_GLOBAL` (or `ADMIN_UNIDAD` of the request's unit)
- **And** a `PENDIENTE` leave request `id = 12` exists for an active `Docente`
- **When** the administrator sends `PUT /api/licencias/12/rechazar` with `{ "motivoRechazo": "Falta certificado médico firmado" }` (or `{}` when omitted)
- **Then** the system returns `200 OK` with `GestionLicenciaResponseDTO` (`estado = "RECHAZADA"`)
- **And** `Licencia.estado` is persisted as `"RECHAZADA"` and `Licencia.motivoRechazo` stores the provided reason (or `null` if omitted), without overwriting `Licencia.observaciones`
- **And** `Docente.estado`, `Designacion.designacionEstadoActual`, and `Cargo.estado` remain unchanged (`"Activo"` / `"Asignado"`)
- **And** `TramiteService` updates `SOLICITUD_LICENCIA` to `ANULADO`
- **And** a rejection email notification is sent to the teacher via `EmailService` (including `motivoRechazo` if provided)

### Scenario 4: Unhappy path — Overlapping approved leave exists on the same designation
- **Given** an authenticated `ADMIN_GLOBAL`
- **And** a `PENDIENTE` leave request `id = 13` whose date range `[fechaInicio, fechaFinEstim]` overlaps with another `APROBADA` leave on the **same `Designacion`**
- **When** the administrator sends `PUT /api/licencias/13/aprobar`
- **Then** the system rejects the request with `409 Conflict`
- **And** returns an `ErrorResponse` indicating an overlapping approved leave exists on the designation
- **And** no entity statuses are modified and no email is sent

### Scenario 5: Unhappy path — Leave request is not in `PENDIENTE` state
- **Given** an authenticated `ADMIN_GLOBAL`
- **And** a leave request `id = 14` already in state `"APROBADA"` or `"RECHAZADA"`
- **When** the administrator sends `PUT /api/licencias/14/aprobar` or `PUT /api/licencias/14/rechazar`
- **Then** the system rejects the request with `409 Conflict`

### Scenario 6: Unhappy path — Teacher's designation is no longer active
- **Given** an authenticated `ADMIN_GLOBAL`
- **And** a `PENDIENTE` leave request `id = 15` whose associated `Designacion` is no longer in state `"Activo"`
- **When** the administrator sends `PUT /api/licencias/15/aprobar`
- **Then** the system rejects the request with `400 Bad Request`

### Scenario 7: Unhappy path — Unit Administrator attempts to approve/reject outside their unit, or unauthorized role
- **Given** an `ADMIN_UNIDAD` from unit `U1` targeting a request in unit `U2`, OR a user with role `DOCENTE` / `AUDITOR`
- **When** the user sends `PUT /api/licencias/{id}/aprobar` or `PUT /api/licencias/{id}/rechazar`
- **Then** the system rejects the request with `403 Forbidden`

---

# Test Plan

## Context
- Spring Boot test context with `Docente`, `Designacion`, `Cargo`, `MotivoLicencia`, `Licencia` fixtures and mocked `EmailService`.

## Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | `ADMIN_GLOBAL` approves `PENDIENTE` request (`fechaInicio <= today`) with explicit `nroResolucion` | `200 OK`, `Licencia = APROBADA`, `Designacion`/`Cargo`/`Docente = Licencia`, `Tramite` updated, email sent |
| 2 | Success | `ADMIN_UNIDAD` approves `PENDIENTE` request (`fechaInicio > today`) without `nroResolucion` | `200 OK`, auto-generated `LIC-<id>/<year>`, statuses stay `Activo`/`Asignado` |
| 3 | Success | `LicenciaExpirationService` runs on `fechaInicio` for future-approved leave | `Designacion`/`Cargo`/`Docente` transition to `Licencia` |
| 4 | Success | `ADMIN_GLOBAL` rejects `PENDIENTE` request with `motivoRechazo` and without `motivoRechazo` | `200 OK`, `Licencia = RECHAZADA`, `observaciones` intact, statuses unchanged, email sent |
| 5 | Success | Approve request when same teacher has an overlapping `APROBADA` leave on a **different** `Designacion` | `200 OK` (allowed per **R2-B**) |
| 6 | Error | Approve request overlapping another `APROBADA` leave on the **same** `Designacion` | `409 Conflict`, no DB changes |
| 7 | Error | Approve or reject an already `APROBADA` / `RECHAZADA` request | `409 Conflict`, no DB changes |
| 8 | Error | Approve request whose `Designacion` is no longer `"Activo"` | `400 Bad Request`, no DB changes |
| 9 | Error | `ADMIN_UNIDAD` targets another unit, or `DOCENTE`/`AUDITOR` calls approve/reject | `403 Forbidden` |
| 10 | Regression | `LicenciaExpirationService` transitions expired approved leave back to `Activo` / `Asignado` | Full lifecycle (`PENDIENTE` → `APROBADA` → active → `FINALIZADA`) verified |

---

# Post-implementation Validation

1. `./mvnw clean test`
2. Verify `LicenciaServiceTest`, `LicenciaControllerTest`, and `LicenciaExpirationServiceTest` pass for immediate approval, future activation, rejection, overlap, and unit-scoping cases.

---

# Non-functional notes

- **Atomicity**: Status updates (`Licencia`, `Designacion`, `Cargo`, `Docente`) and `Tramite` updates must execute within a single `@Transactional` boundary. Email delivery runs `@Async` (consistent with `EmailService`) so SMTP failures do not roll back an already approved leave.
- **Idempotency**: Guard against duplicate approval/rejection by verifying `estado == PENDIENTE` inside the transaction.

---

# Open questions

All open questions in [open-questions.md](./open-questions.md) are resolved (`B1: B`, `B2: B`, `B3: B`, `R1: Other`, `R2: B`, `R3: A`).
