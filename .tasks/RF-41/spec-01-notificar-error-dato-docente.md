# User Story Description

Enable an authenticated and active `DOCENTE` (from their own profile) or `AUDITOR` (from the teacher list/detail view) to report that a specific field belonging to a teacher contains an error and needs correction. The backend validates role-based authorization, ensures the selected field belongs to the valid catalog (`CampoDocente`), resolves all corresponding unit administrators (`AdminUnidad`) and global administrators (`AdminGlobal`), persists the correction alert in `alertas_correccion`, and dispatches an asynchronous email alert via `EmailService`.

---

# Story (INVEST)

**As** an active Teacher (*Docente*) reviewing my own profile or a System Auditor (*Auditor*) inspecting teacher records  
**I want** to report a specific erroneous data field for a teacher  
**So that** the corresponding Unit Administrators and Global Administrators are immediately alerted to review and correct the information.

---

# Analysis

#### Approach
- **Vertical Slice 1 (Notification & Dispatch — MVP):**
  1. **Field Catalog (`CampoDocente` enum — B2 = A):** Define a closed enum of valid reportable teacher fields with human-readable Spanish labels (`etiqueta`), covering all `PersonalData` fields (`NOMBRE`, `APELLIDO`, `TIPO_DNI`, `DNI`, `CUIL`, `LEGAJO`, `EMAIL_INSTITUCIONAL`, `CORREO`, `FECHA_INGRESO`, `DOMICILIO`, `ANTIG_PREVIA`, `TELEFONOS`, `ESTADO`) plus related academic sections (`DESIGNACION`, `CARGO`, `FUNCION`, `LICENCIA`, `DOCUMENTACION`) with an optional `referenciaId`.
  2. **Persistence (`AlertaCorreccion` — B1 = A, R3 = A):**
     - Add table `public.alertas_correccion` to `init-atlas-db.sql`:
       - `alerta_id SERIAL PRIMARY KEY`
       - `docente_id INTEGER NOT NULL` (FK -> `docentes`)
       - `reportado_por_id INTEGER NOT NULL` (FK -> `usuarios`)
       - `campo VARCHAR(40) NOT NULL`
       - `referencia_id INTEGER NULL`
       - `valor_actual VARCHAR(255) NULL`
       - `descripcion VARCHAR(500) NULL`
       - `estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'` (`PENDIENTE`, `RESUELTA`, `DESCARTADA`)
       - `fecha_creacion TIMESTAMP NOT NULL`
       - `resuelto_por_id INTEGER NULL` (FK -> `usuarios`)
       - `fecha_resolucion TIMESTAMP NULL`
     - Create `AlertaCorreccion.java`, `EstadoAlertaCorreccion.java`, and `AlertaCorreccionRepository.java`.
     - Check `existsByDocenteIdAndCampoAndEstado(docenteId, campo, EstadoAlertaCorreccion.PENDIENTE)` and return `409 Conflict` if a duplicate pending alert already exists.
  3. **Endpoint & RBAC (`DocenteController` / `AlertaCorreccionController`):**
     - Expose `POST /api/docentes/{docenteId}/notificar-error` secured with `@PreAuthorize("hasRole('DOCENTE') or hasRole('AUDITOR')")`.
     - Verify caller is authenticated and `Boolean.TRUE.equals(caller.getActivo())` (per M1); otherwise throw `AccessDeniedException` (`403 Forbidden`).
     - If caller is `DOCENTE`: verify `caller.getId().equals(docenteId)`; otherwise throw `AccessDeniedException` (`403 Forbidden`).
     - If caller is `AUDITOR`: allow reporting for any existing `Docente` (global scope, per R1).
     - Verify target `Docente` exists (`404 Not Found` if not found).
  4. **Recipient Resolution (`AlertaCorreccionService`, per B3):**
     - Resolve the target teacher's `Unidad` set from `designacionRepository.findByUsuarioId(docenteId)` -> `cargoRepository.findByDesignacionDesignacionIdIn(designacionIds)` -> distinct non-null `cargo.getUnidad()`.
     - Collect active `AdminUnidad` emails for every resolved `unidadId` via `adminUnidadRepository.findByUnidadUnidadIdAndActivoTrue(unidadId)`.
     - Collect all active `AdminGlobal` emails via `adminGlobalRepository.findByActivoTrue()`.
     - Merge into a deduplicated `Set<String>` (case-insensitive / trimmed, skipping blank emails).
  5. **Asynchronous Email Alert (`EmailService`):**
     - Add `sendErrorDatoDocenteNotification(String to, String docenteNombreCompleto, Integer legajo, String campoEtiqueta, String valorActual, String descripcion, String reportadoPorNombre, String reportadoPorRol, List<String> unidadesNombres)` using the existing `self.sendPlainEmailAsync(...)` pattern so email failures never roll back the transaction or break the HTTP response.
- **In Scope:** Request validation, RBAC enforcement, duplicate check, automatic current-value capture, recipient resolution, alert persistence in `alertas_correccion`, and asynchronous email dispatch.
- **Out of Scope:** In-app alert inbox and resolution workflow for administrators (covered in `spec-02-consulta-gestion-alertas-correccion.md`), automatic modification of teacher data (handled manually by admins under RF-31).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **New Package / Classes** | `src/main/java/com/atlas/atlas_backend/notification/` (`CampoDocente.java`, `EstadoAlertaCorreccion.java`, `AlertaCorreccion.java`, `AlertaCorreccionRepository.java`, `AlertaCorreccionService.java`, `NotificarErrorDocenteRequest.java`, `AlertaCorreccionResponseDTO.java`) |
| **Modified Classes** | `src/main/java/com/atlas/atlas_backend/usuario/DocenteController.java`, `src/main/java/com/atlas/atlas_backend/notification/EmailService.java` |
| **Reused Repositories** | `DocenteRepository`, `UsuarioRepository`, `DesignacionRepository`, `CargoRepository`, `AdminUnidadRepository`, `AdminGlobalRepository` |
| **Database** | `init-atlas-db.sql` (table `alertas_correccion`) |

---

# Context

- [raw-requirement.md](./raw-requirement.md)
- [open-questions.md](./open-questions.md) (B1, B2, B3, R1, R2, R3, M1)
- [spec-02-consulta-gestion-alertas-correccion.md](./spec-02-consulta-gestion-alertas-correccion.md)
- [solution-diagrams.md](./solution-diagrams.md)

---

# Acceptance Criteria

### Scenario 1: Active Teacher reports an error on their own profile (Happy Path)
- **Given** an authenticated and active `DOCENTE` (user ID `10`) who holds a `Cargo` in `Unidad` `1`
- **And** `Unidad` `1` has an active `ADMIN_UNIDAD` (`admin.u1@uni.edu`) and the system has an active `ADMIN_GLOBAL` (`admin.global@uni.edu`)
- **When** the teacher sends `POST /api/docentes/10/notificar-error` with `{ "campo": "DOMICILIO", "descripcion": "La dirección actual está desactualizada" }`
- **Then** the system responds with `201 Created` and an `AlertaCorreccionResponseDTO` containing `docenteId = 10`, `campo = "DOMICILIO"`, `estado = "PENDIENTE"`, and `destinatariosNotificados = 2`
- **And** the alert is persisted in `alertas_correccion`
- **And** an email alert is asynchronously dispatched to both `admin.u1@uni.edu` and `admin.global@uni.edu`.

### Scenario 2: Active Auditor reports an error on any existing Teacher (Happy Path)
- **Given** an authenticated and active `AUDITOR` (user ID `5`)
- **And** a `DOCENTE` (user ID `10`) with cargos in `Unidad` `1` and `Unidad` `2`
- **When** the auditor sends `POST /api/docentes/10/notificar-error` with `{ "campo": "CUIL" }`
- **Then** the system responds with `201 Created`
- **And** alerts are dispatched to all active `ADMIN_UNIDAD` of `Unidad` `1` and `Unidad` `2`, plus all active `ADMIN_GLOBAL`, with no duplicate emails.

### Scenario 3: Teacher has no assigned cargos/units yet (Alternative Happy Path)
- **Given** an authenticated and active `DOCENTE` (user ID `12`) who has no `Designacion` or `Cargo` records yet
- **And** the system has at least one active `ADMIN_GLOBAL`
- **When** the teacher sends `POST /api/docentes/12/notificar-error` with `{ "campo": "EMAIL_INSTITUCIONAL" }`
- **Then** the system responds with `201 Created`
- **And** the alert is dispatched to all active `ADMIN_GLOBAL` users without failing due to missing unit assignments.

### Scenario 4: Teacher attempts to report an error on another Teacher's profile (Unhappy Path — Authorization)
- **Given** an authenticated and active `DOCENTE` (user ID `10`)
- **When** the teacher sends `POST /api/docentes/11/notificar-error` with `{ "campo": "DNI" }`
- **Then** the system rejects the request with `403 Forbidden`
- **And** no alert is persisted and no email is sent.

### Scenario 5: Unauthorized role attempts to report an error (Unhappy Path — RBAC)
- **Given** an authenticated `ADMIN_UNIDAD` or `ADMIN_GLOBAL`
- **When** they send `POST /api/docentes/10/notificar-error`
- **Then** the system rejects the request with `403 Forbidden`.

### Scenario 6: Unauthenticated or inactive user attempts to report an error (Unhappy Path — Auth/Status)
- **Given** an unauthenticated request OR an authenticated `DOCENTE`/`AUDITOR` whose `usuario_activo` is `false`
- **When** they send `POST /api/docentes/10/notificar-error`
- **Then** the system rejects the request with `401 Unauthorized` (unauthenticated) or `403 Forbidden` (inactive).

### Scenario 7: Invalid or missing field name (Unhappy Path — Validation)
- **Given** an authenticated and active `DOCENTE` (user ID `10`)
- **When** they send `POST /api/docentes/10/notificar-error` with `{ "campo": "CAMPO_INEXISTENTE" }` or `{ "campo": null }`
- **Then** the system rejects the request with `400 Bad Request` and a descriptive error message indicating a valid field must be selected.

### Scenario 8: Target Teacher does not exist (Unhappy Path — Not Found)
- **Given** an authenticated and active `AUDITOR`
- **When** they send `POST /api/docentes/99999/notificar-error` with `{ "campo": "LEGAJO" }`
- **Then** the system rejects the request with `404 Not Found`.

### Scenario 9: Duplicate pending alert for the same teacher and field (Unhappy Path — Conflict)
- **Given** a `PENDIENTE` correction alert already exists for `docenteId = 10` and `campo = "CUIL"`
- **When** an active `DOCENTE` (ID `10`) or `AUDITOR` sends `POST /api/docentes/10/notificar-error` with `{ "campo": "CUIL" }`
- **Then** the system responds with `409 Conflict` indicating that a pending correction alert already exists for that field.

---

# Test Plan

#### Context
- Unit and MockMvc tests using JUnit 5, Mockito, and Spring Security Test (`@WithMockUser` / `Authentication` mocks).
- Mocked `EmailService` to verify exact recipient sets and payload contents without connecting to an SMTP server.

#### Scenarios

| # | Category | Scenario | Expected Result |
| - | -------- | -------- | --------------- |
| 1 | Success | `DOCENTE` reports valid `campo` on own profile (`id == caller.id`) | `201 Created`, alert persisted, emails sent to unit admins + global admins |
| 2 | Success | `AUDITOR` reports valid `campo` on a teacher with cargos in 2 units | `201 Created`, deduplicated emails sent to active admins of both units + global admins |
| 3 | Alternative Success | Teacher with 0 cargos reports an error | `201 Created`, emails sent to active `ADMIN_GLOBAL` users |
| 4 | Alternative Success | `EmailService` throws runtime exception during async dispatch | `201 Created` still returned; error logged without rolling back persisted alert |
| 5 | Error | `DOCENTE` attempts to report error for another `docenteId` | `403 Forbidden`, no persistence, no emails |
| 6 | Error | Inactive `DOCENTE` or `AUDITOR` (`activo = false`) attempts to report | `403 Forbidden` |
| 7 | Error | `ADMIN_UNIDAD` / `ADMIN_GLOBAL` calls endpoint | `403 Forbidden` |
| 8 | Error | Missing or invalid `campo` enum value | `400 Bad Request` |
| 9 | Error | Non-existent `docenteId` | `404 Not Found` |
| 10 | Error | Duplicate `PENDIENTE` alert for same `(docenteId, campo)` | `409 Conflict` |
| 11 | Regression | Existing `GET /api/docentes/{id}` and `PUT /api/docentes/{id}` flows | Existing tests continue passing unchanged |

---

# Post-implementation Validation

1. `.\mvnw.cmd test` (all unit and controller tests green).
2. `.\mvnw.cmd clean package -DskipTests` (verify clean build).
3. Manual API verification with JWT tokens for `DOCENTE` (own ID and foreign ID) and `AUDITOR`, inspecting response payload, DB record in `alertas_correccion`, and SMTP/mail logs.

---

# Non-functional notes

- **Non-blocking delivery:** Email sending must execute asynchronously (`@Async` via `EmailService.sendPlainEmailAsync`) so SMTP latency or transient mail server errors do not degrade endpoint latency or fail the user request.
- **Security & Privacy:** Never expose admin email addresses in the HTTP response (`AlertaCorreccionResponseDTO` only returns `destinatariosNotificados` count). Validate `descripcion` length (`<= 500` chars) to prevent abuse.
- **Idempotency / Anti-spam:** Prevent duplicate `PENDIENTE` alerts for the same `(docenteId, campo)` returning `409 Conflict`.

---

# Open questions

All open questions have been resolved in [open-questions.md](./open-questions.md) (**B1=A, B2=A, B3=A, R1=A, R2=A, R3=A, M1=A**).
