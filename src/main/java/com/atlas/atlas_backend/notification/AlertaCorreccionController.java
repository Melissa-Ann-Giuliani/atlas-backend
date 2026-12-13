package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.error.ErrorResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.NonNull;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/alertas-correccion")
public class AlertaCorreccionController {

    private final AlertaCorreccionService alertaCorreccionService;

    public AlertaCorreccionController(AlertaCorreccionService alertaCorreccionService) {
        this.alertaCorreccionService = alertaCorreccionService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> listarAlertas(
            @RequestParam(required = false) EstadoAlertaCorreccion estado,
            @RequestParam(required = false) Integer docenteId,
            @RequestParam(required = false) Integer unidadId,
            @PageableDefault(size = 20) @NonNull Pageable pageable,
            Authentication authentication) {
        try {
            Page<AlertaCorreccionResponseDTO> result = alertaCorreccionService.listarAlertas(
                    estado,
                    docenteId,
                    unidadId,
                    pageable,
                    authentication != null ? authentication.getName() : null);
            return ResponseEntity.ok(result);
        } catch (AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> actualizarEstado(
            @PathVariable @NonNull Integer id,
            @Valid @RequestBody ActualizarEstadoAlertaRequest request,
            Authentication authentication) {
        try {
            AlertaCorreccionResponseDTO result = alertaCorreccionService.actualizarEstado(
                    id,
                    request.getEstado(),
                    authentication != null ? authentication.getName() : null);
            return ResponseEntity.ok(result);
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
                .orElse("Solicitud inválida.");
        return ResponseEntity.badRequest().body(new ErrorResponse(message));
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
    public ResponseEntity<ErrorResponse> handleInvalidParameter(Exception ex) {
        return ResponseEntity.badRequest().body(new ErrorResponse(
                "Parámetro o estado inválido. Valores permitidos: PENDIENTE, RESUELTA, DESCARTADA."));
    }
}
