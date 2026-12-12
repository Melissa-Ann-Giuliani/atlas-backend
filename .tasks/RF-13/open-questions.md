# Open Questions Document — RF-13

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-02: Asignación del `N° de Resolución` al aprobar la licencia

**Context:** En RF-12 (decisión **M1-B**), `licencia_nro_resolucion` se deja en `null` al momento de la solicitud del docente para ser asignado en la instancia administrativa. El requerimiento de RF-13 menciona `N° de Resolución` entre los datos visibles y solicita generar documentación oficial al aprobar, pero no define si el administrador ingresa manualmente el número de resolución (obligatorio u opcional) o si el backend lo autogenera. Sin definirlo, el contrato de `PUT /api/licencias/{id}/aprobar`, la validación del campo y el PDF generado quedarán ambiguos.

**Options:**

- [ ] **A)** El administrador ingresa `nroResolucion` manualmente como campo **obligatorio** (`@NotBlank`, máx. 20 caracteres) en el payload de aprobación.
- [x] **B)** El administrador puede ingresar `nroResolucion` de forma **opcional** (máx. 20 caracteres); si llega vacío, el backend autogenera un código institucional único (ej. `LIC-<ID>/<AÑO>`).
- [ ] **C)** El backend autogenera siempre `nroResolucion` automáticamente (el administrador no lo ingresa manualmente).

- [ ] **Other:** ______

**Notes:**

---

### B2 — spec-02: Momento de transición a estado `"Licencia"` (fechas futuras y múltiples designaciones)

**Context:** La salida de RF-13 indica *"El estado del docente se actualiza automáticamente, quedando en el sistema con el nuevo estado 'Licencia'"*. Actualmente `LicenciaExpirationService` y `LicenciaRepository.findActiveLicencias` operan sobre `designacion.estado = 'Licencia'`, `cargo.estado = 'Licencia'` y `docente.estado = 'Licencia'`, pero consideran la licencia activa recién cuando `CURRENT_DATE >= fechaInicio`. Si una solicitud se aprueba hoy con `fechaInicio` futura (o si el docente posee otras designaciones activas), no está definido si la transición de estados ocurre de inmediato o al llegar `fechaInicio`, ni cómo afecta a docentes con múltiples designaciones.

**Options:**

- [ ] **A)** Al aprobar, actualizar **inmediatamente** `designacion.estado = "Licencia"`, `cargo.estado = "Licencia"` (cargos de esa designación) y `docente.estado = "Licencia"` sin esperar a `fechaInicio`.
- [x] **B)** Actualizar `designacion`, `cargo` y `docente` a `"Licencia"` **inmediatamente solo si `fechaInicio <= hoy`**; si `fechaInicio > hoy`, mantenerlos en `"Activo"`/`"Asignado"` y que un scheduler diario en `LicenciaExpirationService` los transicione automáticamente cuando llegue `fechaInicio`.
- [ ] **C)** Igual que A para `designacion` y `cargo`, pero actualizar `docente.estado = "Licencia"` únicamente si el docente **no tiene otras designaciones** en estado `"Activo"`.

- [ ] **Other:** ______

**Notes:**

---

### B3 — spec-02: Motivo de rechazo al rechazar una solicitud

**Context:** El requerimiento indica *"Si se rechaza, se notifica al docente"*, pero no especifica si el administrador debe o puede informar un motivo/observación de rechazo ni dónde persistirlo. Actualmente la tabla `licencias` solo posee `licencia_observaciones VARCHAR(500)` (utilizado para los comentarios originales del docente en RF-12); reutilizar esa columna sobrescribiría el texto del docente.

**Options:**

- [ ] **A)** Agregar columna `licencia_motivo_rechazo VARCHAR(500)` (nullable) en `licencias` y requerir `motivoRechazo` **obligatorio** (`@NotBlank`) en `PUT /api/licencias/{id}/rechazar`, incluyéndolo en el email al docente.
- [x] **B)** Agregar columna `licencia_motivo_rechazo VARCHAR(500)` (nullable) en `licencias` y aceptar `motivoRechazo` como campo **opcional**, incluyéndolo en el email si fue provisto.
- [ ] **C)** No modificar la tabla `licencias`; aceptar `motivoRechazo` opcional únicamente para incluirlo en el email de notificación y en `tramites.tramite_descripcion`.

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-03: Almacenamiento y clasificación del documento PDF generado al aprobar

**Context:** Al aprobar se debe *"generar la documentación adecuada, vinculándola al docente, y dando la posibilidad de imprimir dicha documentación"*. El proyecto ya cuenta con `OpenPDF` (`pom.xml`) y `ArchivoService.guardarBytes(...)`, que clasifica archivos por `(tipo_tramite, tramite_id)`. Si no se define el `tipoTramite` del PDF generado (o si se genera al vuelo), el documento oficial podría mezclarse con los adjuntos subidos por el docente en RF-12 o perderse como registro auditable.

**Options:**

- [ ] **A)** Generar el PDF con `OpenPDF` al aprobar, persistirlo mediante `ArchivoService.guardarBytes(..., "LICENCIA_RESOLUCION", licencia.id)` (separado de los adjuntos `"LICENCIA"` del docente) y exponer `GET /api/licencias/{id}/documento` (`inline` por defecto para impresión directa, `?download=true` para descarga).
- [ ] **B)** Persistirlo con `tipoTramite = "LICENCIA"` junto a los adjuntos del docente (identificándolo por prefijo en `nombreOriginal`, ej. `resolucion_licencia_<id>.pdf`) y servirlo vía `GET /api/licencias/{id}/documento`.
- [ ] **C)** No persistir el PDF en disco ni en `archivos`; generarlo **al vuelo** cada vez que se solicita `GET /api/licencias/{id}/documento`.

- [x] **Other:** Proceder con la generación de pdf como en la aprobación de designación/redesignación 

**Notes:**

---

### R2 — spec-02: Regla de validación de superposición con otra licencia vigente

**Context:** La condición de RF-13 establece *"No debe existir superposición con otra licencia vigente del mismo docente"*. Aunque RF-12 ya bloquea solicitar si existe otra licencia activa o pendiente, al momento de aprobar podrían existir licencias aprobadas previamente (futuras, migradas o de otras designaciones) cuyo rango `[fechaInicio, COALESCE(fechaFin, fechaFinEstim)]` se solape con la solicitud en revisión.

**Options:**

- [ ] **A)** Al aprobar, validar que no exista otra licencia `APROBADA` del **mismo docente** (en cualquiera de sus designaciones, `id != actual`) cuyo rango `[fechaInicio, COALESCE(fechaFin, fechaFinEstim)]` se solape con `[solicitud.fechaInicio, solicitud.fechaFinEstim]`; rechazar con `409 Conflict` si hay intersección.
- [x] **B)** Validar solapamiento únicamente dentro de la **misma designación** (permitiendo licencias simultáneas en designaciones distintas del mismo docente).
- [ ] **C)** Validar únicamente que el docente no tenga otra licencia activa al día de hoy (`CURRENT_DATE`), sin verificar solapamiento de fechas futuras.

- [ ] **Other:** ______

**Notes:**

---

### R3 — spec-02: Evolución del historial de trámites (`tramites`) al aprobar o rechazar

**Context:** RF-12 registra un `Tramite` de tipo `SOLICITUD_LICENCIA` en estado `PENDIENTE`. Por otro lado, `LicenciaExpirationService` actualiza `TipoTramite.LICENCIA` a `FINALIZADO` cuando la licencia vence, y el enum `EstadoTramite` actualmente contiene `REGISTRADO`, `PENDIENTE`, `VIGENTE`, `FINALIZADO` y `ANULADO` (no posee `RECHAZADO`). Sin definir la convención exacta, el historial de trámites (RF-40) puede quedar inconsistente.

**Options:**

- [x] **A)** Al **aprobar**: actualizar `SOLICITUD_LICENCIA` a `FINALIZADO` y registrar un nuevo trámite `TipoTramite.LICENCIA` en estado `VIGENTE` (con `nroResolucion` y usuario responsable = administrador). Al **rechazar**: actualizar `SOLICITUD_LICENCIA` a `ANULADO` (con descripción del rechazo).
- [ ] **B)** Agregar `RECHAZADO` al enum `EstadoTramite`; al aprobar hacer lo mismo que en A (`SOLICITUD_LICENCIA` → `FINALIZADO` + nuevo `LICENCIA` en `VIGENTE`), y al rechazar actualizar `SOLICITUD_LICENCIA` a `RECHAZADO`.
- [ ] **C)** Actualizar únicamente el registro `SOLICITUD_LICENCIA` existente (`VIGENTE` al aprobar, `ANULADO` al rechazar) sin crear un segundo registro `LICENCIA`.

- [ ] **Other:** ______

**Notes:**

---

## Minor inconsistencies

---

### M1 — spec-01: Endpoint de listado de solicitudes y alerta de pendientes en dashboard

**Context:** `GET /api/licencias` actualmente devuelve solo licencias activas aprobadas (`findActiveLicencias`). RF-13 requiere listar solicitudes para revisarlas (*Trámites → Licencias*) y RF-12 anotó que el dashboard de `ADMIN_GLOBAL` / `ADMIN_UNIDAD` mostrará un modal si hay licencias `PENDIENTE`. Definir si se expone un endpoint dedicado evita romper clientes actuales de `GET /api/licencias`.

**Options:**

- [ ] **A)** Crear endpoints dedicados `GET /api/licencias/solicitudes` (paginado, default `estado = PENDIENTE`, con filtro opcional `estado`, respetando unidad de `ADMIN_UNIDAD`) y `GET /api/licencias/solicitudes/pendientes/count` para el modal del dashboard.
- [ ] **B)** Extender `GET /api/licencias` con un parámetro opcional `estado` (manteniendo activas vigentes como comportamiento por defecto) y exponer `GET /api/licencias/solicitudes/pendientes/count`.

- [x] **Other:** Ya en el frontend debería existir un modal que recibe un endpoint para mosrar licenciaturas pendientes

**Notes:**

---

### M2 — spec-01: Typo de actor en Entrada y campos faltantes en `LicenciaDetailDTO`

**Context:** En `raw-requirement.md`, el campo **Actor** indica `Administrador Global o Administrador de Unidad`, pero **Entrada** comienza diciendo *"El docente ingresa a Trámites..."* (error de copia de RF-12). Además, `LicenciaDetailDTO` actualmente no incluye `docenteLegajo` ni `observaciones` y calcula `estado` solo como `"Activa"`/`"Finalizada"` ignorando `"PENDIENTE"` y `"RECHAZADA"`.

**Options:**

- [x] **A)** Confirmar que el actor es `ADMIN_GLOBAL` / `ADMIN_UNIDAD` y extender `LicenciaDetailDTO` con `docenteLegajo`, `observaciones`, `motivoRechazo` (si aplica), `documentoResolucion` y el `estado` real de `Licencia`.
- [ ] **B)** Confirmar que el actor es `ADMIN_GLOBAL` / `ADMIN_UNIDAD` y crear un DTO separado `LicenciaSolicitudDetailDTO` exclusivo para la pantalla de revisión, dejando `LicenciaDetailDTO` sin cambios.

- [ ] **Other:** ______

**Notes:** Cambiar en la entrada de RF-13 a: "El administrador verá una lista de solicitudes de licencias pendientes, selecciona una de ellas"

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec | Impact | Short description | Decision |
|----|------|--------|-------------------|----------|
| B1 | 02 | Blocker | Asignación manual vs. autogenerada de `nroResolucion` al aprobar | **B** (`nroResolucion` opcional; autogenerado si vacío, ej. `LIC-<ID>/<AÑO>`) |
| B2 | 02 | Blocker | Momento de cambio a estado `"Licencia"` (fechas futuras y múltiples designaciones) | **B** (inmediato si `fechaInicio <= hoy`; scheduler diario en `LicenciaExpirationService` si futura) |
| B3 | 02 | Blocker | Obligatoriedad y persistencia de `motivoRechazo` al rechazar | **B** (columna `licencia_motivo_rechazo VARCHAR(500)` nullable; campo opcional en payload y email) |
| R1 | 03 | Risk | Almacenamiento y `tipoTramite` del PDF oficial generado al aprobar | **Other** (igual que RF-09/RF-37: responsabilidad del Frontend vía DTO enriquecido para renderizar/imprimir) |
| R2 | 02 | Risk | Alcance de validación de superposición de fechas al aprobar | **B** (solapamiento únicamente dentro de la misma `Designacion`) |
| R3 | 02 | Risk | Evolución de registros en `tramites` y `EstadoTramite` al aprobar/rechazar | **A** (`SOLICITUD_LICENCIA` → `FINALIZADO` + nuevo `LICENCIA` `VIGENTE` al aprobar; `ANULADO` al rechazar) |
| M1 | 01 | Minor | Endpoint dedicado `/solicitudes` vs. extensión de `GET /api/licencias` | **Other** (alinear con modal de licencias pendientes ya existente en frontend + `GET /api/licencias/solicitudes`) |
| M2 | 01 | Minor | Confirmación de actor y extensión de `LicenciaDetailDTO` (`legajo`, `observaciones`, `estado`) | **A** (actor admin, entrada corregida y `LicenciaDetailDTO` extendido) |
