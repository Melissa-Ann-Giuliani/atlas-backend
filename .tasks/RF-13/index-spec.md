# RF-13 — specification index: Gestionar las licencias solicitadas por los docentes

## Source artifacts

| File | Purpose |
| ---- | ------- |
| `raw-requirement.md` | Requerimiento original para gestionar (revisar, aprobar, rechazar y documentar) las licencias solicitadas por docentes (RF-13; entrada actualizada según **M2**) |
| `open-questions.md` | Registro de decisiones acordadas (`B1: B`, `B2: B`, `B3: B`, `R1: Other [patrón RF-09/RF-37]`, `R2: B`, `R3: A`, `M1: Other [modal frontend]`, `M2: A` — todas resueltas) |
| `spec-01-listar-revisar-solicitudes-licencia.md` | Listado paginado de solicitudes de licencias para `ADMIN_GLOBAL` / `ADMIN_UNIDAD` (alineado con el modal de pendientes del frontend) y detalle completo ("Revisar") |
| `spec-02-aprobar-rechazar-licencia.md` | Flujo transaccional de aprobación y rechazo de una solicitud `PENDIENTE`, asignación opcional/autogenerada de `nroResolucion`, validación de superposición por designación, transición inmediata o diferida (scheduler) a `"Licencia"`, actualización de `Tramite` y notificación al docente |
| `spec-03-generar-imprimir-documentacion-licencia.md` | Contrato de documentación institucional enriquecida para renderizado e impresión desde el frontend (mismo patrón que RF-09 / RF-37 de designación/redesignación) |
| `solution-diagrams.md` | Diagramas de secuencia, clases y máquina de estados del flujo completo de gestión de licencias |

## Field mapping (contract ↔ Core)

### Database Schema Updates
- **Tabla `licencias`**:
  - `licencia_estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'` *(ya incorporada en RF-12; valores: `PENDIENTE`, `APROBADA`, `RECHAZADA`, `FINALIZADA`)*.
  - `licencia_observaciones VARCHAR(500)` *(ya incorporada en RF-12; observaciones ingresadas por el docente)*.
  - `licencia_motivo_rechazo VARCHAR(500)` nullable *(Decisión **B3 - Opción B**; motivo opcional de rechazo administrativo)*.

### Detail View ("Revisar" & Comprobante Imprimible): `GET /api/licencias/{id}` (`LicenciaDetailDTO`)

| Raw Requirement Field | Contract Field | Java Field / Type | Domain / Source | Notas |
| --------------------- | -------------- | ----------------- | --------------- | ----- |
| N° de Legajo | `docenteLegajo` | `Integer docenteLegajo` | `Docente.legajo` | **Nuevo campo** en `LicenciaDetailDTO` (**M2-A**). |
| N° de Resolución | `nroResolucion` | `String nroResolucion` | `Licencia.nroResolucion` | `null` mientras esté `PENDIENTE`; ingresado opcionalmente o autogenerado (`LIC-<ID>/<AÑO>`) al aprobar (**B1-B**). |
| Apellido y Nombre | `docenteNombreCompleto` | `String docenteNombreCompleto` | `Docente.apellido + ", " + Docente.nombre` | Ya existe en `LicenciaDetailDTO`. |
| Departamento/Centro/Instituto | `unidadNombre` / `cargosDetalle[].unidadNombre` | `String` | `Cargo.unidad.unidadNombre` | Ya existe en `LicenciaDetailDTO`. |
| Categoría | `cargosDetalle[].categoria` | `String` | `Cargo.categoria.categoriaNombre` | Ya existe en `LicenciaDetailDTO`. |
| Dedicación | `cargosDetalle[].dedicacion` | `String` | `Cargo.dedicacion.dedicacionNombre` | Ya existe en `LicenciaDetailDTO`. |
| Carácter | `cargosDetalle[].caracter` | `String` | `Cargo.caracter.caracterNombre` | Ya existe en `LicenciaDetailDTO`. |
| Motivo de Licencia | `motivoId`, `motivoNombre`, `motivoDiasCorresp` | `Integer`, `String`, `Integer` | `Licencia.motivo` | Ya existe en `LicenciaDetailDTO`. |
| Fecha de comienzo | `fechaInicio` | `LocalDate` | `Licencia.fechaInicio` | Ya existe en `LicenciaDetailDTO`. |
| Cantidad de Días | `cantidadDias` | `Integer` | `Licencia.cantidadDias` | Ya existe en `LicenciaDetailDTO`. |
| Fecha de Finalización | `fechaFin`, `fechaFinEstim` | `LocalDate` | `Licencia.fechaFin` / `fechaFinEstim` | Ya existe en `LicenciaDetailDTO`. |
| Observaciones o comentarios | `observaciones` | `String` | `Licencia.observaciones` | **Nuevo campo** en `LicenciaDetailDTO` (**M2-A**). |
| Archivos adjuntos | `documentacionAdjunta` | `List<ArchivoAdjuntoData>` | `Archivo` (`tipoTramite = "LICENCIA"`) | Ya existe; descargables vía `/api/archivos/descargar/{nombreEncriptado}`. |
| Estado de solicitud | `estado` | `String` | `Licencia.estado` | Reflejar `PENDIENTE`, `APROBADA`, `RECHAZADA`, `FINALIZADA` (**M2-A**). |
| Motivo de rechazo | `motivoRechazo` | `String` | `Licencia.motivoRechazo` | Nullable; poblado si `estado = RECHAZADA` y el admin ingresó motivo (**B3-B**). |

### Actions: List, Review, Approve & Reject

| Action | Endpoint | Request DTO | Response DTO | Side Effects |
| ------ | -------- | ----------- | ------------ | ------------ |
| Listar solicitudes | `GET /api/licencias/solicitudes` *(alinear ruta/contrato con el modal de pendientes del frontend, **M1**)* | Query params: `estado` (default `PENDIENTE`), `search`, `motivoId`, `fechaDesde`, `fechaHasta`, `unidadId`, `page`, `size` | `Page<LicenciaSolicitudListDTO>` | Solo lectura; `ADMIN_UNIDAD` restringido a su unidad. |
| Revisar solicitud / Datos imprimibles | `GET /api/licencias/{id}` | Path `id` | `LicenciaDetailDTO` | Verifica alcance de unidad para `ADMIN_UNIDAD` (y titularidad si consulta el `DOCENTE`, `spec-03`). |
| Aprobar solicitud | `PUT /api/licencias/{id}/aprobar` | `AprobarLicenciaRequest` (`nroResolucion` opcional, máx. 20 chars) | `GestionLicenciaResponseDTO` (incluye datos enriquecidos para comprobante imprimible en frontend, **R1**) | Valida precondiciones y solapamiento en la misma designación (**R2-B**), asigna o autogenera `nroResolucion` (**B1-B**), pasa licencia a `APROBADA`, actualiza `Designacion`/`Cargo`/`Docente` a `"Licencia"` solo si `fechaInicio <= hoy` (**B2-B**), actualiza `Tramite` (**R3-A**) y envía email al docente. |
| Rechazar solicitud | `PUT /api/licencias/{id}/rechazar` | `RechazarLicenciaRequest` (`motivoRechazo` opcional, máx. 500 chars) | `GestionLicenciaResponseDTO` | Pasa licencia a `RECHAZADA`, persiste `motivoRechazo` si se proveyó (**B3-B**), actualiza `Tramite` a `ANULADO` (**R3-A**), mantiene estados sin cambios y envía email al docente. |

## Execution order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-listar-revisar-solicitudes-licencia.md` | Consulta paginada de solicitudes de licencia (alineada al modal de pendientes del frontend) y vista detallada "Revisar" en `LicenciaDetailDTO` con `docenteLegajo`, `observaciones`, `motivoRechazo`, `estado` real y adjuntos. | RF-12 (`Licencia.estado`, `Licencia.observaciones`), `ArchivoRepository` |
| 2 | `spec-02-aprobar-rechazar-licencia.md` | Endpoints transaccionales para aprobar o rechazar solicitudes `PENDIENTE`, `nroResolucion` opcional/autogenerado, validación de solapamiento en la misma designación, transición inmediata (`fechaInicio <= hoy`) o diferida por scheduler en `LicenciaExpirationService`, actualización de `TramiteService` y notificación vía `EmailService`. | `spec-01`, `DesignacionRepository`, `CargoRepository`, `DocenteRepository`, `LicenciaExpirationService`, `TramiteService`, `EmailService` |
| 3 | `spec-03-generar-imprimir-documentacion-licencia.md` | Contrato enriquecido de comprobante/resolución de licencia (en la respuesta de aprobación y en `GET /api/licencias/{id}`) siguiendo el patrón de RF-09/RF-37 para renderizado e impresión desde el frontend, con acceso autorizado para administradores y el docente titular. | `spec-01`, `spec-02` |

## Suggested increments / Backbone

1. **Slice 1 — Visibilidad y Revisión (`spec-01`)**:
   - Exponer `GET /api/licencias/solicitudes` con control de acceso por rol y unidad (verificando compatibilidad con el endpoint consumido por el modal de licencias pendientes del frontend).
   - Enriquecer `LicenciaDetailDTO` y `LicenciaService.getLicenciaDetails` con `docenteLegajo`, `observaciones`, `motivoRechazo` y el `estado` real de la solicitud.
2. **Slice 2 — Decisión Administrativa y Activación Diferida (`spec-02`)**:
   - Agregar columna `licencia_motivo_rechazo VARCHAR(500)` en `init-atlas-db.sql` y `Licencia.java`.
   - Implementar `PUT /api/licencias/{id}/aprobar` y `PUT /api/licencias/{id}/rechazar` con todas las validaciones y notificaciones.
   - Extender `LicenciaExpirationService` con activación automática (en startup y cron diario) para licencias `APROBADA` cuya `fechaInicio <= hoy`.
3. **Slice 3 — Documentación Imprimible vía DTO Enriquecido (`spec-03`)**:
   - Asegurar que `GestionLicenciaResponseDTO` (al aprobar) y `LicenciaDetailDTO` (en `GET /api/licencias/{id}`) incluyan todos los campos institucionales y del administrador emisor para renderizar/imprimir el comprobante PDF desde el frontend (igual que en designación/redesignación), habilitando lectura de su propia licencia al `DOCENTE`.
