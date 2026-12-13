# User Story Description

Provide a dynamic, on-the-fly calculation of a teacher's remaining leave days for the current academic cycle (`April 1 – March 31`), using the per-reason quotas already defined in `motivos_licencias.motivo_l_dias_corresp` and automatically deducting only `APROBADA` leaves within the active period (prorating cross-period leaves). Expose this leave balance in the teacher's profile (`GET /api/docentes/{id}`) so both the teacher and authorized viewers have real-time visibility without modifying the database schema or blocking existing leave request/approval workflows.

---

# Story (INVEST)

**As** a Teacher (*Docente*) viewing my profile in Atlas,  
**I want** to see my remaining leave days per leave reason (*motivo*) for the current academic cycle (`April 1 – March 31`), with days from my approved leaves automatically deducted,  
**So that** I always know how many leave days remain available in the current period.

---

# Analysis

#### Approach
- **Vertical Slice (Walking Skeleton)**: Introduce `LicenciaSaldoService`, `SaldoLicenciaDTO`, and `SaldoPorMotivoDTO` in `com.atlas.atlas_backend.licencia` (**R2-A**: purely dynamic on-the-fly calculation, no new DB tables).
- **Current Academic Cycle (`R1-C`)**:
  - Given `referenceDate` (defaults to `LocalDate.now()`):
    - If `referenceDate.getMonthValue() >= 4`: `periodoInicio = LocalDate.of(year, 4, 1)`, `periodoFin = LocalDate.of(year + 1, 3, 31)`, `periodoEtiqueta = year + "/" + (year + 1)`.
    - If `referenceDate.getMonthValue() < 4`: `periodoInicio = LocalDate.of(year - 1, 4, 1)`, `periodoFin = LocalDate.of(year, 3, 31)`, `periodoEtiqueta = (year - 1) + "/" + year`.
- **Quota Source (`B1-D`)**:
  - Load all `MotivoLicencia` rows (`motivo_l_dias_corresp`) as the per-reason quota for the academic cycle (independent of seniority or category).
- **Automatic Deduction & Prorating (`B2-Other`, `R1-C`)**:
  - Consider **only** teacher leaves with `estado` equal to `"APROBADA"` (case-insensitive). Leaves in `PENDIENTE`, `RECHAZADA`, or `FINALIZADA` do **not** deduct days.
  - For each `APROBADA` leave:
    - Resolve `licStart = licencia.getFechaInicio()` and `licEnd = LicenciaExpirationService.resolveEffectiveEndDate(licencia)`. If `licEnd == null` and `cantidadDias != null && cantidadDias > 0`, compute `licEnd = licStart.plusDays(cantidadDias - 1)`.
    - If `licStart == null || licEnd == null || licEnd.isBefore(periodoInicio) || licStart.isAfter(periodoFin)` → `0` days counted.
    - Otherwise, compute inclusive overlap:
      `overlapStart = licStart.isBefore(periodoInicio) ? periodoInicio : licStart`,
      `overlapEnd = licEnd.isAfter(periodoFin) ? periodoFin : licEnd`,
      `diasEnPeriodo = (int) ChronoUnit.DAYS.between(overlapStart, overlapEnd) + 1`.
  - Group `diasEnPeriodo` by `motivo.getId()`.
  - For each `MotivoLicencia`:
    - `diasCorrespondientes = motivo.getDiasCorresp() != null ? motivo.getDiasCorresp() : 0`
    - `diasUtilizados = sum(diasEnPeriodo for motivo)`
    - `diasRestantes = Math.max(0, diasCorrespondientes - diasUtilizados)`
  - Compute aggregate totals (`diasAsignadosTotales`, `diasUtilizadosTotales`, `diasRestantesTotales`) across all motivos.
- **Profile Integration**: Embed `SaldoLicenciaDTO saldoLicencia` into `DocenteDetailsDTO`, populated inside `DocenteService.getTeacherProfile(id)` (also invoked by `getTeacherProfileForSelf(id, username)`).
- **Validation Impact (`R3-A`)**: Purely informational/read-only in RF-14; `POST /api/licencias/solicitar` and `PUT /api/licencias/{id}/aprobar` keep their existing validation rules without adding new balance blockers.
- **In-scope**:
  - `LicenciaSaldoService`, `SaldoLicenciaDTO`, `SaldoPorMotivoDTO`.
  - Embedding `saldoLicencia` in `DocenteDetailsDTO` (`GET /api/docentes/{id}`).
- **Out-of-scope**:
  - Admin active-licenses listing, detail, and export enrichment (covered in `spec-02`).
  - Blocking leave requests/approvals based on remaining balance (**R3-A**).
  - Persisted leave-balance tables (**R2-A**).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` (Spring Boot / Java) |
| **Classes** | `src/main/java/com/atlas/atlas_backend/licencia/LicenciaSaldoService.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/licencia/SaldoLicenciaDTO.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/licencia/MotivoLicenciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaExpirationService.java`<br>`src/main/java/com/atlas/atlas_backend/usuario/DocenteDetailsDTO.java`<br>`src/main/java/com/atlas/atlas_backend/usuario/DocenteService.java`<br>`src/main/java/com/atlas/atlas_backend/usuario/DocenteController.java` |
| **Method / mapping** | `DocenteService.getTeacherProfile(Integer id)` and `DocenteService.getTeacherProfileForSelf(Integer id, String username)` → populate `dto.setSaldoLicencia(licenciaSaldoService.calcularSaldoDocente(licencias, LocalDate.now()))`. |

---

# Context

- Source requirement: [raw-requirement.md](./raw-requirement.md)
- Resolved decisions: [open-questions.md](./open-questions.md) (`B1: D`, `B2: Other [solo APROBADA]`, `R1: C`, `R2: A`, `R3: A`)
- Next slice: [spec-02-dias-restantes-licencias-activas-admin.md](./spec-02-dias-restantes-licencias-activas-admin.md)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)

---

# Acceptance Criteria

### Scenario 1: Happy flow — Teacher views remaining leave days per motivo in their profile
- **Given** an authenticated `DOCENTE` and the reference date is `2026-06-15` (current academic cycle `2026-04-01` to `2027-03-31`)
- **And** `motivos_licencias` defines `Maternidad (90)`, `Enfermedad (30)`, `Estudio (15)`, and `Razones Particulares (6)`
- **And** the teacher has one `APROBADA` leave for `Enfermedad` from `2026-05-01` to `2026-05-10` (`10` days)
- **When** the teacher requests their own profile via `GET /api/docentes/{id}`
- **Then** the response returns `200 OK`
- **And** `saldoLicencia.periodoInicio` is `2026-04-01`, `saldoLicencia.periodoFin` is `2027-03-31`, and `saldoLicencia.periodoEtiqueta` is `"2026/2027"`
- **And** in `saldoLicencia.saldosPorMotivo`, `Enfermedad` has `diasCorrespondientes = 30`, `diasUtilizados = 10`, and `diasRestantes = 20`
- **And** the other motivos (`Maternidad`, `Estudio`, `Razones Particulares`) have `diasUtilizados = 0` and `diasRestantes = diasCorrespondientes`.

### Scenario 2: Happy flow — Non-APROBADA leaves (`PENDIENTE`, `RECHAZADA`, `FINALIZADA`) do not deduct days
- **Given** an authenticated `DOCENTE` in the current academic cycle `2026-04-01` to `2027-03-31`
- **And** the teacher has leaves for `Estudio` in states `PENDIENTE` (`5` days), `RECHAZADA` (`4` days), and `FINALIZADA` (`6` days), and no `APROBADA` leaves
- **When** the teacher requests their profile via `GET /api/docentes/{id}`
- **Then** for `Estudio`, `diasUtilizados` equals `0` and `diasRestantes` equals `15`.

### Scenario 3: Happy flow — Academic cycle boundary (Jan–Mar) and prorating of cross-period leaves
- **Given** the reference date is `2027-02-10` (so the current academic cycle is `2026-04-01` to `2027-03-31`)
- **And** the teacher has an `APROBADA` leave for `Enfermedad` from `2026-03-25` to `2026-04-05` (`5` days fall inside `2026-04-01..2027-03-31`)
- **And** another `APROBADA` leave for `Enfermedad` from `2027-03-29` to `2027-04-03` (`3` days fall inside `2026-04-01..2027-03-31`)
- **When** the balance is calculated for `2027-02-10`
- **Then** `Enfermedad` reports `diasUtilizados = 8` (`5 + 3`) and `diasRestantes = 22`.

### Scenario 4: Happy flow — Teacher with no designations or no leaves still receives full per-motivo quotas
- **Given** a `DOCENTE` with no designations or no leaves
- **When** their profile is requested via `GET /api/docentes/{id}`
- **Then** the response returns `200 OK`
- **And** `saldoLicencia.saldosPorMotivo` lists every motivo from `motivos_licencias` with `diasUtilizados = 0` and `diasRestantes = diasCorrespondientes`.

### Scenario 5: Unhappy flow — Consumed `APROBADA` days exceed `motivo.diasCorresp` (floor at zero)
- **Given** a `DOCENTE` with an `APROBADA` leave for `Enfermedad` (`diasCorresp = 30`) whose prorated days in the current academic cycle equal `45`
- **When** their profile is requested via `GET /api/docentes/{id}`
- **Then** `Enfermedad` reports `diasUtilizados = 45` and `diasRestantes = 0` (never negative).

### Scenario 6: Authorization — Teacher cannot view another teacher's profile or leave balance
- **Given** an authenticated `DOCENTE` with user ID `10`
- **When** they request `GET /api/docentes/25`
- **Then** the system rejects the request with `403 Forbidden`.

---

# Test Plan

#### Context
- Unit tests with JUnit 5 + Mockito (`LicenciaSaldoServiceTest`, `DocenteServiceTest`) using deterministic reference dates covering both halves of the academic cycle (`2026-06-15` and `2027-02-10`).

#### Scenarios

| # | Type | Scenario | Expected Result |
|---|------|----------|-----------------|
| 1 | Success | `referenceDate = 2026-06-15`, 1 `APROBADA` leave (`Enfermedad`, 10 days) | Cycle `2026-04-01..2027-03-31`; `Enfermedad` has `diasUtilizados = 10`, `diasRestantes = 20`. |
| 2 | Alternative success | `referenceDate = 2027-02-10` (Jan–Mar) | Cycle resolves to `2026-04-01..2027-03-31` (`"2026/2027"`). |
| 3 | Alternative success | Leaves in `PENDIENTE`, `RECHAZADA`, and `FINALIZADA` states | None deducts; `diasUtilizados = 0`. |
| 4 | Alternative success | `APROBADA` leave crossing `04-01` or `03-31` boundary | Only inclusive days inside `[periodoInicio, periodoFin]` are counted. |
| 5 | Alternative success | `APROBADA` leave wholly outside current academic cycle | `0` days counted. |
| 6 | Edge case | `APROBADA` days > `motivo.diasCorresp` (e.g., mock data `RES-2026-500` with 183 days on `Maternidad` 90) | `diasUtilizados = 183`, `diasRestantes = 0` (floored at 0). |
| 7 | Edge case | Teacher with 0 designations / 0 leaves | All motivos returned with `diasUtilizados = 0`, `diasRestantes = diasCorrespondientes`. |
| 8 | Error / Security | `DOCENTE` requests another teacher's `/api/docentes/{otherId}` | `403 Forbidden`. |
| 9 | Regression | Existing `DocenteDetailsDTO` fields and RF-12/RF-13 validation rules | Unchanged and backward-compatible. |

---

# Post-implementation Validation

1. `mvn test -Dtest=LicenciaSaldoServiceTest,DocenteServiceTest`
2. `mvn test` (full backend test suite)
3. Start backend locally and verify `GET /api/docentes/{id}` as `DOCENTE` and `ADMIN_GLOBAL` returns `saldoLicencia` with expected academic-cycle dates and per-motivo balances.

---

# Non-functional notes

- **Performance**: `DocenteService.getTeacherProfile` already loads the teacher's `licencias`; `LicenciaSaldoService` should compute the balance from that in-memory list plus a single `motivoLicenciaRepository.findAll()` query (no N+1 queries).
- **Determinism**: Accept `LocalDate referenceDate` in `LicenciaSaldoService` so all academic-cycle boundary and prorating logic is 100% deterministic and unit-testable.
- **Security**: Preserve existing `@PreAuthorize` and `getTeacherProfileForSelf` ownership enforcement in `DocenteController` / `DocenteService`.
