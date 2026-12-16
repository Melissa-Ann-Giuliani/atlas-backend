package com.atlas.atlas_backend.usuario;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.lang.NonNull;

import com.atlas.atlas_backend.error.ErrorResponse;
import com.atlas.atlas_backend.export.ExportService;
import com.atlas.atlas_backend.notification.AlertaCorreccionResponseDTO;
import com.atlas.atlas_backend.notification.AlertaCorreccionService;
import com.atlas.atlas_backend.notification.NotificarErrorDocenteRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/docentes")
public class DocenteController {

    @Autowired
    private DocenteService docenteService;

    @Autowired
    private ExportService exportService;

    @Autowired
    private AlertaCorreccionService alertaCorreccionService;

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('AUDITOR') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<Page<DocenteListDTO>> getActiveTeachers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String origen,
            @RequestParam(required = false) String dedicacion,
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) String caracter,
            @RequestParam(required = false) String tipoUnidad,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {

        try {
            search = (search != null && search.trim().isEmpty()) ? null : search;
            origen = (origen != null && origen.trim().isEmpty()) ? null : origen;
            dedicacion = (dedicacion != null && dedicacion.trim().isEmpty()) ? null : dedicacion;
            categoria = (categoria != null && categoria.trim().isEmpty()) ? null : categoria;
            caracter = (caracter != null && caracter.trim().isEmpty()) ? null : caracter;
            tipoUnidad = (tipoUnidad != null && tipoUnidad.trim().isEmpty()) ? null : tipoUnidad;
            estado = (estado != null && estado.trim().isEmpty()) ? null : estado;

            Pageable pageable = PageRequest.of(page, size);
            Page<DocenteListDTO> result = docenteService.getActiveTeachers(
                    authentication.getName(), search, origen, dedicacion, categoria, caracter, tipoUnidad, estado,
                    pageable);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/exportar")
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('AUDITOR') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> exportActiveTeachers(
            @RequestParam(defaultValue = "xlsx") String formato,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String origen,
            @RequestParam(required = false) String dedicacion,
            @RequestParam(required = false) String categoria,
            @RequestParam(required = false) String caracter,
            @RequestParam(required = false) String tipoUnidad,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) List<String> filtros,
            Authentication authentication) {
        try {
            search = (search != null && search.trim().isEmpty()) ? null : search;
            origen = (origen != null && origen.trim().isEmpty()) ? null : origen;
            dedicacion = (dedicacion != null && dedicacion.trim().isEmpty()) ? null : dedicacion;
            categoria = (categoria != null && categoria.trim().isEmpty()) ? null : categoria;
            caracter = (caracter != null && caracter.trim().isEmpty()) ? null : caracter;
            tipoUnidad = (tipoUnidad != null && tipoUnidad.trim().isEmpty()) ? null : tipoUnidad;
            estado = (estado != null && estado.trim().isEmpty()) ? null : estado;

            Page<DocenteListDTO> result = docenteService.getActiveTeachers(
                    authentication.getName(), search, origen, dedicacion, categoria, caracter, tipoUnidad, estado,
                    Pageable.unpaged());

            List<String> headers = List.of(
                    "Legajo", "Apellido", "Nombre", "Origen", "Unidad",
                    "Tipo de Unidad", "Categoría", "Dedicación", "Carácter", "Estado");

            List<List<String>> rows = result.getContent().stream()
                    .map(d -> List.of(
                            d.getLegajo() != null ? String.valueOf(d.getLegajo()) : "",
                            d.getApellido() != null ? d.getApellido() : "",
                            d.getNombre() != null ? d.getNombre() : "",
                            d.getOrigen() != null ? d.getOrigen() : "",
                            d.getUnidad() != null ? d.getUnidad() : "",
                            d.getTipoUnidadNombre() != null ? d.getTipoUnidadNombre() : "",
                            d.getCategoria() != null ? d.getCategoria() : "",
                            d.getDedicacion() != null ? d.getDedicacion() : "",
                            d.getCaracter() != null ? d.getCaracter() : "",
                            d.getEstado() != null ? d.getEstado() : ""))
                    .toList();

            List<String> effectiveFilters = (filtros != null && !filtros.isEmpty())
                    ? filtros
                    : buildDocenteFilters(search, origen, dedicacion, categoria, caracter, tipoUnidad, estado);

            return exportService.buildExportResponse("listado_docentes", "Listado de Docentes", headers, rows, formato,
                    effectiveFilters);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private List<String> buildDocenteFilters(
            String search, String origen, String dedicacion, String categoria,
            String caracter, String tipoUnidad, String estado) {
        List<String> list = new java.util.ArrayList<>();
        if (search != null)
            list.add("Búsqueda: " + search);
        if (estado != null)
            list.add("Estado: " + estado);
        if (origen != null)
            list.add("Origen: " + origen);
        if (categoria != null)
            list.add("Categoría: " + categoria);
        if (dedicacion != null)
            list.add("Dedicación: " + dedicacion);
        if (caracter != null)
            list.add("Carácter: " + caracter);
        if (tipoUnidad != null)
            list.add("Tipo de Unidad: " + tipoUnidad);
        return list;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('AUDITOR') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD') or hasRole('DOCENTE')")
    public ResponseEntity<?> getTeacherDetails(@PathVariable @NonNull Integer id, Authentication authentication) {
        try {
            boolean isOnlyDocente = authentication != null && authentication.getAuthorities() != null
                    && authentication.getAuthorities().stream()
                            .anyMatch(a -> "ROLE_DOCENTE".equalsIgnoreCase(a.getAuthority()))
                    && authentication.getAuthorities().stream()
                            .noneMatch(a -> {
                                String role = a.getAuthority();
                                return "ROLE_ADMIN_GLOBAL".equalsIgnoreCase(role)
                                        || "ROLE_ADMINISTRADOR_GLOBAL".equalsIgnoreCase(role)
                                        || "ROLE_ADMIN_UNIDAD".equalsIgnoreCase(role)
                                        || "ROLE_ADMINISTRADOR_DE_UNIDAD".equalsIgnoreCase(role)
                                        || "ROLE_ADMIN_DE_UNIDAD".equalsIgnoreCase(role)
                                        || "ROLE_AUDITOR".equalsIgnoreCase(role);
                            });

            DocenteDetailsDTO dto = (isOnlyDocente && authentication != null)
                    ? docenteService.getTeacherProfileForSelf(id, authentication.getName())
                    : docenteService.getTeacherProfile(id);
            return ResponseEntity.ok(dto);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> modificarPerfilDocente(
            @PathVariable @NonNull Integer id,
            @Valid @RequestBody DocenteProfileUpdateRequest request,
            Authentication authentication) {
        try {
            DocenteDetailsDTO dto = docenteService.modificarPerfilDocente(id, request, authentication.getName());
            return ResponseEntity.ok(dto);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @PutMapping("/{docenteId}/cargos/{cargoId}")
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> modificarCargoDocente(
            @PathVariable @NonNull Integer docenteId,
            @PathVariable @NonNull Integer cargoId,
            @Valid @RequestBody DocenteCargoUpdateRequest request,
            Authentication authentication) {
        try {
            DocenteDetailsDTO dto = docenteService.modificarCargoDocente(docenteId, cargoId, request,
                    authentication.getName());
            return ResponseEntity.ok(dto);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @PutMapping("/{docenteId}/funciones/{funcionId}")
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> modificarFuncionDocente(
            @PathVariable @NonNull Integer docenteId,
            @PathVariable @NonNull Integer funcionId,
            @Valid @RequestBody DocenteFuncionUpdateRequest request,
            Authentication authentication) {
        try {
            DocenteDetailsDTO dto = docenteService.modificarFuncionDocente(docenteId, funcionId, request,
                    authentication.getName());
            return ResponseEntity.ok(dto);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @PostMapping("/{docenteId}/notificar-error")
    @PreAuthorize("hasRole('DOCENTE') or hasRole('AUDITOR')")
    public ResponseEntity<?> notificarErrorDocente(
            @PathVariable @NonNull Integer docenteId,
            @Valid @RequestBody NotificarErrorDocenteRequest request,
            Authentication authentication) {
        try {
            AlertaCorreccionResponseDTO dto = alertaCorreccionService.notificarErrorDocente(
                    docenteId, request, authentication != null ? authentication.getName() : null);
            return ResponseEntity.status(HttpStatus.CREATED).body(dto);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getDefaultMessage() != null ? err.getDefaultMessage() : err.getField() + " inválido")
                .findFirst()
                .orElse("Solicitud inválida. Debe seleccionar un campo válido existente.");
        return ResponseEntity.badRequest().body(new ErrorResponse(message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadableMessage(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "Valor de campo inválido. Debe seleccionar un campo válido existente del docente."));
    }
}
