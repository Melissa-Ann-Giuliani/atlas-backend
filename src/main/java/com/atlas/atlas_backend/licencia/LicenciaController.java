package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.error.ErrorResponse;
import com.atlas.atlas_backend.export.ExportService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/licencias")
public class LicenciaController {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Autowired
    private LicenciaService licenciaService;

    @Autowired
    private ExportService exportService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('AUDITOR') or hasRole('ADMIN_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<Page<LicenciaListDTO>> getActiveLicencias(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer motivoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required = false) Integer unidadId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {
        try {
            Pageable pageable = PageRequest.of(page, size);
            String safeSearch = (search == null) ? "" : search;
            Page<LicenciaListDTO> result = licenciaService.getActiveLicencias(
                    authentication.getName(), safeSearch, motivoId, fechaDesde, fechaHasta, unidadId, pageable);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().header("X-Error-Message", e.getMessage()).build();
        }
    }

    @GetMapping("/exportar")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('AUDITOR') or hasRole('ADMIN_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> exportActiveLicencias(
            @RequestParam(defaultValue = "xlsx") String formato,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer motivoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required = false) Integer unidadId,
            @RequestParam(required = false) List<String> filtros,
            Authentication authentication) {
        try {
            String safeSearch = (search == null) ? "" : search;
            Page<LicenciaListDTO> result = licenciaService.getActiveLicencias(
                    authentication.getName(), safeSearch, motivoId, fechaDesde, fechaHasta, unidadId,
                    Pageable.unpaged());

            List<String> headers = List.of(
                    "Nro. Resolución", "Motivo", "Docente", "Fecha Inicio", "Fecha Fin", "Días Usados", "Días Restantes", "Estado");

            List<List<String>> rows = result.getContent().stream()
                    .map(l -> List.of(
                            l.getNroResolucion() != null ? l.getNroResolucion() : "",
                            l.getMotivoNombre() != null ? l.getMotivoNombre() : "",
                            l.getDocenteNombreCompleto() != null ? l.getDocenteNombreCompleto() : "",
                            l.getFechaInicio() != null ? l.getFechaInicio().format(DATE_FMT) : "",
                            l.getFechaFin() != null ? l.getFechaFin().format(DATE_FMT) : "",
                            l.getDiasUsados() != null ? String.valueOf(l.getDiasUsados()) : "",
                            l.getDiasRestantes() != null ? String.valueOf(l.getDiasRestantes()) : "",
                            l.getEstado() != null ? l.getEstado() : ""))
                    .toList();

            return exportService.buildExportResponse("listado_licencias", "Listado de Licencias", headers, rows, formato, filtros);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().header("X-Error-Message", e.getMessage()).build();
        }
    }

    @GetMapping("/solicitudes")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<Page<LicenciaSolicitudListDTO>> getSolicitudesLicencia(
            @RequestParam(defaultValue = "PENDIENTE") String estado,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer motivoId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required = false) Integer unidadId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {
        try {
            Pageable pageable = PageRequest.of(page, size);
            Page<LicenciaSolicitudListDTO> result = licenciaService.getSolicitudesLicencia(
                    authentication.getName(), estado, search, motivoId, fechaDesde, fechaHasta, unidadId, pageable);
            return ResponseEntity.ok(result);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.internalServerError().header("X-Error-Message", e.getMessage()).build();
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('AUDITOR') or hasRole('ADMIN_UNIDAD') or hasRole('ADMIN_DE_UNIDAD') or hasRole('DOCENTE')")
    public ResponseEntity<LicenciaDetailDTO> getLicenciaDetails(
            @PathVariable @NonNull Integer id,
            Authentication authentication) {
        try {
            LicenciaDetailDTO dto = licenciaService.getLicenciaDetails(id, authentication.getName());
            return ResponseEntity.ok(dto);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @PostMapping(value = "/solicitar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('DOCENTE')")
    public ResponseEntity<?> solicitarLicencia(
            @RequestPart("solicitud") @Valid SolicitarLicenciaRequest request,
            @RequestPart(value = "archivos", required = false) List<MultipartFile> archivos,
            Authentication authentication) {
        try {
            SolicitarLicenciaResponseDTO response = licenciaService.solicitarLicencia(
                    authentication.getName(), request, archivos);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (ResponseStatusException e) {
            String reason = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode())
                    .body(new ErrorResponse(reason));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Error interno al procesar la solicitud de licencia."));
        }
    }

    @PutMapping("/{id}/aprobar")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> aprobarLicencia(
            @PathVariable @NonNull Integer id,
            @RequestBody(required = false) @Valid AprobarLicenciaRequest request,
            Authentication authentication) {
        try {
            GestionLicenciaResponseDTO response = licenciaService.aprobarLicencia(
                    id, authentication.getName(), request);
            return ResponseEntity.ok(response);
        } catch (ResponseStatusException e) {
            String reason = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode())
                    .body(new ErrorResponse(reason));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Error interno al aprobar la solicitud de licencia."));
        }
    }

    @PutMapping("/{id}/rechazar")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> rechazarLicencia(
            @PathVariable @NonNull Integer id,
            @RequestBody(required = false) @Valid RechazarLicenciaRequest request,
            Authentication authentication) {
        try {
            GestionLicenciaResponseDTO response = licenciaService.rechazarLicencia(
                    id, authentication.getName(), request);
            return ResponseEntity.ok(response);
        } catch (ResponseStatusException e) {
            String reason = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode())
                    .body(new ErrorResponse(reason));
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse("Error interno al rechazar la solicitud de licencia."));
        }
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getDefaultMessage() != null ? err.getDefaultMessage() : err.getField() + " inválido")
                .collect(Collectors.joining(" "));
        if (message.isBlank()) {
            message = "Datos de solicitud inválidos.";
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(message));
    }
}
