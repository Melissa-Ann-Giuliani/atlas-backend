# RF-15 — specification index: Registrar las renuncias de los docentes

## Source artifacts

| File | Purpose |
| ---- | ------- |
| [raw-requirement.md](./raw-requirement.md) | Requerimiento original para registrar las renuncias de los docentes (RF-15). |
| [open-questions.md](./open-questions.md) | Registro de bloqueantes (`B1`–`B4`), riesgos (`R1`–`R2`) e inconsistencias menores (`M1`) pendientes de definición antes de implementar. |
| [spec-01-registrar-renuncia-docente.md](./spec-01-registrar-renuncia-docente.md) | Catálogo de motivos de renuncia (`GET /api/motivos-renuncia`) y registro transaccional de renuncia (`POST /api/renuncias`) con validaciones de estado/unidad, adjuntos (`Archivo`), actualización de designación/cargos/docente y trazabilidad en `Tramite`. |
| [spec-02-consultar-imprimir-documentacion-renuncia.md](./spec-02-consultar-imprimir-documentacion-renuncia.md) | Consulta de renuncias (`GET /api/renuncias`, `GET /api/renuncias/{id}`) y contrato de documentación institucional enriquecida para renderizado e impresión desde el frontend (patrón RF-09 / RF-13 / RF-37). |
| [solution-diagrams.md](./solution-diagrams.md) | Diagramas de secuencia, clases y máquina de estados del flujo completo de registro y documentación de renuncias. |

## Field mapping (contract ↔ Core)

### Database Schema Updates
- **Tabla `renuncias`** (existente en `init-atlas-db.sql`):
  - `renuncia_observaciones VARCHAR(500)` nullable *(nueva columna requerida para almacenar "Observaciones o comentarios" del raw requirement)*.
- **Tabla `motivos_renuncias`** (existente en `init-atlas-db.sql`):
  - Seed inicial de los 4 motivos definidos en `raw-requirement.md`:
    1. `Renuncia explícita`
    2. `Renuncia por jubilación`
    3. `Baja por falta de financiamiento`
    4. `Cese de actividad en caso de baja por sanción`

### Registration Request: `POST /api/renuncias` (`RenunciaCreateRequest` + `archivos`)

| Raw Requirement Field | Contract Field | Java Field / Type | Domain / Source | Notas |
| --------------------- | -------------- | ----------------- | --------------- | ----- |
| Docente | `docenteId` | `Integer docenteId` | `Docente.id` (`Designacion.usuarioId`) | Debe existir y estar en estado `"Activo"`. |
| Motivo de renuncia | `motivoId` | `Integer motivoId` | `MotivoRenuncia.id` | Validado contra catálogo `motivos_renuncias`. |
| Designación a renunciar | `designacionId` | `Integer designacionId` | `Designacion.designacionId` | Debe pertenecer al docente y estar activa (sin renuncia previa). |
| Fecha efectiva de renuncia | `fechaEfectiva` | `LocalDate fechaEfectiva` | `Renuncia.fechaEfectiva` | Obligatoria; ver **B2** para fechas futuras. |
| N° de Resolución | `nroResolucion` | `String nroResolucion` | `Renuncia.nroResolucion` | Columna `NOT NULL` en DB; manejo pendiente de **B1**. |
| Observaciones o comentarios | `observaciones` | `String observaciones` | `Renuncia.observaciones` | Opcional, máx. 500 caracteres. |
| Posibles archivos a adjuntar | `archivos` | `List<MultipartFile>` | `Archivo` (`tipoTramite = "RENUNCIA"`) | Opcional; persistidos vía `ArchivoService`. |

### Response & Printable Detail: `RenunciaResponseDTO` / `RenunciaDetailDTO`

| Action | Endpoint | Request | Response DTO | Side Effects |
| ------ | -------- | ------- | ------------ | ------------ |
| Listar motivos | `GET /api/motivos-renuncia` | — | `List<MotivoRenuncia>` | Solo lectura. |
| Registrar renuncia | `POST /api/renuncias` | `RenunciaCreateRequest` + `archivos` (opcional) | `RenunciaResponseDTO` | Persiste `Renuncia`, adjuntos (`Archivo`), actualiza `Designacion`/`Cargo`/`Docente` (según **B2/B3/B4/R1**) y registra `Tramite` (`TipoTramite.RENUNCIA`). |
| Listar renuncias | `GET /api/renuncias` | Query params: `docenteId`, `motivoId`, `unidadId`, `fechaDesde`, `fechaHasta`, `page`, `size` | `Page<RenunciaListDTO>` | Solo lectura; `ADMIN_UNIDAD` restringido a su unidad. |
| Detalle / Comprobante imprimible | `GET /api/renuncias/{id}` | Path `id` | `RenunciaDetailDTO` | Lectura autorizada para `ADMIN_GLOBAL`, `ADMIN_UNIDAD` (su unidad), `AUDITOR` y `DOCENTE` titular. |

## Execution order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-registrar-renuncia-docente.md` | Seed de `motivos_renuncias`, columna `renuncia_observaciones`, `GET /api/motivos-renuncia` y `POST /api/renuncias` con validaciones de rol/unidad/estado, adjuntos y efectos de dominio. | Resolución de `B1`–`B4`, `R1`, `M1` en `open-questions.md`; `DesignacionRepository`, `CargoRepository`, `DocenteRepository`, `ArchivoService`, `TramiteService` |
| 2 | `spec-02-consultar-imprimir-documentacion-renuncia.md` | Endpoints `GET /api/renuncias` y `GET /api/renuncias/{id}` + contrato enriquecido (`RenunciaResponseDTO` / `RenunciaDetailDTO`) para renderizado e impresión desde el frontend. | `spec-01`, resolución de `R2` en `open-questions.md` |

## Suggested increments / Backbone

1. **Slice 1 — Registro Transaccional de Renuncia (`spec-01`)**:
   - Agregar `renuncia_observaciones` en `init-atlas-db.sql` y `Renuncia.java`, y sembrar los 4 motivos en `motivos_renuncias`.
   - Exponer `GET /api/motivos-renuncia` y `POST /api/renuncias` con control de acceso (`ADMIN_GLOBAL` / `ADMIN_UNIDAD`), validaciones de negocio, adjuntos vía `ArchivoService` y registro de `Tramite`.
2. **Slice 2 — Consulta y Documentación Imprimible (`spec-02`)**:
   - Exponer `GET /api/renuncias` y `GET /api/renuncias/{id}` con DTO enriquecido (mismo patrón que RF-09/RF-13/RF-37) para que el frontend renderice e imprima la constancia/resolución vinculada al docente.
