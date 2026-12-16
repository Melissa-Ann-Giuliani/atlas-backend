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
   - Add nullable `renuncia_observaciones VARCHAR(500)` to `renuncias` in `init-atlas-db.sql` and `Renuncia.java`.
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
     - Teacher (`docenteId`) exists and `docente.estado` is `"Activo"`.
     - Designation (`designacionId`) exists, belongs to `docenteId`, is not already resigned/terminated, and has no existing `Renuncia`.
     - For `ADMIN_UNIDAD`, the designation's linked `Cargo`(s) belong to the administrator's academic unit (`403 Forbidden` otherwise).
     - `motivoId` exists in `motivos_renuncias`.
     - `fechaEfectiva` is provided and `>= designacion.designacionFechaInicio`.
   - Persists `Renuncia` (`fecha = LocalDate.now()`, `fechaEfectiva`, `motivo`, `designacion`, `observaciones`, `nroResolucion` per **B1**).
   - Saves any optional `archivos` via `ArchivoService` with `tipoTramite = "RENUNCIA"` and `tramiteId = renuncia.id`.
   - Applies domain state updates (immediate vs deferred per **B2**; designation state per **B3**; cargo release per **R1**; teacher state per **B4**; active leaves per **M1**).
   - Records a `Tramite` entry with `TipoTramite.RENUNCIA` via `TramiteService`.

### In-Scope
- `GET /api/motivos-renuncia` catalog endpoint and seed data.
- `POST /api/renuncias` endpoint with validations, optional attachments, domain state updates, and `Tramite` registration.
- `renuncia_observaciones` column addition in `init-atlas-db.sql` and `Renuncia.java`.

### Out-of-Scope
- Listing/searching historical resignations and re-printable document retrieval (covered in `spec-02`).
- Server-side binary PDF generation (evaluated in `spec-02` / **R2**).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/renuncia/Renuncia.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaService.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/MotivoRenuncia.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/MotivoRenunciaService.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaController.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaCreateRequest.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaResponseDTO.java` *(new)*<br>`init-atlas-db.sql` |
| **Method / mapping** | `GET /api/motivos-renuncia`, `POST /api/renuncias` |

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
- **And** the `Renuncia` record is saved with `fecha = today`, the attachments are stored with `tipoTramite = "RENUNCIA"`, a `Tramite` of type `RENUNCIA` is recorded, and the designation/position/teacher states are updated according to the agreed business rules (`B2`, `B3`, `B4`, `R1`).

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

Pending resolution in [open-questions.md](./open-questions.md): `B1`, `B2`, `B3`, `B4`, `R1`, `M1`.
