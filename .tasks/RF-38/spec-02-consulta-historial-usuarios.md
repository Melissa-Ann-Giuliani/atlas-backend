# User Story Description

Expose dedicated REST API endpoints (`GET /api/usuarios/historial` and `GET /api/usuarios/historial/exportar`) enabling `Administrador Global`, `Auditor`, and `Administrador de Unidad` users to consult and export a chronological history (most recent first) of all faculty users — including active, on-leave (teachers only), and decommissioned users — displaying full name, derived status, creation date, role, position/cargo name, and last system access, while enforcing strict academic unit isolation for Unit Administrators.

---

# Story (INVEST)

**As** a Global Administrator, Auditor, or Unit Administrator  
**I want** to view, filter, and export a chronological list of all faculty users (active, on leave, and decommissioned) within my authorized scope  
**So that** I can track user registrations, current status, assigned roles/positions, and system access history.

---

# Analysis

#### Approach
- **Vertical Slice 2 (User History Query, Status/Cargo Resolution, RBAC & Export):**
  1. Create `UsuarioHistorialDTO` containing:
     - `id` (`Integer`)
     - `apellido` (`String`), `nombre` (`String`), `apellidoYNombre` (`String`, formatted `"Apellido, Nombre"`)
     - `estado` (`String`: `"Activo"`, `"De licencia"`, `"Dado de baja"` — per `open-questions.md` R1 Option A)
     - `fechaCreacion` (`LocalDate` — per `open-questions.md` M1 Option B)
     - `rol` (`String`)
     - `cargo` (`String` — per `open-questions.md` B2 Option A)
     - `ultimoAcceso` (`LocalDateTime`, nullable)
     - `unidad` (`String`, nullable — informational)
  2. Implement `UsuarioService.consultarHistorialUsuarios(...)`:
     - Resolve authenticated user from `SecurityContextHolder`.
     - **RBAC unit scoping (per `open-questions.md` M1 Option B & B3 Option A):**
       - If `ADMIN_GLOBAL` or `AUDITOR`: query all users across the faculty (with optional `unidadId` filter).
       - If `ADMIN_UNIDAD`: resolve `suUnidadId` server-side from `AdminUnidadRepository` (never trusting client-supplied `unidadId`) and restrict results strictly to:
         1. `AdminUnidad` users where `unidad_id = suUnidadId`, AND
         2. `Docente` users with at least one `Designacion` linked to a `Cargo` where `cargo.unidad_id = suUnidadId` (including historical/inactive cargos so decommissioned teachers remain visible).
         Excludes `AdminGlobal`, `Auditor`, and teachers without any cargo in `suUnidadId`.
     - **Default chronological ordering:** `fechaCreacion DESC, id DESC` (most recent first; tie-broken by `id DESC`, per M1 Option B).
     - **Status derivation (per `open-questions.md` R1 Option A):**
       1. `usuario.activo == false` → `"Dado de baja"`
       2. Else if user is `Docente` with an active `Licencia` today (or `docente.estado` is `"Licencia"`) → `"De licencia"`
       3. Else → `"Activo"`
     - **Cargo resolution (per `open-questions.md` B2 Option A):**
       - `AdminGlobal` → `cargoNombre.getLabel()` (e.g. `"Dirección de Personal"`)
       - `AdminUnidad` → `cargoNombre.getLabel()` (e.g. `"Director"`)
       - `Auditor` → `cargoNombre.getLabel()` (e.g. `"Decano"`)
       - Dual-role users (an `AdminGlobal`/`AdminUnidad`/`Auditor` who also has a `Docente` record) → `"<CargoAdmin>, Docente"` (e.g. `"Director, Docente"`), and they are also matched when filtering by `rol=DOCENTE`.
       - `Docente` → concatenate distinct `categoria.categoriaNombre` values of active cargos (e.g. `"Titular, Adjunto"`), falling back to the most recent historical cargo if decommissioned, or `null` if the teacher has no cargos.
  3. Expose dedicated endpoints in `UsuarioController` (per R2 Option A & M2 Option A, keeping `GET /api/usuarios` intact):
     - `GET /api/usuarios/historial` — returns `Page<UsuarioHistorialDTO>` (`@PageableDefault(size = 20)`) with optional filters `search`, `rol`, `estado`, `unidadId`.
     - `GET /api/usuarios/historial/exportar` — exports filtered chronological list (`xlsx`/`pdf`) via `ExportService.buildExportResponse(...)`.
     - Secured with `@PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD', 'AUDITOR')")` (per M1 Option B).

- **In Scope:**
  - `UsuarioHistorialDTO`, repository query/specification, `UsuarioService` method, `UsuarioController` endpoint, RBAC enforcement, and unit/integration tests.
- **Out of Scope:**
  - Modifying user records or audit log of field-level changes (already covered by RF-39 `GET /api/cambios`).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Classes** | `src/main/java/com/atlas/atlas_backend/usuario/UsuarioController.java`, `src/main/java/com/atlas/atlas_backend/usuario/UsuarioService.java`, `src/main/java/com/atlas/atlas_backend/usuario/UsuarioRepository.java`, `src/main/java/com/atlas/atlas_backend/usuario/UsuarioHistorialDTO.java` (new) |
| **Supporting Repositories** | `AdminGlobalRepository`, `AdminUnidadRepository`, `AuditorRepository`, `DocenteRepository`, `DesignacionRepository`, `CargoRepository`, `LicenciaRepository` |

---

# Context

- [raw-requirement.md](./raw-requirement.md)
- [open-questions.md](./open-questions.md) (B2, B3, R1, R2, M1, M2)
- [spec-01-modelo-ultimo-acceso.md](./spec-01-modelo-ultimo-acceso.md)

---

# Acceptance Criteria

### Scenario 1: Global Administrator or Auditor lists all faculty users chronologically (Happy Path)
- **Given** an authenticated `ADMIN_GLOBAL` or `AUDITOR` user
- **And** users exist across multiple units and roles in states `"Activo"`, `"De licencia"` (docente), and `"Dado de baja"`
- **When** the user sends `GET /api/usuarios/historial`
- **Then** the response status is `200 OK`
- **And** all matching users (active, on leave, and decommissioned) are returned ordered from most recent to oldest (`fechaCreacion DESC, id DESC`)
- **And** each record contains `apellidoYNombre`, `estado`, `fechaCreacion`, `rol`, `cargo`, and `ultimoAcceso`.

### Scenario 2: Unit Administrator only sees users from their own academic unit
- **Given** an authenticated `ADMIN_UNIDAD` assigned to `Unidad` 1
- **And** users exist in `Unidad` 1, `Unidad` 2, and global roles (`ADMIN_GLOBAL`, `AUDITOR`)
- **When** the user sends `GET /api/usuarios/historial` (even if passing `?unidadId=2`)
- **Then** the response status is `200 OK`
- **And** the client-supplied `unidadId` is ignored in favor of `Unidad` 1
- **And** only users belonging to `Unidad` 1 are returned.

### Scenario 3: Status derivation includes Active, On Leave (Docente only), and Decommissioned
- **Given** an authenticated `ADMIN_GLOBAL` user
- **And** the system contains:
  - User A (`activo = true`, `AdminGlobal`)
  - User B (`activo = true`, `Docente` with an active `Licencia` today)
  - User C (`activo = false`, previously `Docente` or `AdminUnidad`)
- **When** the user sends `GET /api/usuarios/historial`
- **Then** User A has `estado = "Activo"`, User B has `estado = "De licencia"`, and User C has `estado = "Dado de baja"`.

### Scenario 4: Unauthorized role or unauthenticated user is rejected (Unhappy Path)
- **Given** an authenticated user with role `DOCENTE` (or an unauthenticated request)
- **When** the user sends `GET /api/usuarios/historial`
- **Then** the system rejects the request with `403 Forbidden` (or `401 Unauthorized` if unauthenticated).

### Scenario 5: Unit Administrator without an assigned unit receives empty result or forbidden (Unhappy Path)
- **Given** an authenticated `ADMIN_UNIDAD` whose profile has no linked `Unidad`
- **When** the user sends `GET /api/usuarios/historial`
- **Then** no users from other units are exposed (returns `200 OK` with empty page).

### Scenario 6: Filtering by status, role, or search term and exporting (Alternative Path)
- **Given** an authenticated `ADMIN_GLOBAL` or `AUDITOR` user
- **When** the user sends `GET /api/usuarios/historial?estado=Dado%20de%20baja&rol=DOCENTE` (or `GET /api/usuarios/historial/exportar?formato=xlsx&estado=Dado%20de%20baja`)
- **Then** the response status is `200 OK`
- **And** only decommissioned `Docente` users are returned/exported, ordered chronologically descending.

---

# Test Plan

#### Context
- MockMvc / `@SpringBootTest` or unit tests with `@WithMockUser` covering `ADMIN_GLOBAL`, `ADMIN_UNIDAD`, `AUDITOR`, and `DOCENTE`.

#### Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | `ADMIN_GLOBAL` calls `GET /api/usuarios/historial` | `200 OK`, all faculty users (active, on leave, decommissioned), sorted `fechaCreacion DESC, id DESC` |
| 2 | Success | `ADMIN_UNIDAD` (Unit 1) calls `GET /api/usuarios/historial` | `200 OK`, only users of Unit 1 returned |
| 3 | Security | `ADMIN_UNIDAD` (Unit 1) calls `GET /api/usuarios/historial?unidadId=2` | `200 OK`, `unidadId=2` ignored; only Unit 1 users returned |
| 4 | Success | Verify `estado` for active admin, licensed teacher, and deactivated user | `"Activo"`, `"De licencia"`, `"Dado de baja"` respectively |
| 5 | Success | User who never logged in | `ultimoAcceso` is `null` without error |
| 6 | Error | `DOCENTE` calls `GET /api/usuarios/historial` | `403 Forbidden` |
| 7 | Error | Unauthenticated request to `GET /api/usuarios/historial` | `401 Unauthorized` |
| 8 | Regression | Dual-role user present in both `admin_de_unidad` and `docentes` (e.g. `mgomez`), queried with all filters `null`, `size=1000`, authenticated as that `ADMIN_UNIDAD`, and exported via `/exportar` (unpaged) | `200 OK` with no `WrongClassException` or PostgreSQL untyped-null parameter error |

---

# Post-implementation Validation

1. `./mvnw test` passes all controller, service, and repository tests.
2. Manual smoke test with JWT tokens for `ADMIN_GLOBAL` and `ADMIN_UNIDAD` confirming chronological order, status values, cargo resolution, `ultimoAcceso`, and unit isolation.

---

# Non-functional notes

- **Security:** Unit scoping for `ADMIN_UNIDAD` MUST be enforced server-side from the authenticated user's record in `AdminUnidadRepository`, never trusting a client-supplied `unidadId` parameter.
- **Performance & JOINED Inheritance Safety:** Avoid N+1 queries and Hibernate `WrongClassException` (for dual-role users present in more than one `JOINED` subtype table, such as `admin_de_unidad` + `docentes`) by resolving subtype details (`AdminGlobal`, `AdminUnidad`, `Auditor`, `Docente`) and `ADMIN_UNIDAD` unit IDs via lightweight scalar JPQL projections (`IN (:ids)` / `findUnidadIdByUsuarioId`) instead of entity-hydrating `findAllById`/`findById` calls in the same persistence context. Use `@EntityGraph(attributePaths = {"designacion", "categoria", "unidad"})` on `CargoRepository.findByDesignacionDesignacionIdIn` so large page sizes (`size=1000` for client-side column sorting) and unpaged `/exportar` requests run without N+1 lazy loads.
- **PostgreSQL Compatibility:** Optional nullable filter parameters in `UsuarioRepository.findHistorialUsuarios` (`:rol`, `:search`, `:unidadId`, `:estado`) MUST use explicit JPQL `CAST(:param AS ...)` expressions in both `value` and `countQuery` so Hibernate 6 + PostgreSQL never fails with untyped-null parameter errors.
