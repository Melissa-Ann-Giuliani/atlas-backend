# RF-15 — specification index: Registrar las renuncias de los docentes

## Source artifacts

| File | Purpose |
| ---- | ------- |
| [raw-requirement.md](./raw-requirement.md) | Requerimiento original para registrar las renuncias de los docentes (RF-15). |
| [open-questions.md](./open-questions.md) | Registro de decisiones resueltas (`B1`–`B4`, `R1`–`R2`, `M1`). |
| [spec-01-registrar-renuncia-docente.md](./spec-01-registrar-renuncia-docente.md) | Catálogo de motivos de renuncia (`GET /api/motivos-renuncia`) y registro transaccional de renuncia (`POST /api/renuncias`) con validaciones de estado/unidad, adjuntos (`Archivo`), actualización de designación/cargos/docente y trazabilidad en `Tramite`. |
| [spec-02-consultar-imprimir-documentacion-renuncia.md](./spec-02-consultar-imprimir-documentacion-renuncia.md) | Consulta de renuncias (`GET /api/renuncias`, `GET /api/renuncias/{id}`) y contrato de documentación institucional enriquecida para renderizado e impresión desde el frontend (patrón RF-09 / RF-13 / RF-37). |
| [solution-diagrams.md](./solution-diagrams.md) | Diagramas de secuencia, clases y máquina de estados del flujo completo de registro y documentación de renuncias. |

## Field mapping (contract ↔ Core)

### Database Schema Updates
- **Tabla `renuncias`** (existente en `init-atlas-db.sql`):
  - `renuncia_observaciones VARCHAR(500)` nullable *(nueva columna requerida para almacenar "Observaciones o comentarios" del raw requirement)*.
  - `renuncia_estado VARCHAR(30) NOT NULL DEFAULT 'EFECTIVA'` *(nueva columna para distinguir `PARTE_NOVEDADES`, `RESUELTA` y `EFECTIVA` según **B2**)*.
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
| Fecha efectiva de renuncia | `fechaEfectiva` | `LocalDate fechaEfectiva` | `Renuncia.fechaEfectiva` | Obligatoria (o actualizable al cargar resolución); determina cuándo se aplica la baja (**B2**). |
| N° de Parte / Resolución | `nroResolucion` | `String nroResolucion` | `Renuncia.nroResolucion` | Obligatorio (`@NotBlank`, máx. 20 caracteres, **B1-A**). Puede ser inicialmente el n° de parte de novedades y luego actualizarse al n° de resolución (**B2**). |
| ¿Es parte de novedades? | `esParteNovedades` | `Boolean esParteNovedades` | `Renuncia.estado` | Opcional (default `false`). Si `true`, registra en estado `PARTE_NOVEDADES` sin aplicar baja hasta cargar resolución (**B2**). |
| Observaciones o comentarios | `observaciones` | `String observaciones` | `Renuncia.observaciones` | Opcional, máx. 500 caracteres. |
| Posibles archivos a adjuntar | `archivos` | `List<MultipartFile>` | `Archivo` (`tipoTramite = "RENUNCIA"`) | Opcional; persistidos vía `ArchivoService`. |

### Response & Printable Detail: `RenunciaResponseDTO` / `RenunciaDetailDTO`

| Action | Endpoint | Request | Response DTO | Side Effects |
| ------ | -------- | ------- | ------------ | ------------ |
| Listar motivos | `GET /api/motivos-renuncia` | — | `List<MotivoRenuncia>` | Solo lectura. |
| Registrar renuncia | `POST /api/renuncias` | `RenunciaCreateRequest` + `archivos` (opcional) | `RenunciaResponseDTO` | Persiste `Renuncia` (`PARTE_NOVEDADES`, `RESUELTA` o `EFECTIVA`), adjuntos (`Archivo`), aplica efectos de dominio si corresponde (`B2`/`B3-D`/`B4-A`/`R1-A`/`M1-A`) y registra `Tramite` (`TipoTramite.RENUNCIA`). |
| Actualizar a resolución | `PATCH /api/renuncias/{id}/resolucion` | `RenunciaResolucionRequest` (`nroResolucion`, `fechaEfectiva`) | `RenunciaResponseDTO` | Reemplaza el n° de parte de novedades por el n° de resolución (**B2**); si `fechaEfectiva <= hoy` aplica la baja de inmediato (`EFECTIVA`), si es futura queda `RESUELTA` para el scheduler diario. |
| Listar renuncias | `GET /api/renuncias` | Query params: `docenteId`, `motivoId`, `unidadId`, `fechaDesde`, `fechaHasta`, `page`, `size` | `Page<RenunciaListDTO>` | Solo lectura; `ADMIN_UNIDAD` restringido a su unidad. |
| Detalle / Comprobante imprimible | `GET /api/renuncias/{id}` | Path `id` | `RenunciaDetailDTO` | Lectura autorizada para `ADMIN_GLOBAL`, `ADMIN_UNIDAD` (su unidad), `AUDITOR` y `DOCENTE` titular. |

## Execution order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-registrar-renuncia-docente.md` | Seed de `motivos_renuncias`, columnas `renuncia_observaciones` y `renuncia_estado`, `GET /api/motivos-renuncia`, `POST /api/renuncias`, `PATCH /api/renuncias/{id}/resolucion` y scheduler diario `RenunciaEffectiveService`. | `DesignacionRepository`, `CargoRepository`, `DocenteRepository`, `LicenciaRepository`, `ArchivoService`, `TramiteService` |
| 2 | `spec-02-consultar-imprimir-documentacion-renuncia.md` | Endpoints `GET /api/renuncias` y `GET /api/renuncias/{id}` + contrato enriquecido (`RenunciaResponseDTO` / `RenunciaDetailDTO`, **R2-A**) para renderizado e impresión desde el frontend. | `spec-01` |

## Suggested increments / Backbone

1. **Slice 1 — Registro Transaccional de Renuncia (`spec-01`)**:
   - Agregar `renuncia_observaciones` en `init-atlas-db.sql` y `Renuncia.java`, y sembrar los 4 motivos en `motivos_renuncias`.
   - Exponer `GET /api/motivos-renuncia` y `POST /api/renuncias` con control de acceso (`ADMIN_GLOBAL` / `ADMIN_UNIDAD`), validaciones de negocio, adjuntos vía `ArchivoService` y registro de `Tramite`.
2. **Slice 2 — Consulta y Documentación Imprimible (`spec-02`)**:
   - Exponer `GET /api/renuncias` y `GET /api/renuncias/{id}` con DTO enriquecido (mismo patrón que RF-09/RF-13/RF-37) para que el frontend renderice e imprima la constancia/resolución vinculada al docente.
