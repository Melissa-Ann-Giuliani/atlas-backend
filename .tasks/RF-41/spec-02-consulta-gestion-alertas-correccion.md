# User Story Description

Expose REST endpoints so `ADMIN_GLOBAL` and `ADMIN_UNIDAD` can list, filter, and resolve (`PENDIENTE` -> `RESUELTA` / `DESCARTADA`) teacher data correction alerts submitted via `spec-01`. `ADMIN_GLOBAL` sees alerts across all academic units, while `ADMIN_UNIDAD` only sees and manages alerts for teachers associated with their own `Unidad`.

---

# Story (INVEST)

**As** a Global Administrator or Unit Administrator  
**I want** to view pending teacher data correction alerts within my scope and mark them as resolved or discarded  
**So that** I can track reported errors, apply the necessary corrections in the teacher's profile, and close the loop with full traceability.

---

# Analysis

#### Approach
- **Vertical Slice 2 (Admin Inbox & Resolution):**
  1. **Query Endpoint (`GET /api/alertas-correccion`):**
     - Secured with `@PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")`.
     - Filters: `estado` (`PENDIENTE`, `RESUELTA`, `DESCARTADA`), `docenteId`, `unidadId`, plus standard Spring Data pagination (`page=0`, `size=20`, sorted by `fechaCreacion DESC, id DESC`).
     - **Unit Scoping for `ADMIN_UNIDAD`:** Resolve the authenticated `AdminUnidad`'s `unidadId` and force the query to only return alerts whose `docente` holds at least one `Cargo` in that `unidadId` (ignoring any external `unidadId` query parameter).
     - `ADMIN_GLOBAL` can view all alerts (including alerts for teachers without assigned cargos/units) and optionally filter by `unidadId`.
  2. **Status Update Endpoint (`PATCH /api/alertas-correccion/{id}/estado`):**
     - Accepts `{ "estado": "RESUELTA" | "DESCARTADA" }`.
     - Validates the alert exists (`404 Not Found`), is currently `PENDIENTE` (`409 Conflict` if already closed), and—if caller is `ADMIN_UNIDAD`—verifies the alert's `docente` belongs to the caller's `Unidad` (`403 Forbidden` otherwise).
     - Sets `estado`, `resueltoPor = authenticatedUsuario`, and `fechaResolucion = LocalDateTime.now()`.
- **In Scope:** Paginated alert listing, unit-scoped RBAC, status transition (`PENDIENTE` -> `RESUELTA` / `DESCARTADA`).
- **Out of Scope:** Sending follow-up emails back to the reporter when resolved (future enhancement), deleting alerts physically.

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **New Classes** | `src/main/java/com/atlas/atlas_backend/notification/AlertaCorreccionController.java`, `AlertaCorreccionSpecification.java`, `ActualizarEstadoAlertaRequest.java` |
| **Modified Classes** | `src/main/java/com/atlas/atlas_backend/notification/AlertaCorreccionService.java`, `AlertaCorreccionRepository.java` |

---

# Context

- [raw-requirement.md](./raw-requirement.md)
- [open-questions.md](./open-questions.md) (B1, B3)
- [spec-01-notificar-error-dato-docente.md](./spec-01-notificar-error-dato-docente.md)
- [solution-diagrams.md](./solution-diagrams.md)

---

# Acceptance Criteria

### Scenario 1: Global Administrator lists all correction alerts (Happy Path)
- **Given** an authenticated `ADMIN_GLOBAL` and multiple `AlertaCorreccion` records across different units (including a teacher without unit)
- **When** they send `GET /api/alertas-correccion?estado=PENDIENTE&page=0&size=20`
- **Then** the system returns `200 OK` with a paginated `Page<AlertaCorreccionResponseDTO>` ordered by `fechaCreacion DESC` containing all matching pending alerts.

### Scenario 2: Unit Administrator only sees alerts for teachers in their unit (Happy Path — Unit Isolation)
- **Given** an authenticated `ADMIN_UNIDAD` belonging to `Unidad` `1`
- **And** pending alerts exist for Teacher A (in `Unidad` `1`) and Teacher B (in `Unidad` `2`)
- **When** they send `GET /api/alertas-correccion` (even if passing `unidadId=2`)
- **Then** the system returns `200 OK` containing only the alerts for Teacher A.

### Scenario 3: Administrator resolves a pending alert (Happy Path)
- **Given** an authenticated `ADMIN_GLOBAL` (or `ADMIN_UNIDAD` within scope) and a `PENDIENTE` alert with ID `100`
- **When** they send `PATCH /api/alertas-correccion/100/estado` with `{ "estado": "RESUELTA" }`
- **Then** the system returns `200 OK` with `estado = "RESUELTA"`, `resueltoPor` set to the authenticated admin, and `fechaResolucion` populated.

### Scenario 4: Unit Administrator attempts to resolve an alert outside their unit (Unhappy Path — Authorization)
- **Given** an authenticated `ADMIN_UNIDAD` belonging to `Unidad` `1`
- **And** alert ID `101` belongs to a teacher exclusively in `Unidad` `2`
- **When** they send `PATCH /api/alertas-correccion/101/estado` with `{ "estado": "RESUELTA" }`
- **Then** the system rejects the request with `403 Forbidden`.

### Scenario 5: Attempting to transition an already closed alert (Unhappy Path — State Conflict)
- **Given** alert ID `100` already has `estado = "RESUELTA"`
- **When** an administrator sends `PATCH /api/alertas-correccion/100/estado` with `{ "estado": "DESCARTADA" }`
- **Then** the system rejects the request with `409 Conflict`.

### Scenario 6: Teacher or Auditor attempts to access the admin inbox (Unhappy Path — RBAC)
- **Given** an authenticated `DOCENTE` or `AUDITOR`
- **When** they send `GET /api/alertas-correccion` or `PATCH /api/alertas-correccion/100/estado`
- **Then** the system rejects the request with `403 Forbidden`.

---

# Test Plan

#### Context
- Unit and MockMvc tests covering `AlertaCorreccionController`, `AlertaCorreccionService`, and `AlertaCorreccionSpecification`.

#### Scenarios

| # | Category | Scenario | Expected Result |
| - | -------- | -------- | --------------- |
| 1 | Success | `ADMIN_GLOBAL` queries `GET /api/alertas-correccion` with `estado=PENDIENTE` | `200 OK`, paginated results ordered `fechaCreacion DESC` |
| 2 | Success | `ADMIN_UNIDAD` queries `GET /api/alertas-correccion` | `200 OK`, restricted strictly to teachers in caller's unit |
| 3 | Success | `ADMIN_GLOBAL` / in-scope `ADMIN_UNIDAD` marks alert `RESUELTA` or `DESCARTADA` | `200 OK`, `resueltoPor` and `fechaResolucion` persisted |
| 4 | Alternative Success | Query with no matching alerts | `200 OK`, empty page (`content: []`, `totalElements: 0`) |
| 5 | Error | `ADMIN_UNIDAD` tries to update alert of a teacher outside their unit | `403 Forbidden` |
| 6 | Error | Updating an alert that is already `RESUELTA` or `DESCARTADA` | `409 Conflict` |
| 7 | Error | Updating a non-existent alert ID | `404 Not Found` |
| 8 | Error | `DOCENTE` or `AUDITOR` accesses `GET` or `PATCH` inbox endpoints | `403 Forbidden` |

---

# Post-implementation Validation

1. `.\mvnw.cmd test`
2. `.\mvnw.cmd clean package -DskipTests`
3. Manual verification of unit isolation with `ADMIN_UNIDAD` vs `ADMIN_GLOBAL` tokens.

---

# Non-functional notes

- **Performance:** Add database indexes on `(estado, fecha_creacion DESC)` and `(docente_id, campo, estado)` in `alertas_correccion` to keep inbox queries and duplicate checks fast.
- **Authorization:** Enforce unit isolation server-side on both `GET` and `PATCH`; never trust client-supplied `unidadId` for `ADMIN_UNIDAD`.

---

# Open questions

All open questions have been resolved in [open-questions.md](./open-questions.md) (**B1=A** confirms in-app persistence and admin inbox).
