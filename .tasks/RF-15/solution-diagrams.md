# Solution Diagrams — RF-15

This document details the diagrams of the proposed solution for **RF-15: Registrar las renuncias de los docentes**.

---

## 1. Sequence Diagram (Mandatory)

```mermaid
sequenceDiagram
    actor Admin as Admin Global / Admin Unidad
    participant Controller as RenunciaController
    participant Service as RenunciaService
    participant DocenteRepo as DocenteRepository
    participant DesigRepo as DesignacionRepository
    participant CargoRepo as CargoRepository
    participant RenunciaRepo as RenunciaRepository
    participant ArchivoSvc as ArchivoService
    participant TramiteSvc as TramiteService

    Admin->>Controller: GET /api/motivos-renuncia
    Controller->>Service: listarMotivos()
    Service-->>Controller: List<MotivoRenuncia>
    Controller-->>Admin: 200 OK

    Admin->>Controller: POST /api/renuncias (RenunciaCreateRequest + archivos)
    Controller->>Service: registrarRenuncia(request, archivos, currentUser)
    Service->>DocenteRepo: findById(docenteId)
    DocenteRepo-->>Service: Docente (validate estado == "Activo")
    Service->>DesigRepo: findById(designacionId)
    DesigRepo-->>Service: Designacion (validate owner, active, no prior renuncia)
    Service->>CargoRepo: findByDesignacionId(designacionId)
    CargoRepo-->>Service: List<Cargo> (validate unit scope for ADMIN_UNIDAD)
    Service->>RenunciaRepo: save(renuncia)
    RenunciaRepo-->>Service: Renuncia (with id)
    opt archivos present
        Service->>ArchivoSvc: guardarArchivos(archivos, "RENUNCIA", renuncia.id)
    end
    Service->>DesigRepo: update estado & fechaFin (per B2/B3)
    Service->>CargoRepo: release cargos (per R1)
    Service->>DocenteRepo: update docente estado if no active designations left (per B4)
    Service->>TramiteSvc: registrarTramite(TipoTramite.RENUNCIA, ...)
    Service-->>Controller: RenunciaResponseDTO (enriched for printing)
    Controller-->>Admin: 201 Created (RenunciaResponseDTO)
```

---

## 2. Class Diagram (Mandatory)

```mermaid
classDiagram
    class RenunciaController {
        +listarMotivos() List~MotivoRenuncia~
        +registrarRenuncia(RenunciaCreateRequest, List~MultipartFile~) RenunciaResponseDTO
        +listarRenuncias(filters, Pageable) Page~RenunciaListDTO~
        +obtenerDetalle(Integer id) RenunciaDetailDTO
    }

    class RenunciaService {
        +registrarRenuncia(RenunciaCreateRequest, List~MultipartFile~, Usuario) RenunciaResponseDTO
        +listarRenuncias(filters, Pageable, Usuario) Page~RenunciaListDTO~
        +obtenerDetalle(Integer id, Usuario) RenunciaDetailDTO
    }

    class Renuncia {
        -Integer id
        -String nroResolucion
        -LocalDate fecha
        -LocalDate fechaEfectiva
        -String observaciones
        -MotivoRenuncia motivo
        -Designacion designacion
    }

    class MotivoRenuncia {
        -Integer id
        -String nombre
    }

    class Designacion {
        -Integer designacionId
        -String designacionNumeroResolucion
        -LocalDate designacionFechaInicio
        -LocalDate designacionFechaFin
        -String designacionEstadoActual
        -Integer usuarioId
    }

    class Cargo {
        -Integer id
        -String estado
        -Designacion designacion
        -Unidad unidad
    }

    class Docente {
        -Integer id
        -Integer legajo
        -String estado
    }

    RenunciaController --> RenunciaService
    RenunciaService --> Renuncia
    RenunciaService --> Designacion
    RenunciaService --> Cargo
    RenunciaService --> Docente
    Renuncia "*" --> "1" MotivoRenuncia
    Renuncia "*" --> "1" Designacion
    Cargo "*" --> "0..1" Designacion
```

---

## 3. Additional Useful Diagram (State Transition Flow)

```mermaid
stateDiagram-v2
    [*] --> DesignacionActiva : Docente Activo + Designación Activa
    DesignacionActiva --> RenunciaRegistrada : POST /api/renuncias
    RenunciaRegistrada --> DesignacionRenunciada : fechaEfectiva <= hoy (o scheduler en fechaEfectiva)
    DesignacionRenunciada --> CargoLibre : Liberar Cargo(s) vinculados (R1)
    CargoLibre --> DocenteActivo : Tiene otras designaciones activas (B4)
    CargoLibre --> DocenteInactivo : Sin otras designaciones activas (B4)
    DocenteActivo --> [*]
    DocenteInactivo --> [*]
```
