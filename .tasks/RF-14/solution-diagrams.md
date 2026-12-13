# Solution Diagrams — RF-14

This document details the finalized technical design for **RF-14 (Mantener la cantidad de días restantes de licencia del docente)** aligned with all resolved decisions in [open-questions.md](./open-questions.md) (`B1: D`, `B2: Other [solo APROBADA]`, `B3: B`, `R1: C`, `R2: A`, `R3: A`, `M1: A`).

---

## 1. Sequence Diagram (Mandatory)

Shows all three read flows:
- **Flow A (`spec-01`)**: `Docente` viewing remaining leave days per motivo in their profile (`GET /api/docentes/{id}`).
- **Flow B (`spec-02`)**: `Admin Global / Admin Unidad / Auditor` viewing active licenses list (`GET /api/licencias`) or export (`GET /api/licencias/exportar`) with batch-computed `diasRestantes`.
- **Flow C (`spec-02`)**: `Admin Global / Admin Unidad / Auditor` opening an active license detail (`GET /api/licencias/{id}`) with `diasRestantesPeriodo` and `saldoLicenciaDocente`.

```mermaid
sequenceDiagram
    autonumber
    actor Docente as Docente
    actor Admin as Admin Global / Admin Unidad / Auditor
    participant DC as DocenteController
    participant DS as DocenteService
    participant LC as LicenciaController
    participant LS as LicenciaService
    participant Saldo as LicenciaSaldoService
    participant DB as Repositories (Licencia, MotivoLicencia, Docente, Cargo)

    rect rgb(240, 248, 255)
        Note over Docente,DB: Flow A — Teacher Profile (spec-01)
        Docente->>DC: GET /api/docentes/{id}
        DC->>DS: getTeacherProfileForSelf(id, username)
        DS->>DB: findDocente, findDesignaciones, findCargos, findLicencias
        DB-->>DS: docente, designaciones, cargos, licencias
        DS->>Saldo: calcularSaldoDocente(licencias, today)
        Saldo->>DB: motivoLicenciaRepository.findAll()
        DB-->>Saldo: List~MotivoLicencia~
        Saldo-->>DS: SaldoLicenciaDTO (ciclo 01/04-31/03, saldosPorMotivo)
        DS-->>DC: DocenteDetailsDTO (incl. saldoLicencia)
        DC-->>Docente: 200 OK (DocenteDetailsDTO)
    end

    rect rgb(245, 255, 245)
        Note over Admin,DB: Flow B — Active Licenses List / Export (spec-02)
        Admin->>LC: GET /api/licencias (o /api/licencias/exportar)
        LC->>LS: getActiveLicencias(username, filters, pageable)
        LS->>DB: findActiveLicencias(...)
        DB-->>LS: Page of active rows (with docenteId, motivoId)
        LS->>Saldo: calcularDiasRestantesPorDocenteYMotivo(docenteIds, today)
        Saldo->>DB: findApprovedByDocenteIds(docenteIds) + findAllMotivos()
        DB-->>Saldo: approvedLicencias, motivos
        Saldo-->>LS: Map~(docenteId, motivoId) -> diasRestantes~
        LS-->>LC: Page~LicenciaListDTO~ (with diasRestantes)
        LC-->>Admin: 200 OK (JSON / XLSX / PDF)
    end

    rect rgb(255, 250, 240)
        Note over Admin,DB: Flow C — Active License Detail (spec-02)
        Admin->>LC: GET /api/licencias/{id}
        LC->>LS: getLicenciaDetails(id, username)
        LS->>DB: findById(id), findCargos, findDocente
        DB-->>LS: licencia, cargos, docente
        LS->>LS: verifyUnitScopeForAdminUnidad(admin, cargos)
        LS->>Saldo: calcularSaldoDocenteById(docenteId, today)
        Saldo->>DB: findApprovedByDocenteId(docenteId) + findAllMotivos()
        DB-->>Saldo: approvedLicencias, motivos
        Saldo-->>LS: SaldoLicenciaDTO (saldoLicenciaDocente)
        LS-->>LC: LicenciaDetailDTO (docente + diasRestantesPeriodo + saldoLicenciaDocente)
        LC-->>Admin: 200 OK (LicenciaDetailDTO)
    end
```

---

## 2. Class Diagram (Mandatory)

Shows the new dynamic leave-balance service and DTOs alongside the existing `Docente` and `Licencia` components.

```mermaid
classDiagram
    class DocenteController {
        +getTeacherDetails(id, auth) ResponseEntity
    }

    class DocenteService {
        +getTeacherProfile(id) DocenteDetailsDTO
        +getTeacherProfileForSelf(id, username) DocenteDetailsDTO
    }

    class DocenteDetailsDTO {
        +Integer legajo
        +PersonalData datosPersonales
        +List~DesignacionData~ designacionesYCargos
        +List~LicenciaData~ licenciasActuales
        +SaldoLicenciaDTO saldoLicencia
    }

    class LicenciaController {
        +getActiveLicencias(...) ResponseEntity
        +exportActiveLicencias(...) ResponseEntity
        +getLicenciaDetails(id, auth) ResponseEntity
    }

    class LicenciaService {
        +getActiveLicencias(...) Page~LicenciaListDTO~
        +getLicenciaDetails(id, username) LicenciaDetailDTO
    }

    class LicenciaListDTO {
        +Integer id
        +String nroResolucion
        +Integer motivoId
        +String motivoNombre
        +String docenteNombreCompleto
        +LocalDate fechaInicio
        +LocalDate fechaFin
        +Integer diasUsados
        +Integer diasRestantes
        +String estado
        +Integer docenteId
    }

    class LicenciaDetailDTO {
        +Integer id
        +Integer docenteId
        +Integer docenteLegajo
        +String docenteNombreCompleto
        +Integer motivoId
        +Integer motivoDiasCorresp
        +Integer cantidadDias
        +Integer diasRestantesPeriodo
        +SaldoLicenciaDTO saldoLicenciaDocente
    }

    class LicenciaSaldoService {
        +calcularSaldoDocente(licencias, today) SaldoLicenciaDTO
        +calcularSaldoDocenteById(docenteId, today) SaldoLicenciaDTO
        +calcularSaldosPorDocentes(docenteIds, today) Map~Integer, SaldoLicenciaDTO~
        +resolverCicloLectivo(today) LocalDate[]
        +calcularDiasEnPeriodo(licencia, periodoInicio, periodoFin) int
    }

    class SaldoLicenciaDTO {
        +LocalDate periodoInicio
        +LocalDate periodoFin
        +String periodoEtiqueta
        +Integer diasAsignadosTotales
        +Integer diasUtilizadosTotales
        +Integer diasRestantesTotales
        +List~SaldoPorMotivoDTO~ saldosPorMotivo
    }

    class SaldoPorMotivoDTO {
        +Integer motivoId
        +String motivoNombre
        +Integer diasCorrespondientes
        +Integer diasUtilizados
        +Integer diasRestantes
    }

    class MotivoLicencia {
        +Integer id
        +String nombre
        +Integer diasCorresp
    }

    class Licencia {
        +Integer id
        +LocalDate fechaInicio
        +LocalDate fechaFin
        +LocalDate fechaFinEstim
        +Integer cantidadDias
        +String estado
    }

    DocenteController --> DocenteService
    DocenteService --> LicenciaSaldoService
    DocenteService --> DocenteDetailsDTO
    DocenteDetailsDTO --> SaldoLicenciaDTO

    LicenciaController --> LicenciaService
    LicenciaService --> LicenciaSaldoService
    LicenciaService --> LicenciaListDTO
    LicenciaService --> LicenciaDetailDTO
    LicenciaDetailDTO --> SaldoLicenciaDTO

    SaldoLicenciaDTO *-- SaldoPorMotivoDTO
    LicenciaSaldoService ..> MotivoLicencia
    LicenciaSaldoService ..> Licencia
    LicenciaSaldoService --> SaldoLicenciaDTO
```

---

## 3. Additional Useful Diagram — Academic Cycle & Prorating Calculation Flow

Illustrates the exact on-the-fly calculation inside `LicenciaSaldoService` (`B1-D`, `B2-Other`, `R1-C`, `R2-A`).

```mermaid
flowchart TD
    A["Start: calcularSaldoDocente(licencias, today)"] --> B{"today.month >= April?"}
    B -- "Yes" --> C["periodoInicio = Y-04-01, periodoFin = (Y+1)-03-31"]
    B -- "No" --> D["periodoInicio = (Y-1)-04-01, periodoFin = Y-03-31"]
    C --> E["Load all MotivoLicencia (motivo_l_dias_corresp)"]
    D --> E
    E --> F["Filter licencias where estado == APROBADA"]
    F --> G["For each APROBADA licencia: resolve licStart and effectiveEnd"]
    G --> H{"Overlaps [periodoInicio, periodoFin]?"}
    H -- "No" --> I["diasEnPeriodo = 0"]
    H -- "Yes" --> J["overlapStart = max(licStart, periodoInicio); overlapEnd = min(effectiveEnd, periodoFin)"]
    J --> K["diasEnPeriodo = DAYS.between(overlapStart, overlapEnd) + 1"]
    I --> L["Aggregate diasUtilizados per motivoId"]
    K --> L
    L --> M["For each MotivoLicencia: diasRestantes = max(0, diasCorresp - diasUtilizados)"]
    M --> N["Compute totals and return SaldoLicenciaDTO"]
```
