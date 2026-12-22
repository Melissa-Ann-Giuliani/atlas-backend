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
    Service->>DesigRepo: update estado ("Renunciada"/"Baja", B3-D) & fechaFin (if EFECTIVA)
    Service->>CargoRepo: release cargos (estado="Libre", designacion=null, R1-A)
    Service->>DocenteRepo: set "Inactivo" if no other active designations (B4-A)
    Service->>TramiteSvc: registrarTramite(TipoTramite.RENUNCIA, ...)
    Service-->>Controller: RenunciaResponseDTO (enriched for printing, R2-A)
    Controller-->>Admin: 201 Created (RenunciaResponseDTO)

    opt Registered as PARTE_NOVEDADES (B2)
        Admin->>Controller: PATCH /api/renuncias/{id}/resolucion (nroResolucion, fechaEfectiva)
        Controller->>Service: actualizarResolucion(id, request, currentUser)
        Service->>RenunciaRepo: update nroResolucion, fechaEfectiva & estado (RESUELTA / EFECTIVA)
        Service-->>Controller: RenunciaResponseDTO
        Controller-->>Admin: 200 OK
    end
```

---

## 2. Class Diagram (Mandatory)

```mermaid
classDiagram
    class RenunciaController {
        +listarMotivos() List~MotivoRenuncia~
        +registrarRenuncia(RenunciaCreateRequest, List~MultipartFile~) RenunciaResponseDTO
        +actualizarResolucion(Integer id, RenunciaResolucionRequest) RenunciaResponseDTO
        +listarRenuncias(filters, Pageable) Page~RenunciaListDTO~
        +obtenerDetalle(Integer id) RenunciaDetailDTO
    }

    class RenunciaService {
        +registrarRenuncia(RenunciaCreateRequest, List~MultipartFile~, Usuario) RenunciaResponseDTO
        +actualizarResolucion(Integer id, RenunciaResolucionRequest, Usuario) RenunciaResponseDTO
        +aplicarEfectividad(Renuncia) void
        +listarRenuncias(filters, Pageable, Usuario) Page~RenunciaListDTO~
        +obtenerDetalle(Integer id, Usuario) RenunciaDetailDTO
    }

    class RenunciaEffectiveService {
        +procesarRenunciasEfectivas() void
    }

    class Renuncia {
        -Integer id
        -String nroResolucion
        -String estado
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
    DesignacionActiva --> ParteNovedades : POST /api/renuncias (esParteNovedades=true, n° parte)
    DesignacionActiva --> Resuelta : POST /api/renuncias (resolución, fechaEfectiva > hoy)
    DesignacionActiva --> Efectiva : POST /api/renuncias (resolución, fechaEfectiva <= hoy)
    ParteNovedades --> Resuelta : PATCH /resolucion (n° resolución, fechaEfectiva > hoy)
    ParteNovedades --> Efectiva : PATCH /resolucion (n° resolución, fechaEfectiva <= hoy)
    Resuelta --> Efectiva : Scheduler diario en fechaEfectiva
    Efectiva --> BajaAplicada : Designación ("Renunciada"/"Baja"), Cargos "Libre", Licencias "FINALIZADA"
    BajaAplicada --> DocenteActivo : Tiene otras designaciones activas (B4-A)
    BajaAplicada --> DocenteInactivo : Sin otras designaciones activas (B4-A)
    DocenteActivo --> [*]
    DocenteInactivo --> [*]
```
