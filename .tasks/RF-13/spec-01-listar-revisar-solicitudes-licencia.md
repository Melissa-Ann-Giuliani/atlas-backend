# User Story Description

As part of the leave management workflow (**RF-13**), Global Administrators (`ADMIN_GLOBAL`) and Academic Unit Administrators (`ADMIN_UNIDAD`) need to list pending (and historical) teacher leave requests — aligned with the pending leaves modal already expected by the frontend — and open a complete review view ("Revisar") containing all teacher, position, leave, observation, and attachment details before deciding whether to approve or reject each request.

---

# Story (INVEST)

```
**As** a Global Administrator or Academic Unit Administrator
**I want** to view a filtered, paginated list of pending teacher leave requests and inspect the full details of a selected request (including file number, resolution number, teacher name, academic unit, position attributes, reason, dates, observations, and attachments)
**So that** I have all necessary context to review and evaluate each leave request accurately within my scope of authority.
```

---

# Analysis

## Approach

Vertical slice covering read-only administrative visibility for leave requests:
1. **Listing Endpoint (`GET /api/licencias/solicitudes`)** (**M1**):
   - Restricted to `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, and `ADMIN_DE_UNIDAD` (`@PreAuthorize`).
   - Returns a paginated `Page<LicenciaSolicitudListDTO>` with optional filters: `estado` (default `"PENDIENTE"`, supporting `"APROBADA"`, `"RECHAZADA"`, `"FINALIZADA"`, or `"TODAS"`), `search` (teacher name, surname, legajo, resolution number, or reason), `motivoId`, `fechaDesde`, `fechaHasta`, and `unidadId`.
   - Enforces unit-scoping: if the authenticated user is `ADMIN_UNIDAD`, `effectiveUnidadId` is always forced to the administrator's own unit (ignoring any client-supplied `unidadId`), matching `LicenciaService.getActiveLicencias`.
   - *Frontend alignment note (**M1**)*: Verify during implementation that the route/response shape matches the pending-leaves modal already present in the frontend (`GET /api/licencias/solicitudes` with `totalElements` providing the pending count directly, avoiding redundant endpoints unless the frontend modal expects a specific path).
2. **Review Detail Enhancement (`GET /api/licencias/{id}`)** (**M2-A**):
   - Extend `LicenciaDetailDTO` and `LicenciaService.getLicenciaDetails` to include:
     - `docenteLegajo` (`Docente.legajo`)
     - `observaciones` (`Licencia.observaciones`)
     - `motivoRechazo` (`Licencia.motivoRechazo`, nullable — populated when rejected, **B3-B**)
     - Actual `estado` from `Licencia.estado` (`PENDIENTE`, `APROBADA`, `RECHAZADA`, `FINALIZADA`) instead of hardcoding `"Activa"`/`"Finalizada"` solely from `isLicenciaActiva`.
   - Existing unit-scoping check in `getLicenciaDetails` remains enforced (`403 Forbidden` if an `ADMIN_UNIDAD` attempts to inspect a request outside their unit).

### In-Scope
- Paginated listing of leave requests (`GET /api/licencias/solicitudes`), aligned with the frontend pending-leaves modal.
- Full review detail view (`GET /api/licencias/{id}`) with all fields listed in RF-13 raw requirements and downloadable attachment metadata.
- Role-based and unit-scoped authorization.

### Out-of-Scope
- Approving or rejecting a leave request (`spec-02`).
- Printable document contract and teacher self-access to approved leave details (`spec-03`).
- Modifying existing `GET /api/licencias` behavior for active approved leaves (must remain regression-free).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/licencia/LicenciaController.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaService.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaRepository.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaDetailDTO.java`<br>`src/main/java/com/atlas/atlas_backend/archivo/ArchivoController.java` |
| **Method / mapping** | New `GET /api/licencias/solicitudes` in `LicenciaController`; update `LicenciaService.getLicenciaDetails(...)` and `LicenciaDetailDTO` |

---

# Context

- Raw requirement: [raw-requirement.md](./raw-requirement.md)
- Open questions & blockers: [open-questions.md](./open-questions.md) (`M1`, `M2` — resolved)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)
- Index: [index-spec.md](./index-spec.md)
- Upstream dependency: [../RF-12/spec-01-solicitar-licencia.md](../RF-12/spec-01-solicitar-licencia.md)

---

# Acceptance Criteria

### Scenario 1: Happy path — Global Administrator lists pending leave requests
- **Given** an authenticated user with role `ADMIN_GLOBAL`
- **And** there are `PENDIENTE`, `APROBADA`, and `RECHAZADA` leave records across multiple academic units
- **When** the administrator sends `GET /api/licencias/solicitudes` (without explicit `estado` filter)
- **Then** the system returns `200 OK` with a paginated list (`Page<LicenciaSolicitudListDTO>`) containing only `PENDIENTE` leave requests across all units
- **And** each item includes `id`, `docenteLegajo`, `docenteNombreCompleto`, `unidadNombre`, `motivoNombre`, `fechaInicio`, `fechaFinEstim`, `cantidadDias`, `estado`, and `tieneAdjuntos`

### Scenario 2: Happy path — Unit Administrator lists leave requests scoped to their unit
- **Given** an authenticated user with role `ADMIN_UNIDAD` assigned to unit `U1`
- **And** there are `PENDIENTE` leave requests in unit `U1` and unit `U2`
- **When** the administrator sends `GET /api/licencias/solicitudes` (even if passing `unidadId = U2`)
- **Then** the system returns `200 OK` containing only leave requests whose designation/cargo belongs to unit `U1`

### Scenario 3: Happy path — Administrator reviews full details of a pending leave request
- **Given** an authenticated `ADMIN_GLOBAL` (or `ADMIN_UNIDAD` owning the request's unit)
- **And** a `PENDIENTE` leave request exists with observations and attached files
- **When** the administrator sends `GET /api/licencias/{id}`
- **Then** the system returns `200 OK` with `LicenciaDetailDTO` containing:
  - `docenteLegajo`, `docenteNombreCompleto`
  - `nroResolucion` (`null` while pending)
  - `unidadNombre` and `cargosDetalle` (`categoria`, `dedicacion`, `caracter`)
  - `motivoId`, `motivoNombre`, `motivoDiasCorresp`
  - `fechaInicio`, `cantidadDias`, `fechaFinEstim`, `fechaFin`
  - `observaciones`
  - `motivoRechazo` (`null` while pending)
  - `estado = "PENDIENTE"`
  - `documentacionAdjunta` with file metadata (`id`, `nombreOriginal`, `nombreEncriptado`, `tipoContenido`, `tamano`)

### Scenario 4: Unhappy path — Unit Administrator attempts to review a request from another unit
- **Given** an authenticated `ADMIN_UNIDAD` assigned to unit `U1`
- **And** a leave request `id = 50` belongs to a designation in unit `U2`
- **When** the administrator sends `GET /api/licencias/50`
- **Then** the system rejects the request with `403 Forbidden`

### Scenario 5: Unhappy path — Leave request does not exist
- **Given** an authenticated `ADMIN_GLOBAL`
- **When** the administrator sends `GET /api/licencias/99999`
- **Then** the system returns `404 Not Found`

### Scenario 6: Unhappy path — Unauthorized role attempts to list leave requests
- **Given** an authenticated user with role `DOCENTE` or `AUDITOR`
- **When** the user sends `GET /api/licencias/solicitudes`
- **Then** the system rejects the request with `403 Forbidden`

---

# Test Plan

## Context
- Spring Boot test context with seeded data:
  - 2 academic units (`U1`, `U2`), each with an `ADMIN_UNIDAD`, a `Docente` with `legajo`, active `Designacion`, and `Cargo` (`Categoria`, `Dedicacion`, `Caracter`).
  - Leave requests in states `PENDIENTE`, `APROBADA`, and `RECHAZADA`, some with `Archivo` records (`tipoTramite = "LICENCIA"`).

## Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | `ADMIN_GLOBAL` calls `GET /api/licencias/solicitudes` | `200 OK`, only `PENDIENTE` requests from all units |
| 2 | Success | `ADMIN_GLOBAL` calls `GET /api/licencias/solicitudes?estado=TODAS&motivoId=1` | `200 OK`, filtered requests across all states for reason 1 |
| 3 | Success | `ADMIN_UNIDAD` (`U1`) calls `GET /api/licencias/solicitudes?unidadId=U2` | `200 OK`, forced to `U1` records only |
| 4 | Success | `ADMIN_GLOBAL` calls `GET /api/licencias/{id}` for a `PENDIENTE` request with attachments | `200 OK`, includes `docenteLegajo`, `observaciones`, `estado = "PENDIENTE"`, `cargosDetalle`, `documentacionAdjunta` |
| 5 | Error | `ADMIN_UNIDAD` (`U1`) calls `GET /api/licencias/{id}` for a `U2` request | `403 Forbidden` |
| 6 | Error | `ADMIN_GLOBAL` calls `GET /api/licencias/99999` | `404 Not Found` |
| 7 | Error | `DOCENTE` calls `GET /api/licencias/solicitudes` | `403 Forbidden` |
| 8 | Regression | `GET /api/licencias` returns only active approved leaves | `PENDIENTE` and `RECHAZADA` requests are excluded |

---

# Post-implementation Validation

1. `./mvnw clean test`
2. Verify unit/integration tests for `LicenciaController`, `LicenciaService`, and `LicenciaRepository`.
3. Verify `GET /api/licencias` still excludes `PENDIENTE` and `RECHAZADA` requests.
4. Confirm alignment with the frontend modal consuming pending leave requests (**M1**).

---

# Non-functional notes

- **Security / Data Isolation**: `ADMIN_UNIDAD` must never be able to enumerate or read leave requests or attachments belonging to another academic unit by manipulating query or path parameters.
- **Query Performance**: The paginated listing query must use projection DTOs (`LicenciaSolicitudListDTO`) and avoid N+1 queries when resolving teacher, reason, and unit fields.

---

# Open questions

All open questions in [open-questions.md](./open-questions.md) are resolved (`M1` = align with existing frontend pending-leaves modal, `M2` = **Option A**).
