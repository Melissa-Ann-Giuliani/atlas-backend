# User Story Description

Global Administrators and Academic Unit Administrators need to register teacher resignations against an active designation from the **Trámites → Renuncias** section. This vertical slice delivers the resignation reasons catalog, the transactional resignation registration endpoint with optional file attachments, domain state transitions on the designation/positions/teacher, and audit trail registration in `Tramite`.

---

# Story (INVEST)

```
**As** a Global Administrator or Academic Unit Administrator
**I want** to register a resignation for an active teacher on a specific designation, specifying the reason, effective date, optional observations, and optional supporting files
**So that** the teacher's cessation is formally recorded in the system, linked to their profile and designation, and reflected accurately in the institutional staffing map.
```

---

# Analysis

## Approach

Vertical slice implementing the core registration workflow:
1. **Schema & Seed Alignment**:
   - Add nullable `renuncia_observaciones VARCHAR(500)` and `renuncia_estado VARCHAR(30) NOT NULL DEFAULT 'EFECTIVA'` (`PARTE_NOVEDADES`, `RESUELTA`, `EFECTIVA`) to `renuncias` in `init-atlas-db.sql` and `Renuncia.java`.
   - Seed `motivos_renuncias` with the 4 official reasons from `raw-requirement.md`:
     1. `Renuncia explícita`
     2. `Renuncia por jubilación`
     3. `Baja por falta de financiamiento`
     4. `Cese de actividad en caso de baja por sanción`
2. **Catalog Endpoint**:
   - `GET /api/motivos-renuncia` returning all `MotivoRenuncia` entries for the frontend dropdown.
3. **Transactional Registration (`POST /api/renuncias`)**:
   - Restricted to `ADMIN_GLOBAL` and `ADMIN_UNIDAD` (`ADMIN_DE_UNIDAD`).
   - Validates:
     - `nroResolucion` is mandatory (`@NotBlank`, max 20 chars, **B1-A**). It may initially be a *número de parte de novedades* (when `esParteNovedades = true`) or directly the final *número de resolución*.
     - Teacher (`docenteId`) exists and `docente.estado` is `"Activo"`.
     - Designation (`designacionId`) exists, belongs to `docenteId`, is not already resigned/terminated, and has no existing `Renuncia`.
     - For `ADMIN_UNIDAD`, the designation's linked `Cargo`(s) belong to the administrator's academic unit (`403 Forbidden` otherwise).
     - `motivoId` exists in `motivos_renuncias`.
     - `fechaEfectiva` is provided and `>= designacion.designacionFechaInicio`.
   - Persists `Renuncia` (`fecha = LocalDate.now()`, `fechaEfectiva`, `motivo`, `designacion`, `observaciones`, `nroResolucion`).
   - Saves any optional `archivos` via `ArchivoService` with `tipoTramite = "RENUNCIA"` and `tramiteId = renuncia.id`.
   - **Lifecycle & Effective Date (`B2`)**:
     - If `esParteNovedades == true`: stores `renuncia.estado = "PARTE_NOVEDADES"` and does **not** apply domain state transitions yet.
     - If `esParteNovedades == false` (registered directly with a resolution):
       - If `fechaEfectiva <= LocalDate.now()`: applies domain state transitions immediately and sets `renuncia.estado = "EFECTIVA"`.
       - If `fechaEfectiva > LocalDate.now()`: sets `renuncia.estado = "RESUELTA"` and defers transitions to the daily scheduler (`RenunciaEffectiveService`).
   - Records a `Tramite` entry with `TipoTramite.RENUNCIA` via `TramiteService`.
4. **Resolution Update (`PATCH /api/renuncias/{id}/resolucion`) & Daily Scheduler (`B2`)**:
   - Restricted to `ADMIN_GLOBAL` and `ADMIN_UNIDAD` (scoped to unit).
   - Transitions a `PARTE_NOVEDADES` resignation by replacing `nroResolucion` with the official resolution number (`@NotBlank`, max 20 chars) and optionally updating `fechaEfectiva` (must be `>= designacion.designacionFechaInicio`).
   - If `fechaEfectiva <= LocalDate.now()`, applies domain state transitions immediately (`estado = "EFECTIVA"`); otherwise sets `estado = "RESUELTA"`.
   - `RenunciaEffectiveService` (`@Scheduled` daily job, analogous to `LicenciaExpirationService` in RF-13) finds all `RESUELTA` resignations with `fechaEfectiva <= LocalDate.now()`, applies the domain state transitions, and marks them `EFECTIVA`.
5. **Domain State Transitions (applied when resignation becomes `EFECTIVA`)**:
   - **Designation (`B3-D`)**: sets `designacion.designacionFechaFin = fechaEfectiva` and `designacion.designacionEstadoActual`:
     - `"Renunciada"` for `Renuncia explícita` or `Renuncia por jubilación`.
     - `"Baja"` for `Baja por falta de financiamiento` or `Cese de actividad en caso de baja por sanción`.
   - **Cargos (`R1-A`)**: for each `Cargo` linked to the designation, sets `cargo.estado = "Libre"` and `cargo.designacion = null`.
   - **Active/Approved Leaves (`M1-A`)**: for each active/approved `Licencia` on the designation, sets `estado = FINALIZADA` and `fechaFin = fechaEfectiva`.
   - **Teacher (`B4-A`)**: sets `docente.estado = "Inactivo"` **only if** the teacher has no other active designations remaining.

### In-Scope
- `GET /api/motivos-renuncia` catalog endpoint and seed data.
- `POST /api/renuncias` endpoint with validations, optional attachments, `PARTE_NOVEDADES` / `RESUELTA` / `EFECTIVA` lifecycle, domain state updates, and `Tramite` registration.
- `PATCH /api/renuncias/{id}/resolucion` endpoint to replace a parte de novedades number with the official resolution number and trigger/schedule effectiveness.
- `RenunciaEffectiveService` daily scheduled job to apply deferred resignations on `fechaEfectiva`.
- `renuncia_observaciones` and `renuncia_estado` column additions in `init-atlas-db.sql` and `Renuncia.java`.

### Out-of-Scope
- Listing/searching historical resignations and re-printable document retrieval (covered in `spec-02`).
- Server-side binary PDF generation (evaluated in `spec-02` / **R2**).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/renuncia/Renuncia.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaService.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/MotivoRenuncia.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/MotivoRenunciaService.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaController.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaCreateRequest.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaResponseDTO.java` *(new)*<br>`init-atlas-db.sql` |
| **Method / mapping** | `GET /api/motivos-renuncia`, `POST /api/renuncias`, `PATCH /api/renuncias/{id}/resolucion` |

---

# Context

- Raw requirement: [raw-requirement.md](./raw-requirement.md)
- Open questions & blockers: [open-questions.md](./open-questions.md) (`B1`, `B2`, `B3`, `B4`, `R1`, `M1`)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)
- Index: [index-spec.md](./index-spec.md)
- Downstream slice: [spec-02-consultar-imprimir-documentacion-renuncia.md](./spec-02-consultar-imprimir-documentacion-renuncia.md)

---

# Acceptance Criteria

### Scenario 1: Happy path — Administrator registers a teacher resignation with optional attachments
- **Given** an authenticated `ADMIN_GLOBAL` (or `ADMIN_UNIDAD` for the designation's academic unit)
- **And** a teacher with `estado = "Activo"` who has an active designation `id = 5`
- **When** the administrator submits `POST /api/renuncias` with `docenteId`, `designacionId = 5`, a valid `motivoId`, `fechaEfectiva`, optional `observaciones`, and optional PDF/image attachments
- **Then** the system returns `201 Created` with the persisted `RenunciaResponseDTO`
- **And** the `Renuncia` record is saved with `fecha = today`, `nroResolucion` populated (`B1-A`), the attachments are stored with `tipoTramite = "RENUNCIA"`, a `Tramite` of type `RENUNCIA` is recorded, and (when effective) `designacionEstadoActual` is set to `"Renunciada"` or `"Baja"` (`B3-D`), linked cargos are freed (`estado = "Libre"`, `designacion = null`, `R1-A`), active leaves are finalized (`M1-A`), and `Docente.estado` becomes `"Inactivo"` only if no other active designations remain (`B4-A`).

### Scenario 1b: Happy path — Register with parte de novedades and later update to resolution (`B2`)
- **Given** an authenticated `ADMIN_GLOBAL` registers a resignation with `esParteNovedades = true` and `nroResolucion = "PN-104/2026"`
- **Then** the resignation is saved with `estado = "PARTE_NOVEDADES"` and the designation/cargos/teacher remain active
- **When** the administrator later submits `PATCH /api/renuncias/{id}/resolucion` with `nroResolucion = "RES-450/2026"` and `fechaEfectiva`
- **Then** `nroResolucion` is updated to `"RES-450/2026"`, and if `fechaEfectiva <= today` the resignation becomes `"EFECTIVA"` and applies all domain state transitions immediately; if `fechaEfectiva > today` it becomes `"RESUELTA"` and is applied automatically by `RenunciaEffectiveService` on `fechaEfectiva`.

### Scenario 2: Happy path — Retrieve resignation reasons catalog
- **Given** an authenticated `ADMIN_GLOBAL` or `ADMIN_UNIDAD`
- **When** they send `GET /api/motivos-renuncia`
- **Then** the system returns `200 OK` with the 4 seeded resignation reasons (`Renuncia explícita`, `Renuncia por jubilación`, `Baja por falta de financiamiento`, `Cese de actividad en caso de baja por sanción`).

### Scenario 3: Unhappy path — Teacher is not in "Activo" state
- **Given** an authenticated `ADMIN_GLOBAL`
- **And** a teacher whose `estado` is `"Inactivo"`
- **When** the administrator submits `POST /api/renuncias` for that teacher
- **Then** the system rejects the request with `400 Bad Request` and a descriptive error message, and no resignation is persisted.

### Scenario 4: Unhappy path — Designation does not belong to the teacher or already has a resignation
- **Given** an authenticated `ADMIN_GLOBAL`
- **When** the administrator submits `POST /api/renuncias` for a designation that belongs to another teacher or already has a registered resignation
- **Then** the system rejects the request with `400 Bad Request` (or `409 Conflict` for duplicate resignation).

### Scenario 5: Unhappy path — Academic Unit Administrator attempts to register a resignation outside their unit
- **Given** an authenticated `ADMIN_UNIDAD` belonging to Unit A
- **And** an active designation whose cargo(s) belong to Unit B
- **When** the administrator submits `POST /api/renuncias` for that designation
- **Then** the system rejects the request with `403 Forbidden`.

### Scenario 6: Unhappy path — Unauthorized role attempts to register a resignation
- **Given** an authenticated user with role `DOCENTE` or `AUDITOR`
- **When** they send `POST /api/renuncias`
- **Then** the system rejects the request with `403 Forbidden`.

---

# Test Plan

## Context
- Spring Boot test context with seeded `motivos_renuncias`, two academic units, active/inactive teachers, and active designations with linked cargos.

## Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | `ADMIN_GLOBAL` registers resignation with attachments | `201 Created`, `Renuncia`, `Archivo`, and `Tramite` persisted; states updated |
| 2 | Success | `ADMIN_UNIDAD` registers resignation for a designation in their own unit | `201 Created` |
| 3 | Success | `GET /api/motivos-renuncia` | `200 OK`, returns all 4 reasons |
| 4 | Error | Teacher `estado != "Activo"` | `400 Bad Request`, nothing persisted |
| 5 | Error | Designation already has a resignation | `409 Conflict` |
| 6 | Error | `ADMIN_UNIDAD` targets designation in another unit | `403 Forbidden` |
| 7 | Error | `DOCENTE` or `AUDITOR` calls `POST /api/renuncias` | `403 Forbidden` |

---

# Post-implementation Validation

1. `./mvnw clean test`
2. Verify `init-atlas-db.sql` executes cleanly with `renuncia_observaciones` and `motivos_renuncias` seed rows.
3. Manual smoke test of `GET /api/motivos-renuncia` and `POST /api/renuncias` (with and without attachments).

---

# Non-functional notes

- **Atomicity**: Registration of `Renuncia`, state transitions, `Archivo` persistence, and `Tramite` logging must run inside a single `@Transactional` boundary so partial failures roll back cleanly.
- **Security**: Role and academic-unit scoping must be enforced server-side via Spring Security and service-layer unit checks.

---

# Open questions

All open questions (`B1-A`, `B2-Other`, `B3-D`, `B4-A`, `R1-A`, `M1-A`) have been resolved in [open-questions.md](./open-questions.md).
