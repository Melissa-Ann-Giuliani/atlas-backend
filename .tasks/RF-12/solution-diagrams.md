# Solution Diagrams — RF-12

This document details the diagrams of the proposed solution for **RF-12: Solicitar una licencia**.

---

## 1. Sequence Diagram (Mandatory)

```mermaid
sequenceDiagram
    actor Docente as Docente (ROLE_DOCENTE)
    participant Ctrl as LicenciaController
    participant Svc as LicenciaService
    participant DocRepo as DocenteRepository
    participant DesRepo as DesignacionRepository
    participant LicRepo as LicenciaRepository
    participant MotRepo as MotivoLicenciaRepository
    participant ArchSvc as ArchivoService
    participant TramSvc as TramiteService
    participant MailSvc as EmailService

    Docente->>Ctrl: POST /api/licencias/solicitar (multipart: solicitud, archivos?)
    Ctrl->>Svc: solicitarLicencia(username, request, archivos)
    Svc->>DocRepo: findByUsername(username)
    DocRepo-->>Svc: Docente
    Svc->>DesRepo: findById(request.designacionId)
    DesRepo-->>Svc: Designacion (verify ownership & status == Activo)
    Svc->>LicRepo: existsActiveOrPendingByDocente(docente.id)
    alt Has active/pending leave
        LicRepo-->>Svc: true
        Svc-->>Ctrl: ConflictException (409)
        Ctrl-->>Docente: 409 Conflict (ErrorResponse)
    else Eligible
        LicRepo-->>Svc: false
        Svc->>MotRepo: findById(request.motivoId)
        MotRepo-->>Svc: MotivoLicencia (validate cantidadDias <= diasCorresp)
        Svc->>LicRepo: save(Licencia[estado=PENDIENTE, nroResolucion=null])
        LicRepo-->>Svc: savedLicencia
        opt archivos present
            loop each MultipartFile
                Svc->>ArchSvc: guardarArchivo(file, "LICENCIA", savedLicencia.id)
                ArchSvc-->>Svc: Archivo
            end
        end
        Svc->>TramSvc: registrarTramite("SOLICITUD_LICENCIA", "PENDIENTE", ...)
        Svc->>MailSvc: notificarSolicitudLicencia(adminsUnidadOrGlobal, savedLicencia)
        Svc-->>Ctrl: SolicitarLicenciaResponseDTO
        Ctrl-->>Docente: 201 Created (confirmation message)
    end
```

---

## 2. Class Diagram (Mandatory)

```mermaid
classDiagram
    class LicenciaController {
        -LicenciaService licenciaService
        +solicitarLicencia(request, archivos, auth) ResponseEntity~SolicitarLicenciaResponseDTO~
    }

    class LicenciaService {
        -LicenciaRepository licenciaRepository
        -DocenteRepository docenteRepository
        -DesignacionRepository designacionRepository
        -MotivoLicenciaRepository motivoLicenciaRepository
        -ArchivoService archivoService
        +solicitarLicencia(username, request, archivos) SolicitarLicenciaResponseDTO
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
        -MotivoLicencia motivo
        -Designacion designacion
    }

    class MotivoLicencia {
        -Integer id
        -String nombre
        -Integer diasCorresp
    }

    class Designacion {
        -Integer designacionId
        -String designacionEstadoActual
        -Integer usuarioId
    }

    class ArchivoService {
        +guardarArchivo(file, tipoTramite, tramiteId) Archivo
    }

    LicenciaController --> LicenciaService
    LicenciaService --> Licencia
    LicenciaService --> ArchivoService
    Licencia --> MotivoLicencia
    Licencia --> Designacion
```

---

## 3. Additional Useful Diagram — Leave Request Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDIENTE: Docente solicita licencia (RF-12)
    PENDIENTE --> APROBADA: Administración aprueba
    PENDIENTE --> RECHAZADA: Administración rechaza
    APROBADA --> FINALIZADA: Vencimiento / reincorporación
    RECHAZADA --> [*]
    FINALIZADA --> [*]
```
