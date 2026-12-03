# User Story Description

Expose a REST API endpoint (`GET /api/tramites`) allowing `Administrador Global`, `Administrador de Unidad`, and `Auditor` users to consult the chronological history of teacher procedures (*trámites*), applying dynamic optional filters (teacher, procedure type, status, date range, responsible user, academic unit) and enforcing strict academic unit isolation for `ADMIN_UNIDAD`.

---

# Story (INVEST)

**As** a Global Administrator, Unit Administrator, or Auditor  
**I want** to view and filter a chronological list of teachers' procedures (showing type, date, status, and responsible user)  
**So that** I can track the administrative history of each teacher within my authorized scope.

---

# Analysis

#### Approach
- **Vertical Slice 2 (Query & RBAC):**
  1. Create `TramiteResponseDTO` (reusing or mirroring `UsuarioResumenDTO`) containing: `id`, `tipoTramite`, `fechaHora`, `estado`, `usuarioResponsable`, `docenteId`, `docenteNombreCompleto`, `unidadId`, `nroResolucion`, `descripcion`.
  2. Extend `TramiteRepository` with `JpaSpecificationExecutor<Tramite>` and implement `TramiteSpecification` supporting dynamic optional filters:
     - `docenteId` (exact match on `docente.id`)
     - `docente` (case-insensitive `LIKE` on `docente.nombre` or `docente.apellido`)
     - `tipoTramite` (`TipoTramite` enum)
     - `estado` (`EstadoTramite` enum)
     - `fechaDesde` / `fechaHasta` (inclusive `LocalDateTime` bounds: `00:00:00` to `23:59:59.999999999`)
     - `usuarioResponsableId` (exact match on `usuarioResponsable.id`)
     - `unidadId` (forced automatically for `ADMIN_UNIDAD`; optional filter for `ADMIN_GLOBAL` and `AUDITOR`)
  3. Validate date range: if `fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)`, throw `IllegalArgumentException` → `400 Bad Request`.
  4. Default sorting: `fechaHora DESC, id DESC` with Spring Data `Pageable` (`page=0`, `size=20`).
  5. Create `TramiteController` exposing `GET /api/tramites` secured with `@PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMIN_UNIDAD', 'AUDITOR')")`.
  6. Enforce RBAC in `TramiteService.consultarHistorial(...)`:
     - If authenticated user has role `ADMIN_UNIDAD`, ignore any incoming `unidadId` query param and force `unidadId = adminUnidad.unidad.id`.
     - If authenticated user has role `ADMIN_GLOBAL` or `AUDITOR`, allow querying across all units (per `open-questions.md` R1).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/tramite/TramiteController.java` (new), `TramiteResponseDTO.java` (new), `TramiteSpecification.java` (new), `TramiteService.java`, `TramiteRepository.java` |
| **Security** | `src/main/java/com/atlas/atlas_backend/security/` |

---

# Context

- [raw-requirement.md](./raw-requirement.md)
- [open-questions.md](./open-questions.md) (R1, R2, M1, M2)
- [spec-01-modelo-registro-tramites.md](./spec-01-modelo-registro-tramites.md)

---

# Acceptance Criteria

### Scenario 1: Global Administrator or Auditor lists all trámites chronologically (Happy Path)
- **Given** an authenticated `ADMIN_GLOBAL` or `AUDITOR` user
- **And** multiple `Tramite` records exist for teachers across different academic units and dates
- **When** the user sends `GET /api/tramites` without filters
- **Then** the response status is `200 OK`
- **And** the returned page is ordered from most recent to oldest (`fechaHora DESC, id DESC`)
- **And** each item includes `tipoTramite`, `fechaHora`, `estado`, `usuarioResponsable`, `docenteId`, and `docenteNombreCompleto`.

### Scenario 2: Unit Administrator sees only teachers from their own unit
- **Given** an authenticated `ADMIN_UNIDAD` assigned to `Unidad` 1
- **And** trámites exist for teachers in `Unidad` 1 and `Unidad` 2
- **When** the user sends `GET /api/tramites` (even if passing `unidadId=2`)
- **Then** the response status is `200 OK`
- **And** only trámites belonging to `Unidad` 1 are returned.

### Scenario 3: Combined filtering by teacher, procedure type, and date range
- **Given** an authenticated authorized user
- **When** the user sends `GET /api/tramites?docente=Gomez&tipoTramite=LICENCIA&fechaDesde=2026-01-01&fechaHasta=2026-06-30`
- **Then** the response status is `200 OK`
- **And** only records matching all provided filters within the user's authorized scope are returned.

### Scenario 4: No matching trámites found
- **Given** an authenticated authorized user
- **When** the user sends `GET /api/tramites?docente=Inexistente`
- **Then** the response status is `200 OK`
- **And** the response body contains `content: []` and `totalElements: 0` so the frontend can display the empty-state message.

### Scenario 5: Invalid date range (Unhappy Path)
- **Given** an authenticated authorized user
- **When** the user sends `GET /api/tramites?fechaDesde=2026-06-30&fechaHasta=2026-01-01`
- **Then** the response status is `400 Bad Request` with a descriptive error message.

### Scenario 6: Unauthorized role attempts to access trámites history (Unhappy Path)
- **Given** an authenticated user with role `DOCENTE` (or an unauthenticated request)
- **When** the user sends `GET /api/tramites`
- **Then** the system rejects the request with `403 Forbidden` (or `401 Unauthorized` if unauthenticated).
