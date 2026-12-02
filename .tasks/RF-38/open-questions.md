# Open Questions Document — RF-38

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-01: Persistencia y actualización del campo `ultimoAcceso` ("último acceso al sistema")

**Context:** Actualmente la tabla `public.usuarios` y la entidad `Usuario.java` no poseen ninguna columna para registrar el último acceso al sistema, y `AuthService.authenticate(...)` no persiste fecha/hora de login. Si no se define cómo persistirlo y cuándo actualizarlo, no es posible cumplir con la columna `último acceso al sistema` de la salida.

**Options:**

- [x] **A)** **Columna `usuario_ultimo_acceso TIMESTAMP NULL` en `public.usuarios` (actualizada en login):** Agregar `LocalDateTime ultimoAcceso` en `Usuario`, actualizar `init-atlas-db.sql` + script `ALTER TABLE`, y setear `LocalDateTime.now()` en `AuthService.authenticate(...)` al autenticar con éxito. Usuarios que nunca iniciaron sesión devuelven `null`.
- [ ] **B)** **Igual que A, actualizando también en renovación de token (`renewToken`):** Actualizar `usuario_ultimo_acceso` tanto en `AuthService.authenticate(...)` como en `AuthService.renewToken(...)`.
- [ ] **C)** **Tabla separada `usuario_accesos`:** Crear una tabla de auditoría de inicios de sesión y consultar `MAX(fecha_hora)` por usuario.

- [ ] **Other:** ______

**Notes:**

---

### B2 — spec-02: Resolución de "nombre de cargo" para usuarios `Docente` (y formato en roles administrativos)

**Context:** Los roles `AdminGlobal`, `AdminUnidad` y `Auditor` poseen un único campo enum `cargoNombre` con etiqueta legible (ej. `"Dirección de Personal"`, `"Director"`, `"Decano"`). En cambio, `Docente` no tiene una columna `cargo_nombre`: un docente puede tener `0`, `1` o múltiples `Designacion` → `Cargo` (con `Categoria`, `Dedicacion`, `Caracter`). En `UsuarioController.toUsuarioListDTO` actual, `cargo` queda `null` para docentes. Debe definirse qué mostrar en `nombre de cargo`.

**Options:**

- [x] **A)** **Etiqueta legible para admins/auditores y categoría(s) de cargos activos para docentes:** Para `AdminGlobal`/`AdminUnidad`/`Auditor` devolver `cargoNombre.getLabel()` (ej. `"Director"`). Para `Docente`, concatenar las categorías de sus cargos vigentes (ej. `"Titular, Adjunto"`), o el último cargo histórico si está dado de baja, o `null` si no posee cargos.
- [ ] **B)** **Etiqueta legible para admins/auditores y `"Categoría (Dedicación)"` para docentes:** Igual que A, pero detallando categoría y dedicación (ej. `"Titular (Exclusiva)"`).
- [ ] **C)** **Solo cargos administrativos (`null` o `"-"` para docentes):** Replicar el comportamiento actual de `UsuarioListDTO`, mostrando `cargoNombre.getLabel()` únicamente para `AdminGlobal`, `AdminUnidad` y `Auditor`, y `null` para `Docente`.

- [ ] **Other:** ______

**Notes:**

---

### B3 — spec-02: Criterio de pertenencia a unidad para `Administrador de Unidad`

**Context:** La condición indica: *"Si es Administrador de Unidad, sólo podrá visualizar los usuarios de su propia unidad"*. `AdminUnidad` tiene una FK directa `admin_de_unidad.unidad_id`, pero `Docente` solo se vincula a unidades a través de `designaciones` → `cargos.unidad_id`. Además, un docente dado de baja o recién creado podría no tener cargos activos. Debe definirse exactamente qué usuarios ve un `ADMIN_UNIDAD`.

**Options:**

- [x] **A)** **Admins de su unidad + Docentes con al menos un cargo (vigente o histórico) en su unidad:** Incluye `AdminUnidad` con `unidad_id = suUnidadId` y `Docente` que posean al menos una `Designacion` con `Cargo` en `suUnidadId` (sin filtrar por estado del cargo, para incluir docentes dados de baja). Excluye `AdminGlobal`, `Auditor` y docentes sin cargos en esa unidad.
- [ ] **B)** **Solo Docentes con al menos un cargo (vigente o histórico) en su unidad:** Excluye a otros `AdminUnidad` (incluso de la misma unidad) y a roles globales.
- [ ] **C)** **Igual que A, incluyendo docentes sin cargo creados por un admin de esa unidad:** Requiere además resolver unidad vía historial de `cambios` (`ALTA` en `docentes`) para docentes sin cargos asignados.

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-02: Regla de derivación y valores del campo `estado`

**Context:** El requerimiento especifica tres estados posibles: *"activos"*, *"de licencia" (solo docentes)*, o *"dados de baja"*. En la BD existen `usuarios.usuario_activo` (boolean), `docentes.docente_estado` (`'Activo'`, `'Inactivo'`, `'Licencia'`) y la tabla `licencias` (consultada dinámicamente por fecha vigente en `DocenteRepository.findActiveDocentes`). Si no se fija la precedencia y el formato de salida, puede haber inconsistencias entre pantallas.

**Options:**

- [x] **A)** **Precedencia estricta con etiquetas legibles (`"Dado de baja"`, `"De licencia"`, `"Activo"`):**
  1. Si `usuario.activo == false` → `"Dado de baja"`
  2. Si es `Docente` y tiene una licencia vigente hoy (o `docente.estado == 'Licencia'`) → `"De licencia"`
  3. En caso contrario → `"Activo"`.
- [ ] **B)** **Misma precedencia que A, pero retornando enum canónico (`ACTIVO`, `DE_LICENCIA`, `DADO_DE_BAJA`):** El frontend mapea las etiquetas visibles.
- [ ] **C)** **Usar `docente.estado` directamente sin consultar `licencias`:** Si `usuario.activo == false` → `"Dado de baja"`; si es docente y `docente.estado` es `"Licencia"` → `"De licencia"`; si es `"Inactivo"` → `"Inactivo"`; si no → `"Activo"`.

- [ ] **Other:** ______

**Notes:**

---

### R2 — spec-02: Estrategia de endpoint (nuevo endpoint vs evolución de `GET /api/usuarios`)

**Context:** Ya existe `GET /api/usuarios` en `UsuarioController`, utilizado por la gestión de usuarios (admite `AUDITOR`, devuelve `UsuarioListDTO` sin `fechaCreacion` ni `ultimoAcceso`, sin orden cronológico por defecto ni aislamiento por unidad). Modificarlo directamente podría romper el contrato o permisos de Gestión de Usuarios.

**Options:**

- [x] **A)** **Crear endpoint dedicado `GET /api/usuarios/historial`:** Nuevo DTO `UsuarioHistorialDTO`, orden cronológico descendente por defecto, cálculo de estado/cargo y RBAC estricto según RF-38, manteniendo `GET /api/usuarios` intacto.
- [ ] **B)** **Evolucionar `GET /api/usuarios` directamente:** Agregar `fechaCreacion`, `ultimoAcceso`, estado derivado, orden cronológico descendente y aislamiento por unidad al endpoint existente.

- [ ] **Other:** ______

**Notes:**

---

## Minor inconsistencies

---

### M1 — spec-02: Acceso del rol `Auditor` y precisión de `usuario_fecha_creacion`

**Context:** En RF-38 solo se listan `Administrador Global` y `Administrador de Unidad` como actores (a diferencia de RF-39 donde `Auditor` tiene acceso global). Además, `usuario_fecha_creacion` es `DATE` (`LocalDate`, sin hora), por lo que usuarios creados el mismo día requieren un criterio de desempate cronológico.

**Options:**

- [ ] **A)** **Restringir estrictamente a `ADMIN_GLOBAL` y `ADMIN_UNIDAD` (`Auditor` recibe `403`), y mantener `fechaCreacion` como `DATE` con desempate `usuario_id DESC`.**
- [x] **B)** **Permitir también a `AUDITOR` (acceso global de solo lectura, consistente con RF-39), y mantener `fechaCreacion` como `DATE` con desempate `usuario_id DESC`.**
- [ ] **C)** **Restringir a `ADMIN_GLOBAL` y `ADMIN_UNIDAD`, y migrar `usuario_fecha_creacion` a `TIMESTAMP` (`LocalDateTime`).**

- [ ] **Other:** ______

**Notes:**

---

### M2 — spec-02: Paginación, filtros opcionales y exportación

**Context:** El requerimiento pide un *"listado cronológico (por defecto, del más reciente al más antiguo)"* sin detallar paginación, filtros ni exportación. En el resto del proyecto (`GET /api/cambios`, `GET /api/usuarios`), los listados son paginados y cuentan con endpoint `/exportar`.

**Options:**

- [x] **A)** **Paginado (`Page<UsuarioHistorialDTO>`, default `page=0`, `size=20`) + filtros opcionales (`search`, `rol`, `estado`, `unidadId`) + endpoint `GET /api/usuarios/historial/exportar`.**
- [ ] **B)** **Solo paginado (`Page<UsuarioHistorialDTO>`, default `page=0`, `size=20`) con filtros opcionales (`search`, `rol`, `estado`), sin exportación por ahora.**
- [ ] **C)** **Listado completo sin paginación (`List<UsuarioHistorialDTO>`), sin filtros.**

- [ ] **Other:** ______

**Notes:**

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec | Impact | Short description | Decision |
|---|---|---|---|---|
| B1 | 01 | Blocker | Persistencia y actualización de `ultimoAcceso` | **Opción A:** Columna `usuario_ultimo_acceso TIMESTAMP NULL` en `public.usuarios` (`LocalDateTime ultimoAcceso`), actualizada en `AuthService.authenticate(...)` al autenticar con éxito. |
| B2 | 02 | Blocker | Resolución de `nombre de cargo` para `Docente` y roles administrativos | **Opción A:** Etiqueta legible (`cargoNombre.getLabel()`) para `AdminGlobal`/`AdminUnidad`/`Auditor`; para `Docente`, concatenación de categorías de cargos vigentes (o último cargo histórico si está dado de baja, o `null` si no posee). |
| B3 | 02 | Blocker | Criterio de pertenencia a unidad para `ADMIN_UNIDAD` | **Opción A:** Incluye `AdminUnidad` con `unidad_id = suUnidadId` y `Docente` con al menos una `Designacion` → `Cargo` (vigente o histórico) en `suUnidadId`. Excluye `AdminGlobal`, `Auditor` y docentes sin cargos en esa unidad. |
| R1 | 02 | Risk | Regla de derivación y valores del campo `estado` | **Opción A:** Precedencia estricta con etiquetas legibles: `activo == false` → `"Dado de baja"`, `Docente` con licencia vigente hoy (o `docente.estado == 'Licencia'`) → `"De licencia"`, resto → `"Activo"`. |
| R2 | 02 | Risk | Endpoint dedicado `/api/usuarios/historial` vs evolucionar `/api/usuarios` | **Opción A:** Endpoint dedicado `GET /api/usuarios/historial` con `UsuarioHistorialDTO`, manteniendo `GET /api/usuarios` intacto. |
| M1 | 02 | Minor | Acceso del rol `Auditor` y precisión de `fechaCreacion` | **Opción B:** Permitir también a `AUDITOR` acceso global de solo lectura (consistente con RF-39) y mantener `fechaCreacion` como `DATE` con desempate `usuario_id DESC`. |
| M2 | 02 | Minor | Paginación, filtros opcionales y exportación | **Opción A:** Paginado (`Page<UsuarioHistorialDTO>`, default `page=0`, `size=20`) + filtros opcionales (`search`, `rol`, `estado`, `unidadId`) + endpoint `GET /api/usuarios/historial/exportar`. |
