# Solution Diagrams — RF-13

This document details the diagrams of the proposed solution for **RF-13: Gestionar las licencias solicitadas por los docentes**.

---

## 1. Sequence Diagram (Mandatory)

```mermaid
sequenceDiagram
    actor Admin as Admin Global / Admin Unidad
    participant Ctrl as LicenciaController
    participant Svc as LicenciaService
    participant LicRepo as LicenciaRepository
    participant DesRepo as DesignacionRepository
    participant CarRepo as CargoRepository
    participant DocRepo as DocenteRepository
    participant TramSvc as TramiteService
    participant MailSvc as EmailService

    %% Step 1: List & Review
    Admin->>Ctrl: GET /api/licencias/solicitudes?estado=PENDIENTE
    Ctrl->>Svc: getSolicitudesLicencia(username, filters, pageable)
    Svc->>LicRepo: findSolicitudesLicencia(effectiveUnidadId, estado, ...)
    LicRepo-->>Svc: Page<LicenciaSolicitudListDTO>
    Svc-->>Ctrl: Page<LicenciaSolicitudListDTO>
    Ctrl-->>Admin: 200 OK (Lista de solicitudes)

    Admin->>Ctrl: GET /api/licencias/{id} ("Revisar")
    Ctrl->>Svc: getLicenciaDetails(id, username)
    Svc->>LicRepo: findById(id)
    Svc-->>Ctrl: LicenciaDetailDTO (legajo, cargo, motivo, fechas, observaciones, adjuntos)
    Ctrl-->>Admin: 200 OK

    %% Step 2: Approve or Reject
    alt Administrador Aprueba
        Admin->>Ctrl: PUT /api/licencias/{id}/aprobar (AprobarLicenciaRequest: nroResolucion?)
        Ctrl->>Svc: aprobarLicencia(id, username, request)
        Svc->>LicRepo: findById(id) (verify PENDIENTE & unit scope)
        Svc->>DesRepo: verify Designacion == Activo
        Svc->>LicRepo: existsOverlappingApprovedByDesignacion(designacionId, id, inicio, fin)
        alt Overlap or invalid precondition
            Svc-->>Ctrl: 409 Conflict / 400 Bad Request
            Ctrl-->>Admin: ErrorResponse
        else Valid preconditions
            Note over Svc: Si nroResolucion vacío -> autogenera LIC-<id>/<año> (B1-B)
            Svc->>LicRepo: save(Licencia[estado=APROBADA, nroResolucion])
            alt fechaInicio <= hoy (B2-B)
                Svc->>DesRepo: save(Designacion[estado="Licencia"])
                Svc->>CarRepo: saveAll(Cargos[estado="Licencia"])
                Svc->>DocRepo: save(Docente[estado="Licencia"])
            else fechaInicio > hoy (B2-B)
                Note over Svc: Mantiene Activo/Asignado; LicenciaExpirationService activará en fechaInicio
            end
            Svc->>TramSvc: actualizarEstado(SOLICITUD_LICENCIA, id, FINALIZADO)
            Svc->>TramSvc: registrarTramite(LICENCIA, VIGENTE, docente, unidad, admin, id, nroResolucion, desc)
            Svc->>MailSvc: sendLicenciaAprobadaNotification(docenteEmail, licencia)
            Svc-->>Ctrl: GestionLicenciaResponseDTO (incluye LicenciaDetailDTO enriquecido para PDF/impresión en frontend, R1)
            Ctrl-->>Admin: 200 OK
        end
    else Administrador Rechaza
        Admin->>Ctrl: PUT /api/licencias/{id}/rechazar (RechazarLicenciaRequest: motivoRechazo?)
        Ctrl->>Svc: rechazarLicencia(id, username, request)
        Svc->>LicRepo: findById(id) (verify PENDIENTE & unit scope)
        Svc->>LicRepo: save(Licencia[estado=RECHAZADA, motivoRechazo])
        Svc->>TramSvc: actualizarEstado(SOLICITUD_LICENCIA, id, ANULADO)
        Svc->>MailSvc: sendLicenciaRechazadaNotification(docenteEmail, licencia, motivoRechazo)
        Svc-->>Ctrl: GestionLicenciaResponseDTO
        Ctrl-->>Admin: 200 OK (Licencia rechazada)
    end
```

---

## 2. Class Diagram (Mandatory)

```mermaid
classDiagram
    class LicenciaController {
        -LicenciaService licenciaService
        +getSolicitudesLicencia(estado, search, motivoId, fechaDesde, fechaHasta, unidadId, page, size, auth) ResponseEntity
        +getLicenciaDetails(id, auth) ResponseEntity~LicenciaDetailDTO~
        +aprobarLicencia(id, request, auth) ResponseEntity~GestionLicenciaResponseDTO~
        +rechazarLicencia(id, request, auth) ResponseEntity~GestionLicenciaResponseDTO~
    }

    class LicenciaService {
        -LicenciaRepository repository
        -DesignacionRepository designacionRepository
        -CargoRepository cargoRepository
        -DocenteRepository docenteRepository
        -TramiteService tramiteService
        -EmailService emailService
        +getSolicitudesLicencia(username, estado, search, motivoId, fechaDesde, fechaHasta, unidadId, pageable) Page~LicenciaSolicitudListDTO~
        +getLicenciaDetails(id, username) LicenciaDetailDTO
        +aprobarLicencia(id, username, request) GestionLicenciaResponseDTO
        +rechazarLicencia(id, username, request) GestionLicenciaResponseDTO
    }

    class LicenciaExpirationService {
        -LicenciaRepository licenciaRepository
        -DesignacionRepository designacionRepository
        -CargoRepository cargoRepository
        -DocenteRepository docenteRepository
        +sincronizarLicenciasVencidas(today) int
        +activarLicenciasProgramadas(today) int
    }

    class Licencia {
        -Integer id
        -String nroResolucion
        -LocalDate fechaInicio
        -LocalDate fechaFin
        -LocalDate fechaFinEstim
        -Integer cantidadDias
        -String estado
        -String observaciones
        -String motivoRechazo
        -MotivoLicencia motivo
        -Designacion designacion
    }

    class AprobarLicenciaRequest {
        -String nroResolucion
    }

    class RechazarLicenciaRequest {
        -String motivoRechazo
    }

    class GestionLicenciaResponseDTO {
        -Integer id
        -String estado
        -String nroResolucion
        -String aprobadoPorNombre
        -LocalDateTime fechaEmision
        -boolean estadoAplicadoInmediatamente
        -LicenciaDetailDTO detalle
        -String mensaje
    }

    class EmailService {
        +sendLicenciaAprobadaNotification(to, docenteNombre, nroResolucion, motivo, fechaInicio, fechaFin) void
        +sendLicenciaRechazadaNotification(to, docenteNombre, motivo, fechaInicio, fechaFin, motivoRechazo) void
    }

    LicenciaController --> LicenciaService
    LicenciaService --> Licencia
    LicenciaService --> EmailService
    LicenciaService ..> AprobarLicenciaRequest
    LicenciaService ..> RechazarLicenciaRequest
    LicenciaService ..> GestionLicenciaResponseDTO
    LicenciaExpirationService --> Licencia
```

---

## 3. Additional Useful Diagram — Full Leave & Entity State Synchronization

```mermaid
stateDiagram-v2
    [*] --> PENDIENTE: Docente solicita licencia (RF-12)\n[Docente: Activo | Designación: Activo | Cargo: Asignado]

    PENDIENTE --> APROBADA_PROGRAMADA: Admin aprueba con fechaInicio > hoy (B2-B)\n- Asigna o autogenera nroResolucion\n- Mantiene Activo/Asignado\n- Retorna DTO imprimible + notifica

    PENDIENTE --> APROBADA_ACTIVA: Admin aprueba con fechaInicio <= hoy (B2-B)\n- Asigna o autogenera nroResolucion\n- Docente/Designación/Cargo -> Licencia\n- Retorna DTO imprimible + notifica

    APROBADA_PROGRAMADA --> APROBADA_ACTIVA: Scheduler alcanza fechaInicio\n- Docente/Designación/Cargo -> Licencia

    PENDIENTE --> RECHAZADA: Admin rechaza (RF-13)\n- Guarda motivoRechazo opcional\n- Mantiene Activo/Asignado\n- Notifica al docente

    APROBADA_ACTIVA --> FINALIZADA: Vencimiento automático (LicenciaExpirationService)\n- Designación -> Activo\n- Cargo -> Asignado\n- Docente -> Activo (si sin otra licencia)

    RECHAZADA --> [*]
    FINALIZADA --> [*]
```
