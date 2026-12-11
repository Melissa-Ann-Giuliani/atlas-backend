# RF-12 — specification index: Solicitar una licencia

## Source artifacts

| File | Purpose |
| ---- | ------- |
| `raw-requirement.md` | Requerimiento original para que un docente solicite una licencia (RF-12) |
| `open-questions.md` | Registro de decisiones acordadas (B1: A, B2: A, B3: A, R1: A, R2: A, R3: A, M1: B — todas resueltas) |
| `spec-01-solicitar-licencia.md` | Especificación formal en Gherkin para la solicitud de licencia por parte del docente, validaciones de negocio, adjuntos y notificación |
| `solution-diagrams.md` | Diagramas de secuencia, clases y estados del ciclo de solicitud de licencia |

## Field mapping (contract ↔ Core)

### Database Schema Updates
- **Tabla `licencias`**:
  - `licencia_estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'` (Decisión **B1 - Opción A**; valores: `PENDIENTE`, `APROBADA`, `RECHAZADA`, `FINALIZADA`).
  - `licencia_observaciones VARCHAR(500)` nullable (Decisión **B2 - Opción A**).

### Request: `POST /api/licencias/solicitar` (`multipart/form-data`: parte `solicitud` JSON `SolicitarLicenciaRequest` + parte opcional `archivos` `List<MultipartFile>`, Decisión **R2 - Opción A**)

| Raw Requirement Field | Contract Field | Java Field / Type | Domain / Source | Validaciones / Notas |
| --------------------- | -------------- | ----------------- | --------------- | -------------------- |
| N° de Legajo | *(auto-derivado)* | `Docente.legajo` | `Docente` autenticado | Derivado del usuario autenticado (Decisión **B3 - Opción A**). |
| Apellido y Nombre | *(auto-derivado)* | `Usuario.apellido`, `Usuario.nombre` | `Docente` autenticado | Derivado del usuario autenticado (Decisión **B3 - Opción A**). |
| Departamento/Centro/Instituto | *(auto-derivado)* | `Cargo.unidad` | `Designacion` → `Cargo` | Derivado de la `designacionId` seleccionada (Decisión **B3 - Opción A**). |
| Categoría / Dedicación / Carácter | *(auto-derivado)* | `Cargo.categoria`, `Cargo.dedicacion`, `Cargo.caracter` | `Designacion` → `Cargo` | Derivados de la `designacionId` seleccionada (Decisión **B3 - Opción A**). |
| Designación objetivo | `solicitud.designacionId` | `Integer designacionId` | `Licencia.designacion` | Obligatorio (`@NotNull`). Debe pertenecer al docente autenticado y estar en estado `"Activo"`. |
| N° de Resolución | *(omitido)* | `Licencia.nroResolucion = null` | `Licencia.nroResolucion` | Omitido en la solicitud del docente; reservado para la aprobación administrativa (Decisión **M1 - Opción B**). |
| Motivo de Licencia | `solicitud.motivoId` | `Integer motivoId` | `Licencia.motivo` | Obligatorio (`@NotNull`). Debe existir en `motivos_licencias`. |
| Fecha de comienzo | `solicitud.fechaInicio` | `LocalDate fechaInicio` | `Licencia.fechaInicio` | Obligatorio (`@NotNull`). |
| Cantidad de Días | `solicitud.cantidadDias` | `Integer cantidadDias` | `Licencia.cantidadDias` | Obligatorio (`@NotNull`, `@Min(1)`). Debe cumplir `cantidadDias <= motivo.diasCorresp` cuando `diasCorresp > 0` (Decisión **R1 - Opción A**). |
| Fecha de Finalización | *(calculado)* | `LocalDate fechaFinEstim` | `Licencia.fechaFinEstim` | Calculado en backend: `fechaInicio.plusDays(cantidadDias - 1)` en días corridos (Decisión **R1 - Opción A**). |
| Observaciones o comentarios | `solicitud.observaciones` | `String observaciones` | `Licencia.observaciones` | Opcional (`@Size(max = 500)`, Decisión **B2 - Opción A**). |
| Archivos adjuntos | `archivos` | `List<MultipartFile>` | `Archivo` (`tipoTramite = "LICENCIA"`) | Opcional. Guardados en la misma transacción vía `ArchivoService` (Decisión **R2 - Opción A**). |

### Response: `201 Created` (`SolicitarLicenciaResponseDTO`)

| Contract Field | Domain Field | Descripción |
| -------------- | ------------ | ----------- |
| `id` | `Licencia.id` | ID de la solicitud de licencia creada |
| `estado` | `Licencia.estado` | `"PENDIENTE"` |
| `designacionId` | `Licencia.designacion.designacionId` | ID de la designación asociada |
| `motivoNombre` | `Licencia.motivo.nombre` | Nombre del motivo seleccionado |
| `fechaInicio` | `Licencia.fechaInicio` | Fecha de inicio solicitada |
| `fechaFinEstim` | `Licencia.fechaFinEstim` | Fecha de finalización estimada |
| `cantidadDias` | `Licencia.cantidadDias` | Cantidad de días solicitados |
| `observaciones` | `Licencia.observaciones` | Comentarios ingresados por el docente |
| `archivos` | `List<ArchivoAdjuntoDTO>` | Metadatos de los archivos adjuntos guardados |
| `mensaje` | *(constante)* | `"La solicitud ha sido enviada a administración, y será notificado ante su aprobación o rechazo."` |

## Execution order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-solicitar-licencia.md` | Endpoint `POST /api/licencias/solicitar`: autenticación de `DOCENTE`, derivación de datos de docente/designación/cargo, validación de ausencia de otra licencia activa/pendiente, validación de motivo y fechas, persistencia en `licencias` con estado `PENDIENTE`, guardado de adjuntos en `ArchivoService`, registro de trámite y notificación a administración. | `Docente`, `Designacion`, `MotivoLicencia`, `ArchivoService` |

## Suggested increments / Backbone

1. **Database & Entity Evolution**:
   - Agregar `licencia_estado` y `licencia_observaciones` en `init-atlas-db.sql` y `Licencia.java`.
   - Verificar que `LicenciaRepository.findActiveLicencias(...)` excluya licencias en estado `PENDIENTE` / `RECHAZADA`.
2. **Core Service & Validation (`LicenciaService`)**:
   - Implementar `@Transactional solicitarLicencia(...)`:
     - Resolver `Docente` desde `Authentication`.
     - Validar que la `Designacion` exista, pertenezca al docente y esté en estado `"Activo"`.
     - Validar que el docente no posea otra licencia activa (ni pendiente, según **B1**).
     - Validar `MotivoLicencia`, `fechaInicio`, `cantidadDias` y `fechaFinEstim`.
     - Persistir `Licencia` en estado `PENDIENTE`.
3. **Attachments & Notifications**:
   - Guardar archivos opcionales con `ArchivoService.guardarArchivo(file, "LICENCIA", licencia.getId())`.
   - Registrar trámite en `tramites` (`SOLICITUD_LICENCIA`, estado `PENDIENTE`) mediante `TramiteService` y enviar notificación por email a los `ADMIN_UNIDAD` de la unidad correspondiente (o `ADMIN_GLOBAL` si no hay) vía `EmailService` (Decisión **R3 - Opción A**).
   - *(Nota frontend)*: El dashboard de `ADMIN_GLOBAL` / `ADMIN_UNIDAD` mostrará un modal al iniciar sesión si existen licencias en estado `PENDIENTE`.
