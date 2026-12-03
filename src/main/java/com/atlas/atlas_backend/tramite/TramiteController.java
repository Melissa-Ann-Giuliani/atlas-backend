package com.atlas.atlas_backend.tramite;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/tramites")
public class TramiteController {

    private final TramiteService tramiteService;

    public TramiteController(TramiteService tramiteService) {
        this.tramiteService = tramiteService;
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
}
