# Open Questions Document — RF-40

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-01: Estrategia de persistencia para el historial de trámites

**Context:** Actualmente los trámites están repartidos en tablas separadas (`designaciones`, `licencias`, `subrogancias`, `renuncias`), ninguna almacena `usuario_responsable_id`, solo `designaciones` tiene columna `estado`, y además el requerimiento incluye *"modificación de datos"* como tipo de trámite.

**Options:**

- [x] **A)** **Tabla dedicada `tramites` (Recomendada):** Crear una entidad/tabla `tramites` (`tramite_id`, `tipo_tramite`, `fecha_hora`, `estado`, `docente_id`, `unidad_id`, `usuario_responsable_id`, `entidad_referencia_id`, `nro_resolucion`, `descripcion`) que registre cada evento de trámite desde los servicios de dominio.
- [ ] **B)** **Consulta agregada (Vista/UNION) sobre tablas existentes + `cambios`:** Agregar `usuario_responsable_id` y `estado` a `designaciones`, `licencias`, `subrogancias` y `renuncias`, y unificar mediante una vista SQL o consulta agregada con `cambios`.
- [ ] **C)** **Reutilizar la tabla `cambios` (RF-39):** Agregar columna `estado` a `cambios` y filtrar un subconjunto de registros como "trámites".

- [ ] **Other:** ______

**Notes:**

---

### B2 — spec-01 / spec-02: Catálogo cerrado de tipos de trámite (`TipoTramite`)

**Context:** El requerimiento menciona *"tipo de trámite (licencia, designación, subrogación, modificación de datos, etc)"*. Es necesario cerrar el enum `TipoTramite` para el contrato REST y la instrumentación de servicios.

**Options:**

- [x] **A)** **Catálogo completo del ciclo de vida docente (Recomendada):** `DESIGNACION`, `REDESIGNACION`, `LICENCIA`, `SUBROGACION`, `RENUNCIA`, `MODIFICACION_DATOS`, `ALTA_DOCENTE`, `BAJA_DOCENTE`, `ASIGNACION_FUNCIONES`.
- [ ] **B)** **Catálogo base (MVP):** `DESIGNACION`, `LICENCIA`, `SUBROGACION`, `RENUNCIA`, `MODIFICACION_DATOS`.

- [ ] **Other:** ______

**Notes:**

---

### B3 — spec-01 / spec-02: Modelo de estados de trámite (`EstadoTramite`)

**Context:** La salida requiere mostrar el **estado** de cada trámite. Actualmente `Designacion` usa strings libres (`designacion_estado_actual`), mientras que `Licencia`, `Subrogancia`, `Renuncia` y `Modificación de datos` no poseen estado explícito.

**Options:**

- [x] **A)** **Enum normalizado `EstadoTramite` (Recomendada):** `REGISTRADO`, `VIGENTE`, `FINALIZADO`, `ANULADO` (con actualización cuando cambia el ciclo de vida, ej. vencimiento de licencia/designación o baja).
- [ ] **B)** **String libre heredado de cada entidad:** Guardar el estado textual de cada módulo (ej. `"Activa"`, `"Finalizada"`, `"Aplicado"` para modificación de datos).

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-02: Visibilidad de trámites para `AUDITOR`

**Context:** El requerimiento especifica que `ADMIN_UNIDAD` solo ve docentes de su propia unidad, pero no detalla si `AUDITOR` tiene visibilidad global o restringida por unidad. En `RF-39` (B2) se definió que `AUDITOR` tiene visibilidad global igual que `ADMIN_GLOBAL`.

**Options:**

- [x] **A)** **Visibilidad global para `AUDITOR` (Recomendada — consistente con RF-39):** `ADMIN_GLOBAL` y `AUDITOR` consultan trámites de todas las unidades; `ADMIN_UNIDAD` solo de su propia unidad (`unidad_id = suUnidadId`).
- [ ] **B)** **Visibilidad acotada por unidad para `AUDITOR`:** Tanto `ADMIN_UNIDAD` como `AUDITOR` solo ven trámites de su propia unidad.

- [ ] **Other:** ______

**Notes:**

---

### R2 — spec-02: Comportamiento cuando no existen trámites coincidentes

**Context:** En **Condición** se indica *"Debe existir al menos un trámite registrado para el docente consultado"*, mientras que en **Salida** dice *"Si no hay coincidencias, se muestra un mensaje indicandolo"*.

**Options:**

- [x] **A)** **Lista vacía estándar (`200 OK`) (Recomendada — consistente con RF-39):** Retornar `200 OK` con `content: []` y `totalElements: 0` para que el frontend muestre el mensaje de sin coincidencias.
- [ ] **B)** **Error `404 Not Found`:** Retornar `404` cuando no existan trámites para los filtros aplicados.

- [ ] **Other:** ______

**Notes:**

---

## Minor inconsistencies

---

### M1 — spec-02: Terminología de roles y alcance (`Administrador Departamental` / `departamento`)

**Context:** En **Actor** dice `Administrador de Unidad`, pero en **Condición** dice *"El Administrador Departamental solo puede consultar trámites de docentes de su propio departamento"*. En `atlas-backend` el rol es `ADMIN_UNIDAD` y la entidad es `Unidad`.

**Options:**

- [x] **A)** **Estandarizar a `ADMIN_UNIDAD` y `Unidad` (Recomendada):** Aplicar el filtro por `unidadId` del `AdminUnidad` autenticado, alineado al resto del sistema.
- [ ] **B)** **Filtrar específicamente por `TipoUnidad = Departamento`:** Restringir la regla solo a unidades de tipo departamento.

- [ ] **Other:** ______

**Notes:**

---

### M2 — spec-02: Paginación y ordenamiento en `GET /api/tramites`

**Context:** El requerimiento pide un *"Listado cronológico"* sin especificar dirección ni paginación.

**Options:**

- [x] **A)** **Paginado y descendente (Recomendada — consistente con RF-39):** `Page<TramiteResponseDTO>` con `page=0`, `size=20`, ordenado por `fechaHora DESC, id DESC`.
- [ ] **B)** **Listado completo sin paginación:** `List<TramiteResponseDTO>` ordenado por `fechaHora DESC`.

- [ ] **Other:** ______

**Notes:**

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec | Impact | Short description | Decision |
|---|---|---|---|---|
| B1 | 01 | Blocker | Estrategia de persistencia para trámites | **Opción A:** Tabla dedicada `tramites` con registro desde los servicios de dominio. |
| B2 | 01, 02 | Blocker | Catálogo de `TipoTramite` | **Opción A:** Catálogo completo (`DESIGNACION`, `REDESIGNACION`, `LICENCIA`, `SUBROGACION`, `RENUNCIA`, `MODIFICACION_DATOS`, `ALTA_DOCENTE`, `BAJA_DOCENTE`, `ASIGNACION_FUNCIONES`). |
| B3 | 01, 02 | Blocker | Modelo de `EstadoTramite` | **Opción A:** Enum normalizado (`REGISTRADO`, `VIGENTE`, `FINALIZADO`, `ANULADO`). |
| R1 | 02 | Risk | Visibilidad de trámites para `AUDITOR` | **Opción A:** Visibilidad global para `AUDITOR` (igual que `ADMIN_GLOBAL`); `ADMIN_UNIDAD` restringido a su unidad. |
| R2 | 02 | Risk | Comportamiento cuando no hay resultados | **Opción A:** Retornar `200 OK` con página vacía (`content: []`, `totalElements: 0`). |
| M1 | 02 | Minor | Terminología `ADMIN_UNIDAD` / `Unidad` | **Opción A:** Estandarizado a `ADMIN_UNIDAD` y `Unidad` (corregido en `raw-requirement.md`). |
| M2 | 02 | Minor | Paginación y ordenamiento | **Opción A:** Paginado (`Page<TramiteResponseDTO>`, default `page=0`, `size=20`, ordenado `fechaHora DESC, id DESC`). |
