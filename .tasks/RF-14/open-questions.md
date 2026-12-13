# Open Questions Document — RF-14

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-01: Regla de asignación de días de licencia según categoría y/o antigüedad

**Context:** El requerimiento indica que *"el docente debe tener un periodo de licencia asignado según su categoría/antigüedad"*, pero actualmente no existe en `init-atlas-db.sql` ni en el backend ninguna tabla, escala o fórmula que convierta `docente_fecha_ingreso` + `docente_antig_previa` y/o `categoria_nombre` en una cantidad de días asignados. Sin definir esta regla (y cómo resolver el caso de docentes con múltiples cargos de distinta categoría), no es posible implementar el cálculo de `diasAsignados` ni de `diasRestantes`.

**Options:**

- [ ] **A)** Escala por **antigüedad total** (`años desde fechaIngreso + antigPrevia`), estándar CCT Docentes Universitarios / Ley 20.744: `< 5 años = 30 días`, `5 a < 10 años = 35 días`, `10 a < 15 años = 40 días`, `15 a < 20 años = 45 días`, `>= 20 años = 50 días` (configurable en propiedades/BD, independiente de la categoría).
- [ ] **B)** Escala por **antigüedad total** (Art. 150 LCT / estándar): `<= 5 años = 14 días`, `> 5 a 10 años = 21 días`, `> 10 a 20 años = 28 días`, `> 20 años = 35 días`.
- [ ] **C)** Tabla de configuración en BD (`reglas_licencia_periodo` o columnas en `categorias` + tramos de antigüedad) donde cada combinación `(categoria_id, antiguedad_min, antiguedad_max)` define los `dias_asignados`, tomando la categoría de mayor jerarquía si el docente tiene varios cargos activos.
- [x] **D)** Usar el cupo por motivo ya existente en `motivos_licencias.motivo_l_dias_corresp` (`Maternidad: 90`, `Enfermedad: 30`, `Estudio: 15`, `Razones Particulares: 6`) como tope anual por motivo, sin depender de antigüedad/categoría.

- [ ] **Other:** ______

**Notes:** Modifica raw-requirements en base a esta corrección

---

### B2 — spec-01: Alcance de "licencias apropiadas" (motivos y estados que descuentan días)

**Context:** El requerimiento establece que *"se descuentan automáticamente los días ya utilizados en licencias apropiadas dentro del período vigente"*. La redacción deja dos ambigüedades bloqueantes: (1) qué estados de `Licencia.estado` descuentan días (`APROBADA`, `FINALIZADA`, ¿también `PENDIENTE`?) y (2) si descuentan **todos** los `motivos_licencias` de un pozo único o solo determinados motivos (por ejemplo, una licencia anual ordinaria o un saldo discriminado por motivo).

**Options:**

- [ ] **A)** Descuentan todas las licencias en estado **`APROBADA` y `FINALIZADA`** (excluye `PENDIENTE` y `RECHAZADA`) de **todos** los motivos registrados en `motivos_licencias` contra un único saldo general del docente.
- [ ] **B)** Descuentan las licencias en estado **`APROBADA` y `FINALIZADA`** discriminadas **por motivo** (o solo para los motivos marcados como `descuenta_cupo = true` en `motivos_licencias`, por ej. un nuevo motivo `"Licencia Anual Ordinaria"`), exponiendo tanto el resumen general como el desglose si aplica.
- [ ] **C)** Igual que A, pero las licencias **`PENDIENTE`** también se descuentan/reservan preventivamente (o se muestran aparte como `diasPendientes`).

- [x] **Other:** Se descuentan solo de estado APROBADA

**Notes:**

---

### B3 — spec-02: Significado de "días restantes de la licencia" en la vista de Administrador (Listado → Licencias → licencia activa)

**Context:** En el perfil del docente el requerimiento habla de *"días restantes de su licencia"* (saldo del período), mientras que para administradores indica *"en cualquier licencia activa, la cantidad de días restantes de la licencia y el docente ligado a ella"*. Si no se aclara qué magnitud mostrar en `GET /api/licencias` y `GET /api/licencias/{id}`, backend y frontend pueden mostrar métricas distintas (saldo anual del docente vs. días calendario faltantes para que venza esa licencia puntual).

**Options:**

- [ ] **A)** Mostrar **ambos valores explícitamente separados** en `LicenciaDetailDTO` (y el principal en `LicenciaListDTO`): `diasRestantesLicencia` (días calendario desde `hoy` hasta `COALESCE(fechaFin, fechaFinEstim)` de esa licencia activa) **y** `saldoPeriodoDocente` (`diasAsignados`, `diasUtilizados`, `diasRestantesPeriodo` del período vigente).
- [x] **B)** Mostrar únicamente los **días restantes del saldo del período vigente del docente** (`diasRestantesPeriodo`), consistente con la vista de Perfil del Docente.
- [ ] **C)** Mostrar únicamente los **días calendario restantes de esa licencia activa** (`COALESCE(fechaFin, fechaFinEstim) - hoy`, piso `0`), dejando el saldo del período solo en el Perfil del Docente.

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-01: Definición de "período vigente" y licencias que cruzan dos períodos

**Context:** El cálculo descuenta los días usados *"dentro del período vigente"*. Sin definir los límites temporales del período (año calendario vs. ciclo lectivo vs. vigencia de la designación) ni cómo imputar una licencia que empieza en un período y termina en el siguiente, el cálculo puede arrojar saldos incorrectos en cambios de año o fin de cuatrimestre.

**Options:**

- [ ] **A)** **Año calendario** (`1 de enero` al `31 de diciembre` del año en curso); si una licencia cruza de año, se prorratean únicamente los días que caen dentro del año vigente.
- [ ] **B)** **Año calendario** (`1 de enero` al `31 de diciembre`); cada licencia se imputa completa al período correspondiente a su `fechaInicio`.
- [x] **C)** **Ciclo lectivo** (`1 de abril` al `31 de marzo` del año siguiente, alineado con las designaciones de ejemplo en `init-atlas-db.sql`), prorrateando días si cruza el límite.
- [ ] **D)** **Vigencia de la designación activa** (`designacion_fecha_inicio` a `designacion_fecha_fin`).

- [ ] **Other:** ______

**Notes:**

---

### R2 — spec-01: Cálculo dinámico (on-the-fly) vs. tabla persistida de períodos/saldos

**Context:** Si el saldo solo depende de `Docente` (`fechaIngreso`, `antigPrevia`), `Cargo/Categoria` y las filas de `licencias`, calcularlo dinámicamente evita desincronizaciones al aprobar/rechazar/finalizar licencias. En cambio, si el negocio requiere asignación manual de períodos por admin, ajustes excepcionales o arrastre de días no usados entre años, hace falta una tabla persistida.

**Options:**

- [x] **A)** **Cálculo dinámico (on-the-fly)** en un servicio dedicado (`LicenciaSaldoService`) sin agregar tabla de saldos por docente; siempre refleja en tiempo real las licencias aprobadas/finalizadas y la antigüedad actual.
- [ ] **B)** **Tabla persistida** (`periodos_licencia_docente`: `docente_id`, `anio`, `dias_asignados`, `dias_usados`, `dias_restantes`), inicializada automáticamente al consultar o por job anual y actualizada transaccionalmente al aprobar/finalizar licencias.

- [ ] **Other:** ______

**Notes:**

---

### R3 — spec-01: Impacto en validaciones de solicitud (RF-12) y aprobación (RF-13)

**Context:** Actualmente `LicenciaService.solicitarLicencia` valida únicamente `cantidadDias <= motivo.diasCorresp` por solicitud individual. No está especificado si RF-14 debe además **bloquear** nuevas solicitudes o aprobaciones cuando `cantidadDias > diasRestantes`, o si RF-14 es únicamente de cálculo y visualización.

**Options:**

- [x] **A)** **Solo informativo/visualización en RF-14** (no agrega nuevos bloqueos en `POST /api/licencias/solicitar` ni `PUT /api/licencias/{id}/aprobar`, manteniendo la validación actual contra `motivo.diasCorresp`).
- [ ] **B)** **Bloquear en solicitud y aprobación**: rechazar con `400 Bad Request` / `409 Conflict` si `cantidadDias > diasRestantes` del período vigente (permitiendo saldo mínimo `0`).
- [ ] **C)** **Advertencia sin bloqueo**: permitir solicitar/aprobar pero incluir un flag/mensaje de alerta en la respuesta cuando se supera el saldo (y mostrar `diasRestantes` con piso `0` o valor negativo).

- [ ] **Other:** ______

**Notes:**

---

## Minor inconsistencies

---

### M1 — spec-02: Visibilidad para rol `AUDITOR` y columna en exportación (`GET /api/licencias/exportar`)

**Context:** El requerimiento menciona como actores a `Docente`, `Administrador Global` y `Administrador de Unidad`, pero los endpoints existentes `GET /api/licencias`, `GET /api/licencias/{id}` y `GET /api/licencias/exportar` también habilitan al rol `AUDITOR`. Además, `LicenciaListDTO` y la exportación Excel/PDF muestran `Días Usados` pero no `Días Restantes`.

**Options:**

- [x] **A)** Mantener acceso de lectura para `AUDITOR` en los endpoints de licencias y agregar `diasRestantes` tanto a `LicenciaListDTO` como a la exportación `GET /api/licencias/exportar`.
- [ ] **B)** Mantener acceso de lectura para `AUDITOR` y exponer `diasRestantes` solo en `LicenciaDetailDTO` (vista al ingresar a la licencia activa), sin alterar columnas de `LicenciaListDTO` ni la exportación.
- [ ] **C)** Restringir la visualización de días restantes exclusivamente a `DOCENTE`, `ADMIN_GLOBAL` y `ADMIN_UNIDAD` (ocultándolo para `AUDITOR`).

- [ ] **Other:** ______

**Notes:**

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec | Impact | Short description | Decision |
|----|------|--------|-------------------|----------|
| B1 | 01 | Blocker | Regla de asignación de días según categoría y/o antigüedad | **D** *(cupo por motivo en `motivos_licencias.motivo_l_dias_corresp`; actualizar `raw-requirement.md`)* |
| B2 | 01 | Blocker | Motivos y estados de licencia que descuentan del saldo | **Other** *(solo estado `APROBADA`, por motivo)* |
| B3 | 02 | Blocker | Significado de días restantes en vista Admin de licencia activa | **B** *(solo días restantes del saldo del período vigente del docente)* |
| R1 | 01 | Risk | Definición de período vigente y licencias que cruzan períodos | **C** *(ciclo lectivo 1 de abril – 31 de marzo, prorrateando días)* |
| R2 | 01 | Risk | Cálculo dinámico on-the-fly vs. tabla persistida de saldos | **A** *(cálculo dinámico en `LicenciaSaldoService`)* |
| R3 | 01 | Risk | Bloqueo o solo visualización en solicitud (RF-12) y aprobación (RF-13) | **A** *(solo informativo/visualización en RF-14)* |
| M1 | 02 | Minor | Visibilidad para `AUDITOR` y columna en `LicenciaListDTO` / exportación | **A** *(mantener `AUDITOR` y agregar `diasRestantes` a `LicenciaListDTO` y exportación)* |
