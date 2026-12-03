# Solution Diagrams — RF-40

This document details the diagrams of the proposed solution for the Historical Registry of Teacher Procedures (*Historial de Trámites*, RF-40).

---

## 1. Sequence Diagram (Mandatory)

Flow for querying the trámites history (`GET /api/tramites`) with RBAC unit scoping and dynamic filtering.

```mermaid
sequenceDiagram
    actor User as Admin Global / Admin Unidad / Auditor
    participant Ctrl as TramiteController
    participant Svc as TramiteService
    participant Sec as SecurityContext / UsuarioService
    participant Repo as TramiteRepository
    participant DB as PostgreSQL (tramites)

    User->>Ctrl: GET /api/tramites?docente&tipoTramite&estado&fechaDesde&fechaHasta&page&size
    Ctrl->>Svc: consultarHistorial(filtros, pageable)
    Svc->>Sec: getAuthenticatedUsuario()
    Sec-->>Svc: Usuario (rol, unidadId)

    alt fechaDesde > fechaHasta
        Svc-->>Ctrl: throw IllegalArgumentException (400 Bad Request)
        Ctrl-->>User: 400 Bad Request
    else Valid Request
        alt rol == ADMIN_UNIDAD
            Svc->>Svc: Force unidadId = adminUnidad.unidad.id
        end
        Svc->>Repo: findAll(TramiteSpecification, pageable [fechaHora DESC])
        Repo->>DB: SELECT t.*, d.*, u.* FROM tramites t ... ORDER BY tramite_fecha_hora DESC
        DB-->>Repo: Page<Tramite>
        Repo-->>Svc: Page<Tramite>
        Svc->>Svc: Map to Page<TramiteResponseDTO>
        Svc-->>Ctrl: Page<TramiteResponseDTO>
        Ctrl-->>User: 200 OK (Page<TramiteResponseDTO>)
    end
```

---

## 2. Class Diagram (Mandatory)

Static structure of the `tramite` package and its relationships with `Docente`, `Usuario` (responsable), and `Unidad`.

```mermaid
classDiagram
    class TipoTramite {
        <<enumeration>>
        DESIGNACION
        REDESIGNACION
        LICENCIA
        SUBROGACION
        RENUNCIA
        MODIFICACION_DATOS
        ALTA_DOCENTE
        BAJA_DOCENTE
        ASIGNACION_FUNCIONES
    }

    class EstadoTramite {
        <<enumeration>>
        REGISTRADO
        VIGENTE
        FINALIZADO
        ANULADO
    }

    class Tramite {
        -Integer id
        -TipoTramite tipoTramite
        -LocalDateTime fechaHora
        -EstadoTramite estado
        -Docente docente
        -Unidad unidad
        -Usuario usuarioResponsable
        -Integer entidadReferenciaId
        -String nroResolucion
        -String descripcion
    }

    class TramiteResponseDTO {
        -Integer id
        -String tipoTramite
        -LocalDateTime fechaHora
        -String estado
        -UsuarioResumenDTO usuarioResponsable
        -Integer docenteId
        -String docenteNombreCompleto
        -Integer unidadId
        -String nroResolucion
        -String descripcion
    }

    class TramiteController {
        +consultarHistorial(...) ResponseEntity~Page~TramiteResponseDTO~~
    }

    class TramiteService {
        +registrarTramite(...) Tramite
        +actualizarEstado(...) void
        +consultarHistorial(...) Page~TramiteResponseDTO~
    }

    class TramiteRepository {
        <<interface>>
    }

    Tramite --> TipoTramite
    Tramite --> EstadoTramite
    Tramite --> Docente
    Tramite --> Unidad
    Tramite --> Usuario : usuarioResponsable
    TramiteController --> TramiteService
    TramiteService --> TramiteRepository
    TramiteService ..> TramiteResponseDTO : maps
```

---

## 3. Architecture & Data Flow Diagram

How domain services write into `TramiteService` and how `TramiteController` serves read-only history queries.

```mermaid
flowchart LR
    subgraph DomainServices["Domain Services (Write Path)"]
        DS["DesignacionService"]
        LS["LicenciaService / Expiration"]
        SS["SubroganciaService"]
        RS["RenunciaService"]
        DocS["DocenteService"]
        FS["FuncionService"]
    end

    subgraph TramiteModule["Tramite Module"]
        TS["TramiteService"]
        TC["TramiteController (GET /api/tramites)"]
        TR["TramiteRepository + Specification"]
    end

    DB[("PostgreSQL: tramites")]

    DS --> TS
    LS --> TS
    SS --> TS
    RS --> TS
    DocS --> TS
    FS --> TS

    TS --> TR
    TC --> TS
    TR --> DB
```
