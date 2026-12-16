# Solution Diagrams — RF-41

This document details the proposed technical diagrams for Teacher Data Error Notification (*Notificación de Error en Datos del Docente*, RF-41).

---

## 1. Sequence Diagram (Mandatory)

Flow for reporting an erroneous teacher data field (`POST /api/docentes/{docenteId}/notificar-error`), enforcing RBAC, resolving unit and global administrators, persisting the alert, and dispatching asynchronous email notifications.

```mermaid
sequenceDiagram
    actor User as Docente / Auditor
    participant Ctrl as DocenteController
    participant Svc as AlertaCorreccionService
    participant UserRepo as UsuarioRepository / DocenteRepository
    participant CargoRepo as DesignacionRepository / CargoRepository
    participant AdminRepo as AdminUnidadRepository / AdminGlobalRepository
    participant AlertaRepo as AlertaCorreccionRepository
    participant Mail as EmailService (@Async)
    participant DB as PostgreSQL

    User->>Ctrl: POST /api/docentes/{docenteId}/notificar-error (campo, descripcion, referenciaId)
    Ctrl->>Svc: notificarErrorDocente(docenteId, request, authUsername)
    Svc->>UserRepo: findByUsername(authUsername)
    UserRepo-->>Svc: Usuario (caller)

    alt !caller.activo
        Svc-->>Ctrl: throw AccessDeniedException (403)
        Ctrl-->>User: 403 Forbidden
    else caller is DOCENTE and caller.id != docenteId
        Svc-->>Ctrl: throw AccessDeniedException (403)
        Ctrl-->>User: 403 Forbidden
    else Authorized (DOCENTE self or AUDITOR)
        Svc->>UserRepo: findDocenteById(docenteId)
        alt Docente not found
            Svc-->>Ctrl: throw 404 Not Found
            Ctrl-->>User: 404 Not Found
        else Docente exists
            Svc->>AlertaRepo: existsByDocenteIdAndCampoAndEstado(docenteId, campo, PENDIENTE)
            alt Duplicate exists
                Svc-->>Ctrl: throw 409 Conflict
                Ctrl-->>User: 409 Conflict
            else No pending duplicate
                Svc->>CargoRepo: findDesignaciones & findCargosByDesignacionIds(docenteId)
                CargoRepo-->>Svc: List<Cargo> -> Set<Unidad>
                Svc->>AdminRepo: findActiveAdminUnidadByUnidadIds(unidadIds)
                AdminRepo-->>Svc: List<AdminUnidad>
                Svc->>AdminRepo: findActiveAdminGlobales()
                AdminRepo-->>Svc: List<AdminGlobal>
                Svc->>Svc: Merge deduplicated recipient emails & capture valorActual

                Svc->>AlertaRepo: save(AlertaCorreccion [PENDIENTE])
                AlertaRepo->>DB: INSERT INTO alertas_correccion
                DB-->>AlertaRepo: Saved AlertaCorreccion
                AlertaRepo-->>Svc: AlertaCorreccion

                loop For each unique admin email
                    Svc->>Mail: sendErrorDatoDocenteNotification(email, ...)
                end

                Svc-->>Ctrl: AlertaCorreccionResponseDTO
                Ctrl-->>User: 201 Created
            end
        end
    end
```

---

## 2. Class Diagram (Mandatory)

Static structure of the correction alert classes and their relationships with existing `usuario`, `cargo`, and `notification` components.

```mermaid
classDiagram
    class CampoDocente {
        <<enumeration>>
        NOMBRE
        APELLIDO
        TIPO_DNI
        DNI
        CUIL
        LEGAJO
        EMAIL_INSTITUCIONAL
        CORREO
        FECHA_INGRESO
        DOMICILIO
        ANTIG_PREVIA
        TELEFONOS
        ESTADO
        DESIGNACION
        CARGO
        FUNCION
        LICENCIA
        DOCUMENTACION
        +getEtiqueta() String
    }

    class EstadoAlertaCorreccion {
        <<enumeration>>
        PENDIENTE
        RESUELTA
        DESCARTADA
    }

    class AlertaCorreccion {
        -Integer id
        -Docente docente
        -Usuario reportadoPor
        -CampoDocente campo
        -Integer referenciaId
        -String valorActual
        -String descripcion
        -EstadoAlertaCorreccion estado
        -LocalDateTime fechaCreacion
        -Usuario resueltoPor
        -LocalDateTime fechaResolucion
    }

    class NotificarErrorDocenteRequest {
        -CampoDocente campo
        -String descripcion
        -Integer referenciaId
    }

    class AlertaCorreccionResponseDTO {
        -Integer id
        -Integer docenteId
        -String docenteNombreCompleto
        -String campo
        -String campoEtiqueta
        -String valorActual
        -String descripcion
        -String estado
        -LocalDateTime fechaCreacion
        -UsuarioResumenDTO reportadoPor
        -Integer destinatariosNotificados
    }

    class DocenteController {
        +notificarErrorDocente(Integer docenteId, NotificarErrorDocenteRequest, Authentication) ResponseEntity
    }

    class AlertaCorreccionController {
        +listarAlertas(EstadoAlertaCorreccion, Integer docenteId, Integer unidadId, Pageable, Authentication) ResponseEntity
        +actualizarEstado(Integer id, ActualizarEstadoAlertaRequest, Authentication) ResponseEntity
    }

    class AlertaCorreccionService {
        +notificarErrorDocente(Integer docenteId, NotificarErrorDocenteRequest, String authUsername) AlertaCorreccionResponseDTO
        +listarAlertas(...) Page~AlertaCorreccionResponseDTO~
        +actualizarEstado(Integer alertaId, EstadoAlertaCorreccion, String authUsername) AlertaCorreccionResponseDTO
        -resolverDestinatarios(Integer docenteId) Set~String~
    }

    class AlertaCorreccionRepository {
        <<interface>>
        +existsByDocenteIdAndCampoAndEstado(Integer, CampoDocente, EstadoAlertaCorreccion) boolean
    }

    class EmailService {
        +sendErrorDatoDocenteNotification(...) void
        +sendPlainEmailAsync(String to, String subject, String body) void
    }

    AlertaCorreccion --> CampoDocente
    AlertaCorreccion --> EstadoAlertaCorreccion
    AlertaCorreccion --> Docente
    AlertaCorreccion --> Usuario : reportadoPor / resueltoPor
    DocenteController --> AlertaCorreccionService
    AlertaCorreccionController --> AlertaCorreccionService
    AlertaCorreccionService --> AlertaCorreccionRepository
    AlertaCorreccionService --> EmailService
    AlertaCorreccionService ..> NotificarErrorDocenteRequest : consumes
    AlertaCorreccionService ..> AlertaCorreccionResponseDTO : produces
```

---

## 3. Additional Useful Diagram — Recipient Resolution & Alert Lifecycle

How `AlertaCorreccionService` resolves target administrators across `Designacion` -> `Cargo` -> `Unidad` and how a correction alert transitions through its lifecycle (`spec-01` + `spec-02`).

```mermaid
flowchart TD
    Start["POST /api/docentes/{docenteId}/notificar-error"] --> Auth{"Usuario activo & rol válido?"}
    Auth -- "No" --> Err403["403 Forbidden"]
    Auth -- "Sí" --> RoleCheck{"Rol == DOCENTE?"}
    RoleCheck -- "Sí" --> SelfCheck{"caller.id == docenteId?"}
    SelfCheck -- "No" --> Err403
    SelfCheck -- "Sí" --> ResolveUnits
    RoleCheck -- "No (AUDITOR)" --> ResolveUnits

    ResolveUnits["Buscar Designaciones -> Cargos -> Unidades del Docente"] --> HasUnits{"¿Tiene unidades asociadas?"}
    HasUnits -- "Sí (1 o más)" --> UnitAdmins["Obtener AdminUnidad activos de cada Unidad"]
    HasUnits -- "No (0 cargos)" --> GlobalAdmins
    UnitAdmins --> GlobalAdmins["Sumar todos los AdminGlobal activos"]
    GlobalAdmins --> Dedupe["Deduplicar correos destinatarios"]
    Dedupe --> Persist["Persistir AlertaCorreccion (PENDIENTE)"]
    Persist --> SendMail["Despachar EmailService @Async a cada destinatario"]
    SendMail --> Done201["201 Created"]
```
