# User Story Description

Create the `Tramite` domain model, database table `tramites`, enums (`TipoTramite`, `EstadoTramite`), `TramiteRepository`, and `TramiteService` so that every administrative procedure (*trámite*) performed for a `Docente` (designación, redesignación, licencia, subrogación, renuncia, modificación de datos, etc.) is recorded with exact timestamp (`LocalDateTime`), type, status, responsible `Usuario`, affected `Docente`, and `Unidad`. This enables chronological history querying and unit-scoped RBAC in `spec-02`.

---

# Story (INVEST)

**As** a System Auditor / Administrator  
**I want** every administrative procedure performed on a teacher to be persisted in a unified historical registry with type, date/time, status, and responsible user  
**So that** the faculty maintains a complete, traceable timeline of each teacher's procedures.

---

# Analysis

#### Approach
- **Vertical Slice 1 (Data & Recording):**
  1. Add `public.tramites` table to `init-atlas-db.sql` (and provide an idempotent `CREATE TABLE IF NOT EXISTS` migration script):
     - `tramite_id SERIAL PRIMARY KEY`
     - `tramite_tipo VARCHAR(40) NOT NULL`
     - `tramite_fecha_hora TIMESTAMP NOT NULL`
     - `tramite_estado VARCHAR(30) NOT NULL`
     - `docente_id INTEGER NOT NULL` (FK to `docentes`)
     - `unidad_id INTEGER NULL` (FK to `unidades`)
     - `usuario_responsable_id INTEGER NOT NULL` (FK to `usuarios`)
     - `entidad_referencia_id INTEGER NULL` (ID of the underlying `Designacion`, `Licencia`, `Subrogancia`, `Renuncia`, etc.)
     - `tramite_nro_resolucion VARCHAR(30) NULL`
     - `tramite_descripcion VARCHAR(255) NULL`
     - Indexes on `(docente_id, tramite_fecha_hora DESC)`, `(unidad_id, tramite_fecha_hora DESC)`, and `(tramite_tipo)`.
  2. Create `TipoTramite` enum (`DESIGNACION`, `REDESIGNACION`, `LICENCIA`, `SUBROGACION`, `RENUNCIA`, `MODIFICACION_DATOS`, `ALTA_DOCENTE`, `BAJA_DOCENTE`, `ASIGNACION_FUNCIONES` — per `open-questions.md` B2).
  3. Create `EstadoTramite` enum (`REGISTRADO`, `VIGENTE`, `FINALIZADO`, `ANULADO` — per `open-questions.md` B3).
  4. Create `Tramite.java` entity, `TramiteRepository.java`, and `TramiteService.java` with `registrarTramite(...)` and `actualizarEstado(...)`.
  5. Instrument business services to record a `Tramite` within the same transaction:
     - `DesignacionService` (`DESIGNACION`, `REDESIGNACION`)
     - `LicenciaService` (`LICENCIA`) & `LicenciaExpirationService` (transition to `FINALIZADO`)
     - `SubroganciaService` (`SUBROGACION`)
     - `RenunciaService` (`RENUNCIA`)
     - `DocenteService` (`MODIFICACION_DATOS`, `ALTA_DOCENTE`, `BAJA_DOCENTE`)
     - `FuncionService` (`ASIGNACION_FUNCIONES`)
- **Out of Scope:** Querying/filtering REST endpoints (covered in `spec-02-consulta-historial-tramites.md`).

---

# Starting Point

| | |
| -- | -- |
| **Project** | `atlas-backend` |
| **New Package** | `src/main/java/com/atlas/atlas_backend/tramite/` (`Tramite.java`, `TipoTramite.java`, `EstadoTramite.java`, `TramiteRepository.java`, `TramiteService.java`) |
| **Database** | `init-atlas-db.sql` |
| **Instrumented Services** | `DesignacionService.java`, `LicenciaService.java`, `LicenciaExpirationService.java`, `SubroganciaService.java`, `RenunciaService.java`, `DocenteService.java`, `FuncionService.java` |

---

# Context

- [raw-requirement.md](./raw-requirement.md)
- [open-questions.md](./open-questions.md) (B1, B2, B3)
- [spec-02-consulta-historial-tramites.md](./spec-02-consulta-historial-tramites.md)

---

# Acceptance Criteria

### Scenario 1: Record a Designación trámite (Happy Path)
- **Given** an authenticated `ADMIN_UNIDAD` creates a new `Designacion` for a `Docente` in `Unidad` 1 with resolution `"RES-123/26"`
- **When** the transaction completes
- **Then** a `Tramite` record is persisted with:
  - `tipoTramite` = `DESIGNACION`
  - `fechaHora` = current timestamp (`LocalDateTime`)
  - `estado` = `VIGENTE`
  - `docente` = target `Docente`
  - `unidad` = `Unidad` 1
  - `usuarioResponsable` = authenticated user
  - `entidadReferenciaId` = created `designacionId`
  - `nroResolucion` = `"RES-123/26"`

### Scenario 2: Record a Licencia, Subrogación, or Renuncia trámite
- **Given** an authenticated administrator registers a `Licencia`, `Subrogancia`, or `Renuncia` for a `Docente`
- **When** the operation succeeds
- **Then** a `Tramite` record is persisted with the corresponding `TipoTramite`, initial `EstadoTramite`, `docente`, `unidad`, `usuarioResponsable`, and `entidadReferenciaId`.

### Scenario 3: Record a Modificación de Datos trámite
- **Given** an authenticated administrator modifies profile data of a `Docente` via `DocenteService`
- **When** at least one field actually changes and the update succeeds
- **Then** a single `Tramite` record is persisted with `tipoTramite = MODIFICACION_DATOS`, `estado = REGISTRADO`, and a summary in `descripcion`.

### Scenario 4: Transaction rollback consistency (Unhappy Path)
- **Given** a trámite creation fails validation or throws an exception during persistence
- **When** the transaction rolls back
- **Then** no orphan `Tramite` record is persisted in the `tramites` table.
