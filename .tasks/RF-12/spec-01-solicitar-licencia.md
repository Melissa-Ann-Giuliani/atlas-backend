# User Story Description

As part of the leave management module (**Licencias**), teachers (`DOCENTE`) need a self-service mechanism to submit a formal leave request (**solicitud de licencia**) with its reason, dates, optional observations, and supporting documentation, while preventing overlapping or duplicate active leave requests. The request must be persisted in a pending state for administrative review, informing the teacher that they will be notified upon approval or rejection.

---

# Story (INVEST)

```
**As** an active Teacher (Docente) with an active designation
**I want** to submit a leave request specifying the designation, leave reason, start date, duration/end date, optional comments, and supporting attachments
**So that** administration can review and approve or reject my leave without manual paperwork, while ensuring I cannot hold two active leaves simultaneously.
```

---

# Analysis

## Approach

Vertical slice covering:
1. **Schema & Entity**: Extend `licencias` (`Licencia.java` & `init-atlas-db.sql`) with `licencia_estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'` (values: `PENDIENTE`, `APROBADA`, `RECHAZADA`, `FINALIZADA`; **B1-A**) and `licencia_observaciones VARCHAR(500)` nullable (**B2-A**), so requested leaves are distinguished from active/approved leaves without mutating `Designacion.designacionEstadoActual` until approval.
2. **Controller & DTOs**: Expose `POST /api/licencias/solicitar` consuming `multipart/form-data` (`solicitud` JSON part + optional `archivos` `List<MultipartFile>` part, **R2-A**), restricted to `ROLE_DOCENTE` (`@PreAuthorize("hasRole('DOCENTE')")`).
3. **Business Rules**:
   - Derive teacher identity (`legajo`, `apellido`, `nombre`) and position data (`unidad`, `categoria`, `dedicacion`, `caracter`) from the authenticated `Docente` and the selected `designacionId` (**B3-A**).
   - Enforce the core precondition (**B1-A**): the teacher must not have any active (`APROBADA` within current date range) or `PENDIENTE` leave across **any** of their designations.
   - Validate `MotivoLicencia` existence, `cantidadDias >= 1`, and `cantidadDias <= motivo.diasCorresp` (when `diasCorresp > 0`); calculate `fechaFinEstim = fechaInicio.plusDays(cantidadDias - 1)` server-side in calendar days (**R1-A**).
   - Omit `nroResolucion` from the request payload; `Licencia.nroResolucion` remains `null` until administrative approval (**M1-B**).
   - Persist optional attachments in the same transaction via `ArchivoService` (`tipoTramite = "LICENCIA"`, `tramiteId = licencia.id`, **R2-A**).
   - Register a `Tramite` record (`tramite_tipo = "SOLICITUD_LICENCIA"`, `tramite_estado = "PENDIENTE"`) via `TramiteService` and send an email notification via `EmailService` to the `ADMIN_UNIDAD` users of the designation's unit (falling back to `ADMIN_GLOBAL` if none exist) (**R3-A**).
   - Return confirmation message: `"La solicitud ha sido enviada a administración, y será notificado ante su aprobación o rechazo."`

### In-Scope
- Leave request creation by an authenticated `DOCENTE`.
- Validation of active leave precondition, designation ownership, leave reason, and date/day consistency.
- Optional file attachment upload linked to the created leave.
- Registration of the request in `PENDIENTE` state and confirmation response.

### Out-of-Scope
- Administrative approval or rejection of the leave request (separate RF).
- Transitioning `Designacion` or `Docente` status to `"Licencia"` (occurs upon approval, not upon request).
- Cancellation or editing of a pending leave request by the teacher.

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/licencia/Licencia.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaController.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaService.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/MotivoLicenciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/archivo/ArchivoService.java`<br>`init-atlas-db.sql` |
| **Method / mapping** | New `POST /api/licencias/solicitar` in `LicenciaController` → `LicenciaService.solicitarLicencia(...)` |

---

# Context

- Raw requirement: [raw-requirement.md](./raw-requirement.md)
- Open questions & blockers: [open-questions.md](./open-questions.md)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)
- Index: [index-spec.md](./index-spec.md)

---

# Acceptance Criteria

### Scenario 1: Happy path — Teacher submits a valid leave request without attachments
- **Given** an authenticated user with role `DOCENTE` who has an active `Designacion` (status `"Activo"`) and no active (`APROBADA`) or `PENDIENTE` `Licencia` across any of their designations
- **And** a valid `MotivoLicencia` exists in `motivos_licencias` with `diasCorresp >= cantidadDias`
- **When** the teacher sends `POST /api/licencias/solicitar` (`multipart/form-data`) with `solicitud` containing `designacionId`, `motivoId`, `fechaInicio`, `cantidadDias`, and optional `observaciones` (≤ 500 chars)
- **Then** the system returns `201 Created`
- **And** a new `Licencia` record is persisted with `estado = "PENDIENTE"`, `nroResolucion = null`, `fechaFinEstim = fechaInicio.plusDays(cantidadDias - 1)`, and linked to the teacher's `Designacion`
- **And** a `Tramite` record is persisted with `tipo = "SOLICITUD_LICENCIA"` and `estado = "PENDIENTE"`
- **And** an email notification is sent to the `ADMIN_UNIDAD` of the designation's unit (or `ADMIN_GLOBAL` if none exist)
- **And** the `Designacion` status remains `"Activo"` (not yet `"Licencia"`)
- **And** the response includes the confirmation message `"La solicitud ha sido enviada a administración, y será notificado ante su aprobación o rechazo."`

### Scenario 2: Happy path — Teacher submits a valid leave request with supporting attachments
- **Given** an authenticated `DOCENTE` eligible to request a leave
- **When** the teacher sends `POST /api/licencias/solicitar` (`multipart/form-data`) including `solicitud` and one or more valid files in `archivos`
- **Then** the system returns `201 Created`
- **And** each file is stored in the same transaction via `ArchivoService` with `tipoTramite = "LICENCIA"` and `tramiteId = licencia.id`
- **And** the response includes the list of persisted attachment metadata (`ArchivoAdjuntoDTO`)

### Scenario 3: Unhappy path — Teacher already has an active or pending leave
- **Given** an authenticated `DOCENTE` who already has an active (`APROBADA`) or `PENDIENTE` `Licencia` in any of their designations
- **When** the teacher sends `POST /api/licencias/solicitar`
- **Then** the system rejects the request with `409 Conflict`
- **And** returns an `ErrorResponse` indicating that the teacher already has an active or pending leave and cannot request a new one
- **And** no new `Licencia` or `Archivo` record is persisted

### Scenario 4: Unhappy path — Designation does not belong to the authenticated teacher or is not active
- **Given** an authenticated `DOCENTE`
- **When** the teacher sends `POST /api/licencias/solicitar` referencing a `designacionId` owned by another teacher or with status other than `"Activo"`
- **Then** the system rejects the request with `403 Forbidden` (if owned by another teacher) or `400 Bad Request` (if not active)
- **And** no `Licencia` record is persisted

### Scenario 5: Unhappy path — Invalid reason, invalid days, or days exceeding reason maximum
- **Given** an authenticated `DOCENTE` with an active `Designacion` and no active or pending leave
- **When** the teacher sends `POST /api/licencias/solicitar` with a non-existent `motivoId`, `cantidadDias <= 0`, or `cantidadDias > motivo.diasCorresp` (when `diasCorresp > 0`)
- **Then** the system rejects the request with `400 Bad Request` (or `404 Not Found` for unknown `motivoId`)
- **And** returns a descriptive `ErrorResponse`

### Scenario 6: Unhappy path — Unauthorized role attempts to request a leave
- **Given** an authenticated user whose role is not `DOCENTE` (e.g., `AUDITOR` or `ADMIN_GLOBAL`)
- **When** the user sends `POST /api/licencias/solicitar`
- **Then** the system rejects the request with `403 Forbidden`

---

# Test Plan

## Context
- Spring Boot test context (`application-test.properties`) with H2/PostgreSQL test fixtures containing:
  - A `DOCENTE` with an active `Designacion` and `Cargo`.
  - A `DOCENTE` with an active `Licencia`.
  - Valid `MotivoLicencia` catalog entries.
  - Mocked or temporary `uploadDir` for `ArchivoService`.

## Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | Eligible `DOCENTE` submits request without attachments | `201 Created`, `Licencia` saved as `PENDIENTE`, confirmation message returned |
| 2 | Success | Eligible `DOCENTE` submits request with 2 PDF attachments | `201 Created`, 2 `Archivo` records saved with `tipoTramite = "LICENCIA"` |
| 3 | Error | `DOCENTE` with an active `Licencia` submits a new request | `409 Conflict`, no DB changes |
| 4 | Error | `DOCENTE` submits request for another teacher's `designacionId` | `403 Forbidden`, no DB changes |
| 5 | Error | `DOCENTE` submits request for an inactive `Designacion` | `400 Bad Request`, no DB changes |
| 6 | Error | Invalid `motivoId` or `cantidadDias <= 0` or `fechaFinEstim < fechaInicio` | `400 Bad Request` / `404 Not Found` |
| 7 | Error | Non-`DOCENTE` user calls `POST /api/licencias/solicitar` | `403 Forbidden` |
| 8 | Regression | `GET /api/licencias` (active leaves listing) after a `PENDIENTE` request is created | Pending request does NOT appear in active leaves list |

---

# Post-implementation Validation

1. `./mvnw clean test`
2. Verify `LicenciaController` and `LicenciaService` unit/integration tests pass.
3. Verify `GET /api/licencias` does not return `PENDIENTE` requests.
4. Manual smoke test with a `DOCENTE` JWT token against `POST /api/licencias/solicitar`.

---

# Non-functional notes

- **Security**: Identity and position attributes must be derived server-side from `Authentication` and persisted `Designacion`/`Cargo` entities; never trust client-supplied `legajo` or `usuarioId`.
- **Atomicity**: Leave creation and attachment persistence must execute within a `@Transactional` boundary so failed file uploads do not leave orphaned `Licencia` records (or vice versa).
- **File Upload Limits**: Enforce allowed MIME types (e.g., PDF, JPG, PNG) and maximum file size consistent with `application.properties` (`spring.servlet.multipart.max-file-size`).

---

# Open questions

All open questions in [open-questions.md](./open-questions.md) are resolved (`B1`–`B3`, `R1`–`R3` = **Option A**; `M1` = **Option B**). Note for frontend coordination: `ADMIN_GLOBAL` and `ADMIN_UNIDAD` dashboards will surface pending leave requests via a modal upon login.
