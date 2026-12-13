# RF-14 — specification index: Mantener la cantidad de días restantes de licencia del docente

## Source artifacts

| File | Purpose |
| ---- | ------- |
| `raw-requirement.md` | Requerimiento de RF-14 actualizado según **B1-D** (cupo por motivo en `motivos_licencias`, estado `APROBADA`, ciclo lectivo vigente 1 de abril – 31 de marzo). |
| `open-questions.md` | Registro de decisiones acordadas (`B1: D`, `B2: Other [solo APROBADA]`, `B3: B`, `R1: C`, `R2: A`, `R3: A`, `M1: A` — todas resueltas). |
| `spec-01-calculo-saldo-licencia-perfil-docente.md` | Servicio dinámico `LicenciaSaldoService` que calcula el saldo de licencia por motivo en el ciclo lectivo vigente (`1 de abril` – `31 de marzo`) descontando únicamente licencias `APROBADA`, expuesto en el perfil del docente (`GET /api/docentes/{id}`). |
| `spec-02-dias-restantes-licencias-activas-admin.md` | Exposición de los días restantes del saldo del período vigente del docente y datos del docente ligado en el listado de licencias activas (`GET /api/licencias`), detalle (`GET /api/licencias/{id}`) y exportación (`GET /api/licencias/exportar`), con acceso mantenido para `AUDITOR`. |
| `solution-diagrams.md` | Diagramas de secuencia, clases y flujo de cálculo del saldo de licencia alineados a las decisiones acordadas. |

## Field mapping (contract ↔ Core)

### No Database Schema Changes (`R2-A`, `B1-D`)
- El cálculo es **dinámico (on-the-fly)** en `LicenciaSaldoService`.
- Utiliza directamente los cupos ya existentes en `motivos_licencias.motivo_l_dias_corresp` (`Maternidad: 90`, `Enfermedad: 30`, `Estudio: 15`, `Razones Particulares: 6`) y las filas de `licencias` con `licencia_estado = 'APROBADA'`.

### Teacher Profile: `GET /api/docentes/{id}` (`DocenteDetailsDTO`)

| Raw Requirement Field | Contract Field | Java Field / Type | Domain / Source | Notes |
| --------------------- | -------------- | ----------------- | --------------- | ----- |
| Período vigente (ciclo lectivo) | `saldoLicencia.periodoInicio`, `saldoLicencia.periodoFin`, `saldoLicencia.periodoEtiqueta` | `LocalDate`, `LocalDate`, `String` | `LicenciaSaldoService` | Ciclo lectivo `1 de abril` al `31 de marzo` del año siguiente (**R1-C**), ej. `"2026/2027"`. |
| Saldo por motivo | `saldoLicencia.saldosPorMotivo[]` | `List<SaldoPorMotivoDTO>` | `MotivoLicencia` + `Licencia` | Un ítem por cada motivo en `motivos_licencias` (**B1-D**). |
| Motivo | `saldosPorMotivo[].motivoId`, `motivoNombre` | `Integer`, `String` | `MotivoLicencia` | ID y nombre del motivo. |
| Días correspondientes al motivo | `saldosPorMotivo[].diasCorrespondientes` | `Integer` | `MotivoLicencia.diasCorresp` | Cupo anual del ciclo lectivo por motivo (**B1-D**). |
| Días ya utilizados | `saldosPorMotivo[].diasUtilizados` | `Integer` | Suma prorrateada de `Licencia` (`estado = APROBADA`) | Solo descuenta estado `APROBADA` (**B2-Other**); prorratea días dentro del ciclo lectivo (**R1-C**). |
| Días restantes del motivo | `saldosPorMotivo[].diasRestantes` | `Integer` | `Math.max(0, diasCorrespondientes - diasUtilizados)` | Piso en `0`. |
| Totales consolidados del período | `saldoLicencia.diasAsignadosTotales`, `diasUtilizadosTotales`, `diasRestantesTotales` | `Integer` | Suma sobre `saldosPorMotivo` | Resumen agregado para renderizado rápido en el Perfil del Docente. |

### Admin Active Licenses List, Detail & Export: `GET /api/licencias`, `GET /api/licencias/{id}`, `GET /api/licencias/exportar`

| Raw Requirement Field | Contract Field | Java Field / Type | Domain / Source | Notes |
| --------------------- | -------------- | ----------------- | --------------- | ----- |
| Docente ligado a la licencia | `docenteId`, `docenteLegajo`, `docenteNombreCompleto` | `Integer`, `Integer`, `String` | `Docente` vía `Licencia.designacion` | Ya existe en `LicenciaDetailDTO`; `docenteId` y `docenteNombreCompleto` en `LicenciaListDTO`. |
| Días restantes del saldo del período vigente (en Listado y Exportación) | `diasRestantes` (`LicenciaListDTO`) / columna `"Días Restantes"` (`exportar`) | `Integer` | `LicenciaSaldoService` (saldo del motivo de esa licencia en el ciclo lectivo vigente del docente) | **B3-B** + **M1-A**: consistente con el Perfil del Docente; visible para `ADMIN_GLOBAL`, `ADMIN_UNIDAD` y `AUDITOR`. |
| Días restantes del saldo del período vigente (en Detalle) | `diasRestantesPeriodo` y `saldoLicenciaDocente` (`LicenciaDetailDTO`) | `Integer` y `SaldoLicenciaDTO` | `LicenciaSaldoService` | `diasRestantesPeriodo` indica los días restantes del motivo de esa licencia en el ciclo lectivo vigente del docente, acompañado del `saldoLicenciaDocente` completo (**B3-B**). |

## Execution order

| Order | Spec file | Summary | Depends on |
| ----- | --------- | ------- | ---------- |
| 1 | `spec-01-calculo-saldo-licencia-perfil-docente.md` | Implementar `SaldoLicenciaDTO`, `SaldoPorMotivoDTO` y `LicenciaSaldoService` (cálculo dinámico on-the-fly por motivo en ciclo lectivo `01/04–31/03`, descontando solo `APROBADA` y prorrateando días) e integrarlo en `DocenteDetailsDTO` (`GET /api/docentes/{id}`). | `MotivoLicenciaRepository`, `LicenciaRepository`, `DocenteService` |
| 2 | `spec-02-dias-restantes-licencias-activas-admin.md` | Enriquecer `LicenciaDetailDTO` (`GET /api/licencias/{id}`), `LicenciaListDTO` (`GET /api/licencias`) y `GET /api/licencias/exportar` con `diasRestantes` / `diasRestantesPeriodo` y `saldoLicenciaDocente`, manteniendo lectura para `AUDITOR` y alcance por unidad para `ADMIN_UNIDAD`. | `spec-01`, `LicenciaService`, `LicenciaController`, `LicenciaRepository` |

## Suggested increments / Backbone

1. **Slice 1 — Walking Skeleton: Cálculo Dinámico de Saldo y Perfil del Docente (`spec-01`)**:
   - Crear `SaldoLicenciaDTO` (con `SaldoPorMotivoDTO`) y `LicenciaSaldoService` aplicando ciclo lectivo `01/04–31/03`, cupos de `motivos_licencias.motivo_l_dias_corresp`, descuento exclusivo de licencias `APROBADA` y prorrateo en límites de período.
   - Integrar `saldoLicencia` en `DocenteDetailsDTO` dentro de `DocenteService.getTeacherProfile` / `getTeacherProfileForSelf`.
2. **Slice 2 — Visibilidad en Licencias Activas y Exportación (`spec-02`)**:
   - Enriquecer `LicenciaDetailDTO` (`GET /api/licencias/{id}`) con `diasRestantesPeriodo` y `saldoLicenciaDocente`.
   - Enriquecer `GET /api/licencias` (`LicenciaListDTO`) y `GET /api/licencias/exportar` (XLSX/PDF) con la columna `"Días Restantes"` sin N+1 queries, manteniendo acceso para `ADMIN_GLOBAL`, `ADMIN_UNIDAD` (acotado a su unidad) y `AUDITOR`.
