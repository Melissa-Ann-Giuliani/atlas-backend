# User Story Description

Once a teacher's resignation is registered (**RF-15 / spec-01**), the system must generate the appropriate institutional documentation linked to the teacher and allow printing it immediately or re-opening it later. Following the documentation pattern established in **RF-09**, **RF-13**, and **RF-37**, the backend exposes an enriched institutional DTO both in the creation response (`POST /api/renuncias`) and in the detail/list retrieval endpoints (`GET /api/renuncias`, `GET /api/renuncias/{id}`) so the frontend can render and print the official resignation certificate/resolution.

---

# Story (INVEST)

```
**As** a Global Administrator, Academic Unit Administrator, Auditor, or the resigned Teacher
**I want** to retrieve complete, standardized institutional resignation documentation linked to the teacher
**So that** I can view and print the official resignation record immediately after registration or at any later time.
```

---

# Analysis

## Approach

Vertical slice aligned with **RF-09 (B3-A)**, **RF-13 (spec-03)**, and **RF-37**:
1. **Enriched Registration & Detail DTO (`RenunciaDetailDTO` / `RenunciaResponseDTO`)**:
   - Includes all institutional fields required for frontend printable rendering (`window.print()` / browser PDF export):
     - `renunciaId`, `nroResolucion`, `estado` (`PARTE_NOVEDADES`, `RESUELTA`, `EFECTIVA`), `fecha` (registration date), `fechaEfectiva`, `observaciones`
     - `motivoId`, `motivoNombre`
     - Teacher data: `docenteId`, `docenteLegajo`, `docenteNombreCompleto`, `docenteDni`, `docenteCuil`, `docenteEmail`
     - Designation & position data: `designacionId`, `designacionNroResolucion`, `unidadNombre`, `cargosDetalle` (code, category, dedication, character, unit)
     - Issuance metadata: `registradoPorNombre`, `fechaEmision`
     - Attached files: `documentacionAdjunta` (`List<ArchivoAdjuntoDTO>`, downloadable via `/api/archivos/descargar/{nombreEncriptado}`)
2. **Listing & Detail Endpoints**:
   - `GET /api/renuncias`: paginated list with optional filters (`docenteId`, `motivoId`, `unidadId`, `fechaDesde`, `fechaHasta`) for `ADMIN_GLOBAL`, `ADMIN_UNIDAD` (scoped to their unit), and `AUDITOR`.
   - `GET /api/renuncias/{id}`: full `RenunciaDetailDTO` accessible by `ADMIN_GLOBAL`, `ADMIN_UNIDAD` (scoped to their unit), `AUDITOR`, and `DOCENTE` (strictly for their own resignations).

### In-Scope
- Enriched `RenunciaResponseDTO` returned on `POST /api/renuncias`.
- `GET /api/renuncias` paginated listing with unit scoping.
- `GET /api/renuncias/{id}` detail endpoint with role/unit/owner authorization for re-printing.

### Out-of-Scope
- Server-side binary PDF generation via OpenPDF (confirmed out-of-scope per **R2-A**).
- Digital cryptographic signatures (PKI).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/renuncia/RenunciaController.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaService.java`<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaDetailDTO.java` *(new)*<br>`src/main/java/com/atlas/atlas_backend/renuncia/RenunciaListDTO.java` *(new)* |
| **Method / mapping** | `GET /api/renuncias`, `GET /api/renuncias/{id}` |

---

# Context

- Raw requirement: [raw-requirement.md](./raw-requirement.md)
- Open questions & blockers: [open-questions.md](./open-questions.md) (`R2`)
- Reference pattern: [../RF-13/spec-03-generar-imprimir-documentacion-licencia.md](../RF-13/spec-03-generar-imprimir-documentacion-licencia.md)
- Solution diagrams: [solution-diagrams.md](./solution-diagrams.md)
- Index: [index-spec.md](./index-spec.md)
- Upstream dependency: [spec-01-registrar-renuncia-docente.md](./spec-01-registrar-renuncia-docente.md)

---

# Acceptance Criteria

### Scenario 1: Happy path — Creation response contains complete institutional data for printing
- **Given** an authenticated `ADMIN_GLOBAL` registers a valid resignation via `POST /api/renuncias`
- **When** the registration succeeds (`201 Created`)
- **Then** the response includes all institutional, teacher, designation, cargo, reason, effective date, observations, issuer, and attachment fields required for the frontend to render and print the resignation document.

### Scenario 2: Happy path — Retrieve resignation detail for re-printing
- **Given** an existing resignation `id = 12`
- **When** an authenticated `ADMIN_GLOBAL`, `ADMIN_UNIDAD` (of the same unit), `AUDITOR`, or the owner `DOCENTE` sends `GET /api/renuncias/12`
- **Then** the system returns `200 OK` with the complete `RenunciaDetailDTO` including `documentacionAdjunta`.

### Scenario 3: Unhappy path — Teacher attempts to access another teacher's resignation
- **Given** an authenticated `DOCENTE` who does NOT own resignation `id = 12`
- **When** they send `GET /api/renuncias/12`
- **Then** the system rejects the request with `403 Forbidden`.

### Scenario 4: Unhappy path — Out-of-unit Academic Unit Administrator attempts to view resignation detail
- **Given** an authenticated `ADMIN_UNIDAD` belonging to Unit A
- **And** resignation `id = 12` belongs to Unit B
- **When** they send `GET /api/renuncias/12`
- **Then** the system rejects the request with `403 Forbidden`.

---

# Test Plan

## Context
- Spring Boot test context with persisted resignations across two academic units and two teachers.

## Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | `GET /api/renuncias` as `ADMIN_GLOBAL` | `200 OK`, paginated list across all units |
| 2 | Success | `GET /api/renuncias` as `ADMIN_UNIDAD` | `200 OK`, only resignations from admin's unit |
| 3 | Success | `GET /api/renuncias/{id}` as owner `DOCENTE` | `200 OK`, complete `RenunciaDetailDTO` |
| 4 | Error | `GET /api/renuncias/{id}` as non-owner `DOCENTE` | `403 Forbidden` |
| 5 | Error | `GET /api/renuncias/{id}` as out-of-unit `ADMIN_UNIDAD` | `403 Forbidden` |

---

# Post-implementation Validation

1. `./mvnw clean test`
2. Verify `RenunciaDetailDTO` JSON contract aligns with the frontend printable document component.

---

# Non-functional notes

- **Security**: Ownership (`designacion.usuarioId == authenticatedDocente.id`) and unit scoping must be validated server-side.
- **Consistency**: Field naming and structure in `RenunciaDetailDTO` should align with `LicenciaDetailDTO` (RF-13) and `DesignacionResponseDTO` (RF-09/RF-37).

---

# Open questions

All open questions (`R2-A`) have been resolved in [open-questions.md](./open-questions.md).
