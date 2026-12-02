# User Story Description

Extend the `Usuario` data model and database schema (`public.usuarios`) to persist each user's last system access timestamp (`usuario_ultimo_acceso`), and automatically update it on every successful authentication in `AuthService` so that the Faculty User History (RF-38) can display accurate last-access information.

---

# Story (INVEST)

**As** a Global Administrator or Unit Administrator  
**I want** the system to automatically record the date and time of each user's last successful login  
**So that** I can audit user activity and identify inactive accounts from the User History view.

---

# Analysis

#### Approach
- **Vertical Slice 1 (Schema & Login Tracking — Walking Skeleton):**
  1. Add nullable column `usuario_ultimo_acceso timestamp without time zone` to `public.usuarios` in `init-atlas-db.sql` and provide an idempotent migration script (`ALTER TABLE public.usuarios ADD COLUMN IF NOT EXISTS usuario_ultimo_acceso timestamp without time zone;`).
  2. Add `@Column(name = "usuario_ultimo_acceso") private LocalDateTime ultimoAcceso;` to `Usuario.java`.
  3. In `AuthService.authenticate(AuthRequest)`, after credentials and provisional password expiration checks pass, set `usuario.setUltimoAcceso(LocalDateTime.now())` and persist via `usuarioRepository.save(usuario)`.
  4. Leave `ultimoAcceso` as `null` for newly created users or existing users who have never logged in.
  5. Do **not** update `ultimoAcceso` on failed authentication attempts (wrong password, disabled account, expired provisional password).

- **In Scope:**
  - Schema update in `init-atlas-db.sql` and JPA mapping in `Usuario.java`.
  - Recording `ultimoAcceso` in `AuthService.authenticate(...)`.
  - Unit tests verifying `ultimoAcceso` is updated on successful login and untouched on failed login.
- **Out of Scope:**
  - Full login history table (unless Option C in `open-questions.md` B1 is chosen).
  - Querying/listing user history (covered in `spec-02-consulta-historial-usuarios.md`).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **Database** | `init-atlas-db.sql` (`public.usuarios`) |
| **Classes** | `src/main/java/com/atlas/atlas_backend/usuario/Usuario.java`, `src/main/java/com/atlas/atlas_backend/auth/AuthService.java` |
| **Method** | `AuthService.authenticate(AuthRequest)` |

---

# Context

- [raw-requirement.md](./raw-requirement.md)
- [open-questions.md](./open-questions.md) (B1)
- [spec-02-consulta-historial-usuarios.md](./spec-02-consulta-historial-usuarios.md)

---

# Acceptance Criteria

### Scenario 1: Successful login updates `ultimoAcceso` (Happy Path)
- **Given** an active user exists in `public.usuarios` with `ultimoAcceso = null` (or a previous timestamp)
- **When** the user successfully authenticates via `POST /api/auth/login`
- **Then** `usuario.ultimoAcceso` is updated to the current `LocalDateTime` and persisted in `public.usuarios`
- **And** the authentication response (`200 OK` with JWT) is returned normally.

### Scenario 2: Failed login does not modify `ultimoAcceso` (Unhappy Path)
- **Given** a user exists in `public.usuarios` with a known `ultimoAcceso` value (or `null`)
- **When** a login attempt fails due to invalid credentials, an inactive account (`activo = false`), or an expired provisional password
- **Then** the authentication request is rejected with the existing error response
- **And** `usuario.ultimoAcceso` remains unchanged in the database.

### Scenario 3: Newly created user has `ultimoAcceso = null`
- **Given** a new user is registered (Admin Global, Admin Unidad, Auditor, or Docente)
- **When** the user record is saved to `public.usuarios`
- **Then** `fechaCreacion` is populated automatically via `@PrePersist`
- **And** `ultimoAcceso` is `null` until their first successful login.

---

# Test Plan

#### Context
- Unit tests with JUnit 5 + Mockito on `AuthService`, plus repository/JPA mapping test verifying `usuario_ultimo_acceso` persistence.

#### Scenarios

| # | Type | Scenario | Expected Result |
| - | ---- | -------- | --------------- |
| 1 | Success | Active user logs in with valid credentials | `usuario.ultimoAcceso` is set to non-null `LocalDateTime` and saved via `usuarioRepository.save()` |
| 2 | Error | User attempts login with wrong password | Exception thrown; `usuarioRepository.save()` is NOT called; `ultimoAcceso` unchanged |
| 3 | Error | Inactive user (`activo = false`) attempts login | `DisabledException` handled; `ultimoAcceso` unchanged |
| 4 | Error | User with expired provisional password attempts login | Expiration exception thrown; `ultimoAcceso` unchanged |
| 5 | Regression | Existing login response payload and JWT claims | Unchanged (`token`, `username`, `rol`, `unidadId`, etc.) |

---

# Post-implementation Validation

1. `./mvnw test` passes all `AuthService` and `Usuario` tests.
2. Verify `init-atlas-db.sql` initializes cleanly on PostgreSQL and `usuario_ultimo_acceso` column exists.
3. Manual smoke test: call `POST /api/auth/login` and verify `usuario_ultimo_acceso` is populated in `public.usuarios`.

---

# Non-functional notes

- **Performance:** Updating a single nullable timestamp column on login adds negligible overhead (one primary-key `UPDATE` per login).
- **Backward Compatibility:** Column `usuario_ultimo_acceso` MUST be nullable (`NULL` default) so existing rows in production databases migrate cleanly without breaking existing queries.
