package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.error.ErrorResponse;
import com.atlas.atlas_backend.export.ExportFormat;
import com.atlas.atlas_backend.export.ExportService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/tramites")
public class TramiteController {

    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final TramiteService tramiteService;
    private final ExportService exportService;

    public TramiteController(TramiteService tramiteService, ExportService exportService) {
        this.tramiteService = tramiteService;
        this.exportService = exportService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD', 'AUDITOR')")
    public ResponseEntity<Page<TramiteResponseDTO>> consultarHistorial(
            @RequestParam(required = false) Integer docenteId,
            @RequestParam(required = false) String docente,
            @RequestParam(required = false) TipoTramite tipoTramite,
            @RequestParam(required = false) EstadoTramite estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required = false) Integer usuarioResponsableId,
            @RequestParam(required = false) Integer unidadId,
            @PageableDefault(size = 20) @NonNull Pageable pageable) {

        Page<TramiteResponseDTO> result = tramiteService.consultarHistorial(
                docenteId, docente, tipoTramite, estado, fechaDesde, fechaHasta, usuarioResponsableId, unidadId,
                pageable);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/exportar")
    @PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD', 'AUDITOR')")
    public ResponseEntity<?> exportarHistorial(
            @RequestParam(required = false) String formato,
            @RequestParam(required = false) Integer docenteId,
            @RequestParam(required = false) String docente,
            @RequestParam(required = false) TipoTramite tipoTramite,
            @RequestParam(required = false) EstadoTramite estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaDesde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaHasta,
            @RequestParam(required = false) Integer usuarioResponsableId,
            @RequestParam(required = false) Integer unidadId,
            @RequestParam(required = false) List<String> filtros) {
        try {
            ExportFormat exportFormat = ExportFormat.fromString(formato);

            Page<TramiteResponseDTO> result = tramiteService.consultarHistorial(
                    docenteId, docente, tipoTramite, estado, fechaDesde, fechaHasta, usuarioResponsableId, unidadId,
                    Pageable.unpaged());

            List<String> headers = List.of(
                    "Fecha y Hora",
                    "Tipo de Trámite",
                    "Estado",
                    "Docente",
                    "Responsable",
                    "N° Resolución",
                    "Descripción");

            List<List<String>> rows = result.getContent().stream()
                    .map(t -> List.of(
                            t.getFechaHora() != null ? t.getFechaHora().format(DATETIME_FMT) : "-",
                            formatTipoTramite(t.getTipoTramite()),
                            formatEstado(t.getEstado()),
                            valueOrDash(t.getDocenteNombreCompleto()),
                            formatResponsable(t.getUsuarioResponsable()),
                            valueOrDash(t.getNroResolucion()),
                            valueOrDash(t.getDescripcion())))
                    .toList();

            ResponseEntity<byte[]> response = exportService.buildExportResponse(
                    "historial_tramites",
                    "Historial de Trámites",
                    headers,
                    rows,
                    formato,
                    filtros);

            HttpHeaders responseHeaders = new HttpHeaders();
            responseHeaders.putAll(response.getHeaders());
            responseHeaders.setContentDisposition(
                    ContentDisposition.attachment()
                            .filename("historial_tramites." + exportFormat.getExtension())
                            .build());

            return ResponseEntity.status(response.getStatusCode())
                    .headers(responseHeaders)
                    .body(response.getBody());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode())
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    private static String formatTipoTramite(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return "-";
        }
        try {
            return TipoTramite.valueOf(tipo.trim()).getLabel();
        } catch (IllegalArgumentException ex) {
            return tipo.trim();
        }
    }

    private static String formatEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            return "-";
        }
        try {
            return EstadoTramite.valueOf(estado.trim()).getLabel();
        } catch (IllegalArgumentException ex) {
            return estado.trim();
        }
    }

    private static String formatResponsable(TramiteResponseDTO.UsuarioResumenDTO responsable) {
        if (responsable == null) {
            return "-";
        }
        String apellido = responsable.getApellido() != null ? responsable.getApellido().trim() : "";
        String nombre = responsable.getNombre() != null ? responsable.getNombre().trim() : "";
        if (!apellido.isEmpty() && !nombre.isEmpty()) {
            return apellido + ", " + nombre;
        }
        if (!apellido.isEmpty()) {
            return apellido;
        }
        if (!nombre.isEmpty()) {
            return nombre;
        }
        return valueOrDash(responsable.getUsername());
    }

    private static String valueOrDash(String value) {
        return (value != null && !value.isBlank()) ? value.trim() : "-";
    }
}
