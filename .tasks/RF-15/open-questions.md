# Open Questions Document — RF-15

Document for resolving blockers, risks, and inconsistencies detected across specs.
Simply mark the chosen option with `[x]` (or fill in `Other:`).
The agent will automatically fill in the final Summary table and update the corresponding spec files.

---

## Blockers — must be resolved before implementation

---

### B1 — spec-01: Manejo de `renuncia_nro_resolucion` (`NOT NULL` en DB, ausente en el requerimiento original)

**Context:** En `init-atlas-db.sql` y `Renuncia.java`, `renuncia_nro_resolucion` es `VARCHAR(20) NOT NULL`, pero `raw-requirement.md` no menciona un número de resolución entre los campos de entrada. Sin definir cómo se completa, la persistencia fallará si el frontend no envía este campo.

**Options:**

- [x] **A)** Hacer `nroResolucion` un campo **obligatorio** (`@NotBlank`, máx. 20 caracteres) en `POST /api/renuncias`, ingresado por el administrador.
- [ ] **B)** Hacer `nroResolucion` **opcional** (máx. 20 caracteres) en `POST /api/renuncias`; si llega vacío, el backend lo autogenera con un código institucional único (ej. `REN-<ID>/<AÑO>`, consistente con RF-13 `B1-B`).
- [ ] **C)** Autogenerar siempre `nroResolucion` (`REN-<ID>/<AÑO>`) en el backend, sin ingreso manual del administrador.

- [ ] **Other:** ______

**Notes:**

---

### B2 — spec-01: Comportamiento cuando `fechaEfectiva` es una fecha futura

**Context:** Un administrador puede registrar una renuncia con anticipación (`fechaEfectiva > LocalDate.now()`). Si los cambios de estado se aplican de inmediato, el docente y su designación figurarán inactivos antes de su último día efectivo de trabajo; si se difieren, se requiere un job programado (scheduler).

**Options:**

- [ ] **A)** Aplicar las transiciones de estado (`Designacion`, `Cargo`, `Docente`) **inmediatamente** al registrar la renuncia, sin importar si `fechaEfectiva` es futura.
- [ ] **B)** Aplicar los cambios **inmediatamente solo si `fechaEfectiva <= hoy`**; si `fechaEfectiva > hoy`, mantener el estado actual y ejecutar un scheduler diario (similar a `LicenciaExpirationService` en RF-13 `B2-B`) para aplicar la baja automáticamente al llegar `fechaEfectiva`.
- [ ] **C)** No permitir fechas futuras (`fechaEfectiva` debe ser `<= hoy`, rechazando con `400 Bad Request` en caso contrario).

- [x] **Other:** Según me informaron, la manera de registrar la renuncia: Puede haber un parte de novedades donde se graba y se le pone un número que corresponde a ese parte. Una vez que se pueda hacer efectiva la resolución, a la renuncia se le cambia el número de parte, y pasa al número de resolución. Y la renuncia se hace efectiva cuando lo determine la resolución.

**Notes:**

---

### B3 — spec-01: Valor de estado destino para `Designacion.designacionEstadoActual`

**Context:** `Designacion.designacionEstadoActual` es una columna `VARCHAR(40)` de texto libre. Utilizar un valor inconsistente romperá las consultas del dashboard, los filtros de designaciones activas y las alertas de vencimientos (RF-36/RF-37).

**Options:**

- [ ] **A)** Establecer `designacionEstadoActual = "Renunciada"` para todos los motivos de renuncia.
- [ ] **B)** Establecer `designacionEstadoActual = "Finalizada"` (reutilizando el estado estándar de designación finalizada).
- [ ] **C)** Establecer `designacionEstadoActual = "Baja"`.
- [x] **D)** Diferenciar según el motivo: `"Renunciada"` para renuncia explícita/jubilación y `"Baja"` para falta de financiamiento o sanción.

- [ ] **Other:** ______

**Notes:**

---

### B4 — spec-01: Impacto en `Docente.estado` al registrar una renuncia

**Context:** Un docente puede poseer múltiples designaciones activas en simultáneo. Pasar `Docente.estado = "Inactivo"` incondicionalmente desactivaría erróneamente a un docente que aún mantiene otras designaciones activas, mientras que no actualizarlo nunca dejaría `"Activo"` a un docente sin designaciones vigentes.

**Options:**

- [x] **A)** Transicionar `Docente.estado` a `"Inactivo"` **únicamente si** el docente no posee otras designaciones activas restantes.
- [ ] **B)** Transicionar siempre `Docente.estado` a `"Inactivo"` al registrar una renuncia.
- [ ] **C)** No modificar `Docente.estado` automáticamente (se gestiona por separado vía RF-35).

- [ ] **Other:** ______

**Notes:**

---

## Risks — may cause rework if not resolved

---

### R1 — spec-01: Impacto sobre el/los `Cargo`(s) vinculados a la designación renunciada

**Context:** En `Cargo.java`, cada cargo referencia a una `Designacion` (`designacion_id`) y tiene `cargo_estado` (`"Libre"`, `"Ocupado"`, etc.). Si se asigna `cargo.designacion = null`, el cargo queda liberado para nuevas designaciones, pero las consultas históricas que hagan join `Cargo -> Designacion` perderán el vínculo con la designación renunciada.

**Options:**

- [x] **A)** Establecer `cargo.estado = "Libre"` y `cargo.designacion = null` para que el cargo quede disponible de inmediato para nuevas designaciones.
- [ ] **B)** Establecer `cargo.estado = "Libre"` manteniendo `cargo.designacion` poblado para trazabilidad histórica.
- [ ] **C)** Dejar `Cargo` sin cambios (se gestiona manualmente en el módulo de cargos).

- [ ] **Other:** ______

**Notes:**

---

### R2 — spec-02: Estrategia de generación de documentación imprimible

**Context:** `raw-requirement.md` solicita *"generando la documentación adecuada, vinculándola al docente, y dando la posibilidad de imprimir dicha documentación"*. En RF-09, RF-13 y RF-37 el equipo definió devolver un DTO enriquecido en JSON para que el frontend renderice e imprima el comprobante, evitando duplicar plantillas PDF en el backend.

**Options:**

- [x] **A)** Devolver un DTO enriquecido en `POST /api/renuncias` y `GET /api/renuncias/{id}` para renderizado e impresión desde el frontend (consistente con RF-09 / RF-13 / RF-37).
- [ ] **B)** Exponer un endpoint de PDF binario en el backend (`GET /api/renuncias/{id}/pdf`) generado con OpenPDF.
- [ ] **C)** Implementar ambos (DTO enriquecido + endpoint PDF en backend).

- [ ] **Other:** ______

**Notes:**

---

## Minor inconsistencies

---

### M1 — spec-01: Manejo de licencias (`Licencia`) activas o aprobadas en la designación renunciada

**Context:** Un docente podría renunciar mientras tiene una licencia activa o aprobada a futuro sobre la misma designación. Dejar esa licencia vigente podría provocar transiciones de estado contradictorias cuando se ejecute `LicenciaExpirationService`.

**Options:**

- [x] **A)** Marcar automáticamente las licencias activas/aprobadas de esa designación como `FINALIZADA` (con `fechaFin = fechaEfectiva`).
- [ ] **B)** Rechazar la renuncia con `400 Bad Request` si la designación posee una licencia activa.
- [ ] **C)** Permitir la renuncia sin modificar las licencias existentes.

- [ ] **Other:** ______

**Notes:**

---

## Summary (Only for Agent, do not edit this table manually)

| ID | Spec  | Impact  | Short description                                                       | Decision |
|----|-------|---------|-------------------------------------------------------------------------|----------|
| B1 | 01    | Blocker | `renuncia_nro_resolucion` obligatorio vs opcional/autogenerado          | **A** — Obligatorio (`@NotBlank`, máx. 20 chars) ingresado por el admin |
| B2 | 01    | Blocker | Transición inmediata vs diferida para `fechaEfectiva` futura            | **Other** — Registro inicial con n° de parte de novedades (`PARTE_NOVEDADES`) o resolución; actualización a n° de resolución vía `PATCH /api/renuncias/{id}/resolucion`; efectiva en `fechaEfectiva` (inmediata si `<= hoy` o scheduler diario si `> hoy`) |
| B3 | 01    | Blocker | Valor destino de `Designacion.designacionEstadoActual`                  | **D** — `"Renunciada"` (renuncia explícita/jubilación) vs `"Baja"` (falta de financiamiento/sanción) |
| B4 | 01    | Blocker | Actualización condicional vs incondicional de `Docente.estado`          | **A** — `"Inactivo"` únicamente si no posee otras designaciones activas |
| R1 | 01    | Risk    | Liberación de `Cargo` (`estado = "Libre"`, `designacion = null`)        | **A** — `cargo.estado = "Libre"` y `cargo.designacion = null` |
| R2 | 02    | Risk    | DTO enriquecido (impresión en frontend) vs generación PDF en backend    | **A** — DTO enriquecido en `POST /api/renuncias` y `GET /api/renuncias/{id}` (impresión en frontend) |
| M1 | 01    | Minor   | Manejo de `Licencia` activa/aprobada sobre la designación renunciada    | **A** — Marcar licencias activas/aprobadas como `FINALIZADA` (`fechaFin = fechaEfectiva`) |
