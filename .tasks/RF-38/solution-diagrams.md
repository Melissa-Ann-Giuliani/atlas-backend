# Solution Diagrams — RF-38

This document details the technical diagrams of the proposed solution for the Faculty User History (RF-38).

---

## 1. Sequence Diagram (Mandatory)

Shows both the login tracking flow (`spec-01`) and the chronological user history query flow (`spec-02`) with server-side RBAC unit scoping.

```mermaid
sequenceDiagram
    actor User as Admin Global / Auditor / Admin Unidad
    participant AuthCtrl as AuthController
    participant AuthSvc as AuthService
    participant UsrCtrl as UsuarioController
    participant UsrSvc as UsuarioService
    participant Sec as SecurityContext
    participant Repo as UsuarioRepository & Subtype Repos
    participant DB as PostgreSQL

    rect rgb(240, 248, 255)
        Note over User,DB: Flow 1 — Recording Last System Access (spec-01)
        User->>AuthCtrl: POST /api/auth/login
        AuthCtrl->>AuthSvc: authenticate(authRequest)
        AuthSvc->>Repo: findByUsername(username)
        Repo->>DB: SELECT * FROM usuarios WHERE usuario_username = ?
        DB-->>Repo: Usuario
        AuthSvc->>AuthSvc: Validate credentials & provisional password expiry
        AuthSvc->>Repo: save(usuario [ultimoAcceso = LocalDateTime.now()])
        Repo->>DB: UPDATE usuarios SET usuario_ultimo_acceso = ? WHERE usuario_id = ?
        AuthSvc-->>AuthCtrl: AuthResponse (JWT)
        AuthCtrl-->>User: 200 OK
    end

    rect rgb(245, 255, 245)
        Note over User,DB: Flow 2 — Consulting Faculty User History (spec-02)
        User->>UsrCtrl: GET /api/usuarios/historial?search&rol&estado&page&size
        UsrCtrl->>UsrSvc: consultarHistorialUsuarios(filtros, pageable)
        UsrSvc->>Sec: getAuthenticatedUsuario()
        Sec-->>UsrSvc: Usuario (rol, unidadId)
        alt rol == ADMIN_UNIDAD
            UsrSvc->>UsrSvc: Force effectiveUnidadId = adminUnidad.unidadId
        end
        UsrSvc->>Repo: findHistorialUsuarios(filtros, effectiveUnidadId, pageable [fechaCreacion DESC, id DESC])
        Repo->>DB: SELECT u.* FROM usuarios u ... ORDER BY u.usuario_fecha_creacion DESC, u.usuario_id DESC
        DB-->>Repo: Page~Usuario~
        UsrSvc->>Repo: Batch fetch subtype details (AdminGlobal, AdminUnidad, Auditor, Docente, Licencias, Cargos)
        Repo->>DB: SELECT ... WHERE usuario_id IN (...)
        DB-->>Repo: Subtype maps
        UsrSvc->>UsrSvc: Derive estado & cargo -> map to Page~UsuarioHistorialDTO~
        UsrSvc-->>UsrCtrl: Page~UsuarioHistorialDTO~
        UsrCtrl-->>User: 200 OK (Page~UsuarioHistorialDTO~)
    end
```

---

## 2. Class Diagram (Mandatory)

Static structure of the modified and new classes in `auth` and `usuario` packages.

```mermaid
classDiagram
    class Usuario {
        -Integer id
        -String username
        -String apellido
        -String nombre
        -Boolean activo
        -LocalDate fechaCreacion
        -LocalDateTime ultimoAcceso
        -Rol rol
    }

    class AdminGlobal {
        -CargoAdminGlobal cargoNombre
    }

    class AdminUnidad {
        -CargoAdminUnidad cargoNombre
        -Unidad unidad
    }

    class Auditor {
        -CargoAuditor cargoNombre
    }

    class Docente {
        -Integer legajo
        -String estado
    }

    class UsuarioHistorialDTO {
        -Integer id
        -String apellido
        -String nombre
        -String apellidoYNombre
        -String estado
        -LocalDate fechaCreacion
        -String rol
        -String cargo
        -LocalDateTime ultimoAcceso
        -String unidad
    }

    class AuthService {
        -UsuarioRepository usuarioRepository
        +authenticate(AuthRequest) AuthResponse
    }

    class UsuarioController {
        -UsuarioService usuarioService
        -ExportService exportService
        +getHistorialUsuarios(search, rol, estado, unidadId, pageable) ResponseEntity~Page~UsuarioHistorialDTO~~
        +exportarHistorialUsuarios(formato, search, rol, estado, unidadId, filtros) ResponseEntity~?~
    }

    class UsuarioService {
        -UsuarioRepository usuarioRepository
        -AdminGlobalRepository adminGlobalRepository
        -AdminUnidadRepository adminUnidadRepository
        -AuditorRepository auditorRepository
        -DocenteRepository docenteRepository
        -DesignacionRepository designacionRepository
        +consultarHistorialUsuarios(search, rol, estado, unidadId, pageable) Page~UsuarioHistorialDTO~
    }

    class UsuarioRepository {
        <<interface>>
        +findByUsername(String) Optional~Usuario~
        +findHistorialUsuarios(search, rol, estado, unidadId, pageable) Page~Usuario~
    }

    Usuario <|-- AdminGlobal
    Usuario <|-- AdminUnidad
    Usuario <|-- Auditor
    Usuario <|-- Docente

    AuthService --> UsuarioRepository
    UsuarioController --> UsuarioService
    UsuarioService --> UsuarioRepository
    UsuarioService ..> UsuarioHistorialDTO : maps to
    UsuarioRepository --> Usuario
```

---

## 3. Additional Useful Diagram — User Status & Cargo Resolution Flowchart

Illustrates how `UsuarioService` deterministically computes `estado` and `cargo` for each `Usuario` row in the history table.

```mermaid
flowchart TD
    U["Usuario record"] --> A{"usuario.activo == false?"}
    A -- Yes --> S1["estado = 'Dado de baja'"]
    A -- No --> B{"Is Docente?"}
    B -- No --> S2["estado = 'Activo'"]
    B -- Yes --> C{"Has active Licencia today?"}
    C -- Yes --> S3["estado = 'De licencia'"]
    C -- No --> S2

    U --> R{"User Subtype"}
    R -- AdminGlobal --> C1["cargo = cargoAgNombre.getLabel()"]
    R -- AdminUnidad --> C2["cargo = cargoAdNombre.getLabel()"]
    R -- Auditor --> C3["cargo = cargoAuNombre.getLabel()"]
    R -- Docente --> C4["cargo = Categorías de cargos vigentes (o último histórico si baja, o null)"]
```
