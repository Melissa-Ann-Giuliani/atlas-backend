# User Story Description

Enable Global Administrators, Unit Administrators, and Auditors navigating to **Listado → Licencias** (`GET /api/licencias`, `GET /api/licencias/{id}`, and `GET /api/licencias/exportar`) to view the remaining leave days of the linked teacher's current academic-cycle balance—consistent with the Teacher Profile (`spec-01`)—alongside the linked teacher's information, while enforcing unit-level access boundaries for `ADMIN_UNIDAD`.

---

# Story (INVEST)

**As** a Global Administrator (*Administrador Global*), Unit Administrator (*Administrador de Unidad*), or Auditor (*Auditor*) inspecting active leaves in the Licenses list,  
**I want** to see the remaining leave days of the teacher's current-period balance and the linked teacher on every active license (list, detail, and export),  
**So that** I can monitor each teacher's remaining leave quota consistently with their profile within my authorized scope.

---

# Analysis

#### Approach
- **Consistent Metric (`B3-B`)**: Both the active-licenses listing and the active-license detail view show the **remaining days of the teacher's current academic-cycle balance** (`diasRestantes` / `diasRestantesPeriodo`), consistent with `spec-01` (not countdown days of the individual license).
  - For an active license of `docenteId` with `motivoId`:
    - `diasRestantes` = the teacher's remaining days for that license's `motivoId` within the current academic cycle (`01/04–31/03`), computed via `LicenciaSaldoService`.
- **Detail View (`GET /api/licencias/{id}` → `LicenciaDetailDTO`)**:
  - Already returns full linked teacher info (`docenteId`, `docenteLegajo`, `docenteNombreCompleto`, `docenteDni`, `docenteCuil`, `docenteEmail`, `docenteTelefonos`) and enforces unit scope (`verifyUnitScopeForAdminUnidad`) and `DOCENTE` self-access.
  - Add:
    - `Integer diasRestantesPeriodo`: remaining days in the current academic cycle for this license's `motivo` (consistent with `LicenciaListDTO.diasRestantes`).
    - `SaldoLicenciaDTO saldoLicenciaDocente`: full academic-cycle leave balance of the linked teacher (period boundaries, per-motivo breakdown, and totals) via `LicenciaSaldoService`.
- **Active Licenses Listing (`GET /api/licencias` → `LicenciaListDTO`) & Export (`GET /api/licencias/exportar`) (`M1-A`)**:
  - Maintain read access for `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, and `AUDITOR`.
  - Expose `Integer diasRestantes` (and `Integer motivoId` if needed internally) on each item returned by `GET /api/licencias`.
  - To avoid N+1 queries on paginated results, batch-load all `APROBADA` leaves for the distinct `docenteId`s on the current page (plus `motivoLicenciaRepository.findAll()` once) and map each row to a concrete DTO (or enriched projection) with `diasRestantes` populated.
  - Add `"Días Restantes"` column to `GET /api/licencias/exportar` (XLSX/PDF) right after `"Días Usados"`.
- **In-scope**:
  - Enriching `LicenciaDetailDTO` (`GET /api/licencias/{id}`) with `diasRestantesPeriodo` and `saldoLicenciaDocente`.
  - Enriching `GET /api/licencias` (`LicenciaListDTO`) with `diasRestantes`.
  - Adding `"Días Restantes"` to `GET /api/licencias/exportar`.
  - Preserving `AUDITOR` read access and `ADMIN_UNIDAD` unit-scope checks.
- **Out-of-scope**:
  - Calendar countdown days until a single license ends (**B3-B** explicitly excluded).
  - Changing approval/rejection endpoints (`RF-13`) or adding request blockers (**R3-A**).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` (Spring Boot / Java) |
| **Classes** | `src/main/java/com/atlas/atlas_backend/licencia/LicenciaDetailDTO.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaListDTO.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaService.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaController.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaSaldoService.java` *(from `spec-01`)* |
| **Method / mapping** | `LicenciaService.getLicenciaDetails(Integer id, String username)` → populate `diasRestantesPeriodo` and `saldoLicenciaDocente`.<br>`LicenciaService.getActiveLicencias(...)` → batch-compute `diasRestantes` for each active license row.<br>`LicenciaController.exportActiveLicencias(...)` → add `"Días Restantes"` header and row value. |

---

# Context

- Source requirement: [raw-requirement.md](./raw-requirement.md)
- Dependency: [spec-01-calculo-saldo-licencia-perfil-docente.md](./spec-01-calculo-saldo-licencia-perfil-docente.md)
- Resolved decisions: [open-questions.md](./open-questions.md) (`B3: B`, `M1: A`)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)

---

# Acceptance Criteria

### Scenario 1: Happy flow — Global Administrator views remaining period days on an active license detail
- **Given** an authenticated `ADMIN_GLOBAL`
- **And** an active `APROBADA` license (ID `42`) for `Enfermedad` (`diasCorresp = 30`) linked to teacher `doc_lic1`, who has `10` total `APROBADA` `Enfermedad` days in the current academic cycle
- **When** the administrator requests `GET /api/licencias/42`
- **Then** the response returns `200 OK`
- **And** the response includes the linked teacher info (`docenteId`, `docenteLegajo`, `docenteNombreCompleto`)
- **And** `diasRestantesPeriodo` equals `20`
- **And** `saldoLicenciaDocente` matches the teacher's full academic-cycle balance (`spec-01`).

### Scenario 2: Happy flow — Unit Administrator views an active license belonging to their own unit
- **Given** an authenticated `ADMIN_UNIDAD` assigned to unit `Matemática`
- **And** an active `APROBADA` license (ID `42`) whose linked cargo belongs to unit `Matemática`
- **When** the administrator requests `GET /api/licencias/42`
- **Then** the response returns `200 OK` with `diasRestantesPeriodo`, `saldoLicenciaDocente`, and the linked teacher details.

### Scenario 3: Happy flow — Active licenses listing (`GET /api/licencias`) includes `diasRestantes`
- **Given** an authenticated `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, or `AUDITOR`
- **When** they request `GET /api/licencias`
- **Then** the response returns `200 OK`
- **And** each active license item includes `docenteId`, `docenteNombreCompleto`, `diasUsados`, and `diasRestantes` (equal to the teacher's remaining period days for that license's motivo).

### Scenario 4: Happy flow — Export (`GET /api/licencias/exportar`) includes `"Días Restantes"` column
- **Given** an authenticated `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, or `AUDITOR`
- **When** they request `GET /api/licencias/exportar?formato=xlsx` (or `pdf`)
- **Then** the exported file includes the `"Días Restantes"` column populated with each row's `diasRestantes` value.

### Scenario 5: Unhappy flow — Unit Administrator attempts to view an active license from another unit
- **Given** an authenticated `ADMIN_UNIDAD` assigned to unit `Matemática`
- **And** an active license (ID `99`) belonging exclusively to unit `Física`
- **When** the administrator requests `GET /api/licencias/99`
- **Then** the system rejects the request with `403 Forbidden`.

### Scenario 6: Unhappy flow — License does not exist
- **Given** an authenticated `ADMIN_GLOBAL`
- **When** they request `GET /api/licencias/999999`
- **Then** the system returns `404 Not Found`.

### Scenario 7: Unhappy flow — Teacher's `APROBADA` days exceed `motivo.diasCorresp`
- **Given** an active `APROBADA` license whose teacher has already exceeded `motivo.diasCorresp` in the current academic cycle
- **When** `GET /api/licencias` or `GET /api/licencias/{id}` is called
- **Then** `diasRestantes` / `diasRestantesPeriodo` is `0` (never negative).

---

# Test Plan

#### Context
- Unit and controller tests (`LicenciaServiceTest`, `LicenciaControllerTest`) with mocked `LicenciaSaldoService`, `LicenciaRepository`, and role-based `Authentication` contexts (`ADMIN_GLOBAL`, `ADMIN_UNIDAD`, `AUDITOR`, `DOCENTE`).

#### Scenarios

| # | Type | Scenario | Expected Result |
|---|------|----------|-----------------|
| 1 | Success | `ADMIN_GLOBAL` calls `GET /api/licencias/{id}` for active license | `200 OK` with linked teacher info, `diasRestantesPeriodo`, and `saldoLicenciaDocente`. |
| 2 | Success | `ADMIN_UNIDAD` calls `GET /api/licencias/{id}` for license in their unit | `200 OK` with `diasRestantesPeriodo` and `saldoLicenciaDocente`. |
| 3 | Success | `AUDITOR` calls `GET /api/licencias` and `GET /api/licencias/{id}` | `200 OK` with `diasRestantes` / `diasRestantesPeriodo` populated. |
| 4 | Success | `GET /api/licencias` paginated list with multiple teachers | Batch calculation populates `diasRestantes` per row without N+1 queries. |
| 5 | Success | `GET /api/licencias/exportar?formato=xlsx` | Export includes `"Días Restantes"` column with accurate values. |
| 6 | Edge case | Teacher's `APROBADA` days > `motivo.diasCorresp` | `diasRestantes` / `diasRestantesPeriodo = 0`. |
| 7 | Error / Security | `ADMIN_UNIDAD` requests license from another unit | `403 Forbidden`. |
| 8 | Error | Non-existent license ID | `404 Not Found`. |
| 9 | Regression | Existing `LicenciaDetailDTO` fields (including RF-13 printable fields) | Unchanged and backward-compatible. |

---

# Post-implementation Validation

1. `mvn test -Dtest=LicenciaServiceTest,LicenciaControllerTest`
2. `mvn test` (full backend test suite)
3. Start backend locally and verify `GET /api/licencias`, `GET /api/licencias/{id}`, and `GET /api/licencias/exportar` with `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, and `AUDITOR` tokens.

---

# Non-functional notes

- **Performance**: In `LicenciaService.getActiveLicencias`, batch-fetch `APROBADA` leaves for all distinct `docenteId`s in the returned page via a single repository query (`findApprovedByDocenteIds`) and load `motivos_licencias` once, avoiding N+1 queries.
- **Security**: Strictly preserve unit-scoping for `ADMIN_UNIDAD`, read access for `AUDITOR`, and self-only ownership checks for `DOCENTE` in `LicenciaService.getLicenciaDetails`.
