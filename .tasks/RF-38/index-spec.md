# RF-38 — specification index: Mantener un historial de los usuarios de la facultad

## Source artifacts

| File | Purpose |
| ---- | ------- |
| `raw-requirement.md` | Requerimiento original de historial de usuarios de la facultad (RF-38) |
| `open-questions.md` | Registro de decisiones acordadas (B1: A/Columna `usuario_ultimo_acceso` en login, B2: A/Labels + categorías de cargos para docentes, B3: A/`AdminUnidad` de la unidad + `Docente` con cargo vigente o histórico en la unidad, R1: A/`Dado de baja`/`De licencia`/`Activo`, R2: A/`GET /api/usuarios/historial`, M1: B/`AUDITOR` global + `DATE` con desempate `id DESC`, M2: A/Paginado + filtros + `/exportar`) |
| `spec-01-modelo-ultimo-acceso.md` | Evolución del modelo `Usuario` y tabla `usuarios` para persistir `usuario_ultimo_acceso`, y registro automático en `AuthService.authenticate(...)` |
| `spec-02-consulta-historial-usuarios.md` | Endpoints `GET /api/usuarios/historial` y `GET /api/usuarios/historial/exportar` con listado cronológico descendente, resolución de estado/cargo por subtipo de usuario, acceso global para `ADMIN_GLOBAL`/`AUDITOR` y aislamiento por unidad para `ADMIN_UNIDAD` |
| `solution-diagrams.md` | Diagramas de secuencia, clases y flujo de resolución de estado/cargo para la solución |

---

## Field mapping (contract ↔ Core)

### Query Parameters: `GET /api/usuarios/historial` (`spec-02`)

| Contract Parameter | Java Type | Default | Descripción |
| ------------------ | --------- | ------- | ----------- |
| `search` | `String` | `null` | Búsqueda parcial (case-insensitive) por apellido, nombre, username o correo. |
| `rol` | `String` | `null` | Filtro opcional por rol (`ADMIN_GLOBAL`, `ADMIN_UNIDAD`, `AUDITOR`, `DOCENTE`). |
| `estado` | `String` | `null` | Filtro opcional por estado derivado (`Activo`, `De licencia`, `Dado de baja`). |
| `unidadId` | `Integer` | `null` | Filtro opcional por unidad académica (solo aplicable a `ADMIN_GLOBAL` y `AUDITOR`; ignorado y forzado desde el perfil para `ADMIN_UNIDAD`). |
| `page` / `size` | `Integer` | `0` / `20` | Parámetros de paginación estándar de Spring Data (`Pageable`). |

### Export Endpoint: `GET /api/usuarios/historial/exportar` (`spec-02`)

Acepta los mismos filtros (`search`, `rol`, `estado`, `unidadId`) más `formato` (`xlsx` por defecto, o `pdf`) y `filtros` (`List<String>` opcional para cabecera del archivo), delegando en `ExportService.buildExportResponse(...)`.

### Response: `200 OK` (`Page<UsuarioHistorialDTO>` en `spec-02`)

| Contract Field | Java Type | Domain Source | Descripción |
| -------------- | --------- | ------------- | ----------- |
| `id` | `Integer` | `Usuario.id` | Identificador único del usuario. |
| `apellido` | `String` | `Usuario.apellido` | Apellido del usuario. |
| `nombre` | `String` | `Usuario.nombre` | Nombre del usuario. |
| `apellidoYNombre` | `String` | `Usuario.apellido + ", " + Usuario.nombre` | Formato compuesto para visualización directa en tabla. |
| `estado` | `String` | Derivado (`Usuario.activo`, `Docente.estado`, `Licencia`) | `"Dado de baja"` (`activo == false`), `"De licencia"` (solo docentes con licencia vigente o `docente.estado == 'Licencia'`), o `"Activo"`. |
| `fechaCreacion` | `LocalDate` | `Usuario.fechaCreacion` | Fecha de alta/creación del usuario en el sistema (ISO-8601, `DATE`, orden descendente con desempate `usuario_id DESC`). |
| `rol` | `String` | `Usuario.rol.nombre` | Nombre del rol asignado (`Administrador Global`, `Administrador de Unidad`, `Auditor`, `Docente`). |
| `cargo` | `String` | Subentidad (`AdminGlobal`/`AdminUnidad`/`Auditor` o `Cargo` de `Docente`) | `cargoNombre.getLabel()` para admins/auditores; para `Docente`, categorías concatenadas de cargos vigentes (o último cargo histórico si está dado de baja, o `null` si no posee). |
| `ultimoAcceso` | `LocalDateTime` | `Usuario.ultimoAcceso` | Fecha y hora del último inicio de sesión exitoso (`null` si nunca ingresó). |
| `unidad` | `String` | `AdminUnidad.unidad` o `Cargo.unidad` | Nombre de la unidad académica asociada (informativo, `null` para roles globales). |

---

## Execution Order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-modelo-ultimo-acceso.md` | Agregar columna `usuario_ultimo_acceso` a `usuarios`, propiedad en `Usuario`, actualizar `init-atlas-db.sql` + migración y registrar timestamp en `AuthService.authenticate()` | `open-questions.md` (B1) |
| 2 | `spec-02-consulta-historial-usuarios.md` | Implementar `GET /api/usuarios/historial`, `UsuarioHistorialDTO`, consulta con orden cronológico descendente, cálculo de estado/cargo y RBAC por unidad | `spec-01-modelo-ultimo-acceso.md`, `open-questions.md` (B2, B3, R1, R2, M1, M2) |

---

## Suggested Increments / Backbone

1. **Slice 1 (Walking Skeleton — `spec-01`):** Persistir `usuario_ultimo_acceso` en `usuarios` y actualizarlo automáticamente en cada login exitoso desde `AuthService`.
2. **Slice 2 (Consulta cronológica y RBAC — `spec-02`):** Exponer `GET /api/usuarios/historial` ordenado por `fechaCreacion DESC, id DESC`, incluyendo usuarios activos, de licencia y dados de baja, con aislamiento estricto por unidad para `ADMIN_UNIDAD`.
3. **Slice 3 (Filtros y Exportación — extensión de `spec-02`):** Incorporar filtros combinados (`search`, `rol`, `estado`, `unidadId`) y soporte de exportación (`xlsx`/`pdf`) consistente con `GET /api/cambios/exportar`.
