# Open Questions Document — RF-41

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-01 / spec-02: Canal de envío y persistencia de la alerta de corrección

**Context:** Actualmente `atlas-backend` solo dispone de `EmailService` (envío asíncrono vía `JavaMailSender`, usado p. ej. en `LicenciaService.notificarAdministradores`) y **no existe** una tabla ni bandeja de notificaciones in-app en `init-atlas-db.sql`. El requerimiento indica *"Se envía un mensaje de alerta a sus administradores de unidad correspondientes y a los administradores globales para su pronta corrección"*.

**Options:**

- [x] **A)** **Híbrido — Persistencia en BD (`alertas_correccion`) + envío de email vía `EmailService` (Recomendada):** Persistir cada notificación en una tabla `alertas_correccion` (con estado `PENDIENTE` / `RESUELTA` / `DESCARTADA` para bandeja de gestión in-app en `spec-02`) y además despachar un correo electrónico asíncrono a cada administrador destinatario.
- [ ] **B)** **Solo envío de email vía `EmailService` (MVP sin persistencia):** Validar el reporte y enviar el correo de alerta a los administradores correspondientes sin crear tabla nueva ni endpoints de consulta (`spec-02` quedaría fuera de alcance).
- [ ] **C)** **Solo notificación in-app persistida en BD (sin email):** Guardar la alerta en `alertas_correccion` para consulta desde el panel de administradores sin enviar correos electrónicos.

- [ ] **Other:** ______

**Notes:**

---

### B2 — spec-01: Catálogo cerrado de campos válidos reportables (`CampoDocente`)

**Context:** La condición exige *"Debe seleccionarse un campo válido existente para poder notificar el error"*. En `DocenteDetailsDTO`, el perfil del docente expone tanto **datos personales** (`PersonalData`: `nombre`, `apellido`, `tipoDni`, `dni`, `cuil`, `legajo`, `emailInstitucional`, `correo`, `fechaIngreso`, `domicilio`, `antigPrevia`, `telefonos`, `estado`) como **secciones relacionadas** (`designacionesYCargos`, `actividadesActuales`, `licenciasActuales`, `documentacionAdjunta`). Es necesario cerrar el catálogo de valores aceptados.

**Options:**

- [x] **A)** **Catálogo completo: Datos Personales + Secciones Académicas con referencia opcional (Recomendada):** Enum cerrado `CampoDocente` con todos los campos de `PersonalData` (`NOMBRE`, `APELLIDO`, `TIPO_DNI`, `DNI`, `CUIL`, `LEGAJO`, `EMAIL_INSTITUCIONAL`, `CORREO`, `FECHA_INGRESO`, `DOMICILIO`, `ANTIG_PREVIA`, `TELEFONOS`, `ESTADO`) más entradas de secciones relacionadas (`DESIGNACION`, `CARGO`, `FUNCION`, `LICENCIA`, `DOCUMENTACION`) aceptando un `referenciaId` opcional para identificar el registro específico.
- [ ] **B)** **Solo datos personales del docente (`PersonalData`):** Restringir el enum únicamente a los atributos directos del docente (`NOMBRE`, `APELLIDO`, `TIPO_DNI`, `DNI`, `CUIL`, `LEGAJO`, `EMAIL_INSTITUCIONAL`, `CORREO`, `FECHA_INGRESO`, `DOMICILIO`, `ANTIG_PREVIA`, `TELEFONOS`, `ESTADO`).
- [ ] **C)** **Validación dinámica por nombre de propiedad de `DocenteDetailsDTO`:** Aceptar el nombre textual del campo exactamente como aparece en el DTO.

- [ ] **Other:** ______

**Notes:**

---

### B3 — spec-01: Resolución de "administradores de unidad correspondientes" para docentes con 0, 1 o múltiples unidades

**Context:** En `atlas-backend`, `Docente` no posee una columna directa `unidad_id`; su pertenencia a una `Unidad` se deriva de sus `Designacion` -> `Cargo` -> `Unidad`. Un docente puede tener cargos en **múltiples unidades** o **ninguna unidad** (ej. docente recién dado de alta sin designaciones). Además, a diferencia de `LicenciaService` (que usa `AdminGlobal` solo como fallback), RF-41 indica notificar a **administradores de unidad correspondientes y administradores globales**.

**Options:**

- [x] **A)** **Unión de todos los `AdminUnidad` activos de todas las unidades donde el docente tenga cargos + todos los `AdminGlobal` activos (Recomendada):** Resolver el conjunto único de `Unidad` a partir de todos los `Cargo` del docente, notificar a sus `AdminUnidad` activos y siempre sumar a todos los `AdminGlobal` activos (sin correos duplicados). Si el docente aún no tiene cargos/unidad, notificar igualmente a todos los `AdminGlobal` activos.
- [ ] **B)** **Solo `AdminUnidad` de cargos con designación vigente/activa + todos los `AdminGlobal` activos:** Excluir unidades de designaciones finalizadas o dadas de baja; si no tiene designaciones vigentes, notificar solo a `AdminGlobal` activos.
- [ ] **C)** **Solo la primera unidad (`cargos.get(0).getUnidad()`) + todos los `AdminGlobal` activos:** Seguir la misma heurística de `DocenteService.getTeacherProfile`.

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-01: Alcance del rol `AUDITOR` ("cualquier docente dentro de su alcance")

**Context:** En **Condición** se indica *"Si es Auditor, puede notificar sobre cualquier docente dentro de su alcance"*. En el modelo de dominio actual (`Auditor.java`), el auditor no está vinculado a ninguna `Unidad`, y en `RF-05`, `RF-39` y `RF-40` se definió que `AUDITOR` tiene **visibilidad global** sobre todos los docentes.

**Options:**

- [x] **A)** **Alcance global para `AUDITOR` (Recomendada — consistente con el modelo actual y RF-05/RF-39/RF-40):** Cualquier `AUDITOR` activo puede notificar errores sobre cualquier `Docente` existente.
- [ ] **B)** **Acotar `AUDITOR` por unidad:** Requeriría extender la entidad `Auditor` y la tabla `auditores` para asociar unidades (fuera del alcance de RF-41).

- [ ] **Other:** ______

**Notes:**

---

### R2 — spec-01: Comentario/descripción del error y captura del valor actual

**Context:** El requerimiento solo exige indicar *"cuál dato es el erróneo"*, pero en la práctica los administradores necesitan contexto (p. ej. cuál es el valor correcto o qué inconsistencia se detectó) para aplicar la corrección sin idas y vueltas.

**Options:**

- [x] **A)** **Campo `descripcion` opcional (máx. 500 caracteres) + captura automática del valor actual del campo (Recomendada):** El `campo` es obligatorio; `descripcion` es opcional para aportar detalles o valor sugerido, y el backend adjunta automáticamente el valor actual registrado del campo en el reporte y en el email.
- [ ] **B)** **Campo `descripcion` obligatorio:** Exigir siempre una breve explicación textual además del campo seleccionado.
- [ ] **C)** **Sin comentario:** Enviar únicamente el `campo` erróneo y los datos identificatorios del docente.

- [ ] **Other:** ______

**Notes:**

---

### R3 — spec-01: Prevención de notificaciones duplicadas sobre el mismo campo

**Context:** Un docente o auditor podría presionar el botón de notificación varias veces seguidas para el mismo campo del mismo docente, generando alertas y correos repetidos.

**Options:**

- [x] **A)** **Rechazar duplicados mientras exista una alerta `PENDIENTE` para el mismo `(docenteId, campo)` (Recomendada si B1 = A o C):** Retornar `409 Conflict` informando que ya existe una notificación de corrección pendiente para ese campo.
- [ ] **B)** **Permitir múltiples envíos sin bloqueo en backend:** Cada solicitud genera una nueva alerta/correo (delegando prevención de doble clic al frontend).

- [ ] **Other:** ______

**Notes:**

---

## Minor inconsistencies

---

### M1 — spec-01: Typo en `raw-requirement.md` y validación explícita de usuario activo

**Context:** En **Salida** figura `"LSe envía un mensaje de alerta..."` (typo menor). Por otro lado, la condición exige *"El usuario debe estar autenticado y activo"*: aunque `CustomUserDetailsService` verifica `usuario.getActivo()`, conviene reforzar la validación explícita de `Boolean.TRUE.equals(caller.getActivo())` en el servicio para cubrir tokens aún no expirados o llamadas directas.

**Options:**

- [x] **A)** **Validar explícitamente `caller.getActivo()` en el servicio (retornar `403 Forbidden` si está inactivo) y corregir el typo en `raw-requirement.md` (Recomendada).**
- [ ] **B)** **Delegar el chequeo de usuario activo únicamente al filtro JWT / Spring Security.**

- [ ] **Other:** ______

**Notes:**

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec | Impact | Short description | Decision |
|---|---|---|---|---|
| B1 | 01, 02 | Blocker | Canal de envío y persistencia de la alerta | **Opción A:** Híbrido — persistencia en tabla `alertas_correccion` + envío de email asíncrono vía `EmailService`. |
| B2 | 01 | Blocker | Catálogo de campos válidos (`CampoDocente`) | **Opción A:** Catálogo completo (`PersonalData` + secciones académicas `DESIGNACION`, `CARGO`, `FUNCION`, `LICENCIA`, `DOCUMENTACION` con `referenciaId` opcional). |
| B3 | 01 | Blocker | Resolución de `AdminUnidad` + `AdminGlobal` destinatarios | **Opción A:** Unión deduplicada de todos los `AdminUnidad` activos de todas las unidades donde el docente tenga cargos + todos los `AdminGlobal` activos. |
| R1 | 01 | Risk | Alcance del rol `AUDITOR` | **Opción A:** Alcance global para `AUDITOR` (puede reportar sobre cualquier `Docente` existente). |
| R2 | 01 | Risk | Comentario opcional y valor actual del campo | **Opción A:** `descripcion` opcional (máx. 500 caracteres) + captura automática del valor actual del campo. |
| R3 | 01 | Risk | Prevención de alertas duplicadas por campo | **Opción A:** Bloquear duplicados con `409 Conflict` mientras exista una alerta `PENDIENTE` para `(docenteId, campo)`. |
| M1 | 01 | Minor | Validación explícita de usuario activo y typo en `raw-requirement.md` | **Opción A:** Validar explícitamente `caller.getActivo()` en el servicio (`403 Forbidden` si inactivo); typo corregido en `raw-requirement.md`. |
