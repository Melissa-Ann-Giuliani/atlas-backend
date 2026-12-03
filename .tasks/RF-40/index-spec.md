# RF-40 — specification index: Mantener un registro histórico de los distintos tipos de trámites

## Source artifacts

| File | Purpose |
| ---- | ------- |
| `raw-requirement.md` | Requerimiento original de historial de trámites de docentes (RF-40) |
| `open-questions.md` | Registro de decisiones acordadas (B1: A/Tabla `tramites`, B2: A/Catálogo completo `TipoTramite`, B3: A/Enum `EstadoTramite`, R1: A/`AUDITOR` global, R2: A/`200 OK` vacío, M1: A/`ADMIN_UNIDAD` y `Unidad`, M2: A/Paginado descendente) |
| `spec-01-modelo-registro-tramites.md` | Creación del modelo `Tramite`, enums `TipoTramite` y `EstadoTramite`, tabla `tramites`, `TramiteService` e instrumentación en servicios de trámites |
| `spec-02-consulta-historial-tramites.md` | Endpoint `GET /api/tramites` con filtrado dinámico, ordenamiento cronológico descendente, paginación y control de acceso por rol/unidad |
| `solution-diagrams.md` | Diagramas de secuencia, clases y arquitectura/flujo de datos para la solución |

---

## Field mapping (contract ↔ Core)

### Query Parameters: `GET /api/tramites` (`spec-02`)

| Contract Parameter | Java Type | Default | Descripción |
| ------------------ | --------- | ------- | ----------- |
| `docenteId` | `Integer` | `null` | ID exacto del docente consultado. |
| `docente` | `String` | `null` | Búsqueda parcial (case-insensitive) por apellido o nombre del docente. |
| `tipoTramite` | `TipoTramite` | `null` | Filtro por tipo de trámite (`DESIGNACION`, `REDESIGNACION`, `LICENCIA`, `SUBROGACION`, `RENUNCIA`, `MODIFICACION_DATOS`, etc. — según B2). |
| `estado` | `EstadoTramite` | `null` | Filtro opcional por estado del trámite (`REGISTRADO`, `VIGENTE`, `FINALIZADO`, `ANULADO` — según B3). |
| `fechaDesde` | `LocalDate` | `null` | Inicio del rango de fechas (inclusive, desde `00:00:00`). |
| `fechaHasta` | `LocalDate` | `null` | Fin del rango de fechas (inclusive, hasta `23:59:59`). |
| `usuarioResponsableId` | `Integer` | `null` | ID del usuario administrador responsable del trámite. |
| `unidadId` | `Integer` | `null` | Filtro opcional por unidad académica (solo efectivo para `ADMIN_GLOBAL` y `AUDITOR`; forzado para `ADMIN_UNIDAD`). |
| `page` / `size` | `Integer` | `0` / `20` | Parámetros de paginación estándar de Spring Data (`Pageable`). |

### Response: `200 OK` (`Page<TramiteResponseDTO>` en `spec-02`)

| Contract Field | Java Type | Domain Field | Descripción |
| -------------- | --------- | ------------ | ----------- |
| `id` | `Integer` | `Tramite.id` | Identificador único del registro de trámite. |
| `tipoTramite` | `String` | `Tramite.tipoTramite` | Tipo de trámite realizado. |
| `fechaHora` | `LocalDateTime` | `Tramite.fechaHora` | Fecha y hora exacta del trámite (ISO-8601). |
| `estado` | `String` | `Tramite.estado` | Estado del trámite. |
| `usuarioResponsable` | `UsuarioResumenDTO` | `Tramite.usuarioResponsable` | ID, username, nombre y apellido del usuario que registró el trámite. |
| `docenteId` | `Integer` | `Tramite.docente.id` | ID del docente asociado al trámite. |
| `docenteNombreCompleto` | `String` | `Tramite.docente` | Apellido y nombre del docente. |
| `unidadId` | `Integer` | `Tramite.unidad.id` | ID de la unidad académica del docente/trámite. |
| `nroResolucion` | `String` | `Tramite.nroResolucion` | Número de resolución asociado (nullable, ej. en modificación de datos). |
| `descripcion` | `String` | `Tramite.descripcion` | Resumen legible del trámite (nullable). |

---

## Execution Order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-modelo-registro-tramites.md` | Crear tabla `tramites`, entidad `Tramite`, enums `TipoTramite`/`EstadoTramite`, `TramiteRepository`, `TramiteService` e instrumentar servicios de negocio | `open-questions.md` (B1, B2, B3) |
| 2 | `spec-02-consulta-historial-tramites.md` | Implementar `TramiteController`, `TramiteResponseDTO`, `TramiteSpecification` y reglas RBAC por rol/unidad | `spec-01-modelo-registro-tramites.md`, `open-questions.md` (R1, R2, M1, M2) |

---

## Suggested Increments / Backbone

1. **Slice 1 (Modelo y Registro — `spec-01`):** Crear la tabla `tramites`, la entidad `Tramite` y `TramiteService.registrarTramite(...)`, e instrumentar los trámites principales (`DesignacionService`, `LicenciaService`, `SubroganciaService`, `RenunciaService`, `DocenteService`).
2. **Slice 2 (Consulta y RBAC — `spec-02`):** Exponer `GET /api/tramites` con ordenamiento cronológico descendente, filtros combinados y aislamiento estricto por unidad para `ADMIN_UNIDAD`.
3. **Slice 3 (Cobertura Extendida — `spec-01` extensión):** Completar instrumentación en flujos adicionales definidos en `open-questions.md` (B2) y sincronización de estados en vencimientos/bajas.
