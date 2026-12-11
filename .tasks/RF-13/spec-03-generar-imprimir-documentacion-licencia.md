# User Story Description

Following the exact same documentation pattern established for teacher designations and redesignations (**RF-09 / RF-37**, decision **R1**), when an administrator approves a leave request (**RF-13**), the backend returns an enriched institutional DTO containing all legal, teacher, position, leave, and issuer data so the **frontend** can render the official leave resolution/certificate and enable direct printing (`window.print()` / browser PDF export) immediately upon approval or later when consulting the leave detail (`GET /api/licencias/{id}`).

---

# Story (INVEST)

```
**As** a Global Administrator, Academic Unit Administrator, or the Teacher who requested the leave
**I want** the system to return complete, standardized institutional leave data upon approval and on detail retrieval
**So that** the frontend can render and print the official leave documentation linked to the teacher without requiring manual document drafting or duplicate backend PDF templating.
```

---

# Analysis

## Approach

Vertical slice aligned with **RF-09 (B3-A)** and **RF-37**:
1. **Enriched Approval Response (`GestionLicenciaResponseDTO`)**:
   - Returned by `PUT /api/licencias/{id}/aprobar` (`spec-02`), embedding the complete `LicenciaDetailDTO` (including `nroResolucion`, `docenteLegajo`, `docenteNombreCompleto`, `docenteDni`, `docenteCuil`, `docenteEmail`, `unidadNombre`, `designacionNroResolucion`, `cargosDetalle`, `motivoNombre`, `fechaInicio`, `cantidadDias`, `fechaFinEstim`, `observaciones`, `estado = "APROBADA"`, and `documentacionAdjunta`) plus issuance metadata:
     - `aprobadoPorNombre` (full name of the approving administrator)
     - `fechaEmision` (`LocalDateTime` of approval)
     - `estadoAplicadoInmediatamente` (`boolean` indicating whether `"Licencia"` took effect immediately or is scheduled for `fechaInicio`, per **B2-B**)
     - `mensaje` (confirmation message)
2. **Re-printable Detail Retrieval (`GET /api/licencias/{id}`)**:
   - Allow `DOCENTE` role (in addition to `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, `ADMIN_DE_UNIDAD`, `AUDITOR`) to query `GET /api/licencias/{id}` **strictly for their own leaves** (`licencia.designacion.usuarioId == docente.id`, returning `403 Forbidden` for any other teacher's leave).
   - Ensure `LicenciaDetailDTO` consistently carries every field needed by the frontend printable template so both administrators and the teacher can re-open and print the official leave document at any time.

### In-Scope
- Enriched institutional DTO fields in `GestionLicenciaResponseDTO` and `LicenciaDetailDTO` for frontend PDF/print rendering (consistent with RF-09/RF-37).
- Owner-scoped `DOCENTE` read access to `GET /api/licencias/{id}` so the teacher can view and print their approved leave documentation.

### Out-of-Scope
- Server-side binary PDF generation via OpenPDF (explicitly excluded per **R1** to match designación/redesignación).
- Digital cryptographic signatures (PKI).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/licencia/LicenciaDetailDTO.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/GestionLicenciaResponseDTO.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaController.java`<br>`src/main/java/com/atlas/atlas_backend/licencia/LicenciaService.java` |
| **Method / mapping** | Approval response in `PUT /api/licencias/{id}/aprobar` and owner-scoped `DOCENTE` access in `GET /api/licencias/{id}` |

---

# Context

- Raw requirement: [raw-requirement.md](./raw-requirement.md)
- Open questions & blockers: [open-questions.md](./open-questions.md) (`R1` — resolved: match RF-09/RF-37 pattern)
- Reference pattern: [../RF-09/open-questions.md](../RF-09/open-questions.md) (`B3-A`)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)
- Index: [index-spec.md](./index-spec.md)
- Upstream dependency: [spec-02-aprobar-rechazar-licencia.md](./spec-02-aprobar-rechazar-licencia.md)

---

# Acceptance Criteria

### Scenario 1: Happy path — Approval response contains complete institutional data for frontend PDF/print rendering
- **Given** an authenticated `ADMIN_GLOBAL` (or `ADMIN_UNIDAD` of the request's unit)
- **And** a valid `PENDIENTE` leave request `id = 10`
- **When** the administrator approves the request via `PUT /api/licencias/10/aprobar`
- **Then** the `200 OK` response (`GestionLicenciaResponseDTO`) includes all fields required to render the printable leave document: `nroResolucion`, `estado = "APROBADA"`, `fechaEmision`, `aprobadoPorNombre`, and full `detalle` (`LicenciaDetailDTO` with `docenteLegajo`, `docenteNombreCompleto`, `docenteDni`, `docenteCuil`, `unidadNombre`, `cargosDetalle`, `motivoNombre`, `fechaInicio`, `cantidadDias`, `fechaFinEstim`, `observaciones`)

### Scenario 2: Happy path — Owner teacher retrieves their own approved leave details to print documentation
- **Given** an authenticated `DOCENTE` who owns approved leave `id = 10`
- **When** the teacher sends `GET /api/licencias/10`
- **Then** the system returns `200 OK` with the complete `LicenciaDetailDTO` including `nroResolucion`, `docenteLegajo`, `cargosDetalle`, `motivoNombre`, dates, and `estado = "APROBADA"`

### Scenario 3: Unhappy path — Teacher attempts to access another teacher's leave documentation
- **Given** an authenticated `DOCENTE` who does NOT own leave `id = 10`
- **When** the teacher sends `GET /api/licencias/10`
- **Then** the system rejects the request with `403 Forbidden`

---

# Test Plan

## Context
- Spring Boot test context with approved leave fixtures for two different teachers in different units.

## Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | `ADMIN_GLOBAL` approves leave and inspects `GestionLicenciaResponseDTO` | Contains `nroResolucion`, `fechaEmision`, `aprobadoPorNombre`, and complete `LicenciaDetailDTO` |
| 2 | Success | Owner `DOCENTE` calls `GET /api/licencias/{id}` | `200 OK`, complete `LicenciaDetailDTO` returned |
| 3 | Error | Non-owner `DOCENTE` calls `GET /api/licencias/{id}` | `403 Forbidden` |
| 4 | Error | Out-of-unit `ADMIN_UNIDAD` calls `GET /api/licencias/{id}` | `403 Forbidden` |

---

# Post-implementation Validation

1. `./mvnw clean test`
2. Verify `GestionLicenciaResponseDTO` and `LicenciaDetailDTO` JSON contracts match the fields expected by the frontend print/PDF component.

---

# Non-functional notes

- **Security**: `DOCENTE` access to `GET /api/licencias/{id}` must strictly validate ownership (`designacion.usuarioId == authenticatedDocente.id`) server-side.
- **Consistency**: Field naming and null-handling in `LicenciaDetailDTO` / `GestionLicenciaResponseDTO` should stay consistent with `DesignacionResponseDTO` (RF-09/RF-37).

---

# Open questions

All open questions in [open-questions.md](./open-questions.md) are resolved (`R1` = match RF-09/RF-37 frontend DTO printable document pattern).
