package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.error.ErrorResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@RestController
@RequestMapping("/api/usuarios/importar")
public class UsuarioImportController {

    private final UsuarioImportTemplateService templateService;
    private final UsuarioImportService importService;

    @Autowired
    public UsuarioImportController(
            UsuarioImportTemplateService templateService,
            UsuarioImportService importService) {
        this.templateService = templateService;
        this.importService = importService;
    }

    @GetMapping("/plantilla")
    @PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> descargarPlantilla(
            @RequestParam(defaultValue = "xlsx") String formato,
            Authentication authentication) {
        try {
            ImportTemplateFormat templateFormat = ImportTemplateFormat.fromString(formato);
            boolean includeAllRoles = hasAdminGlobalAuthority(resolveAuthentication(authentication));

            byte[] content = templateService.generateTemplate(includeAllRoles, templateFormat);
            String filename = "plantilla_importacion_usuarios." + templateFormat.getExtension();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(Objects.requireNonNull(templateFormat.getMediaType()));
            headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
            headers.set(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION);

            return ResponseEntity.ok()
                    .headers(headers)
                    .body(content);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(
                            e.getMessage() != null ? e.getMessage() : "Error al generar la plantilla Excel"));
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> importarUsuarios(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean soloValidar,
            Authentication authentication) {
        try {
            Authentication effectiveAuth = resolveAuthentication(authentication);
            String authUsername = effectiveAuth != null ? effectiveAuth.getName() : null;
            boolean isAdminGlobal = hasAdminGlobalAuthority(effectiveAuth);

            UsuarioImportResultDTO result = importService.importarUsuarios(
                    file, authUsername, isAdminGlobal, soloValidar);

            if (!result.isExitoso()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .body(result);
            }

            HttpStatus successStatus = soloValidar ? HttpStatus.OK : HttpStatus.CREATED;
            return ResponseEntity.status(successStatus)
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(result);
        } catch (ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode())
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(
                            e.getMessage() != null ? e.getMessage() : "Error interno al importar usuarios"));
        }
    }

    private Authentication resolveAuthentication(Authentication authentication) {
        if (authentication != null) {
            return authentication;
        }
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private boolean hasAdminGlobalAuthority(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String role = authority.getAuthority();
            if (role == null) {
                continue;
            }
            if (role.equalsIgnoreCase("ROLE_ADMIN_GLOBAL")
                    || role.equalsIgnoreCase("ROLE_ADMINISTRADOR_GLOBAL")) {
                return true;
            }
        }
        return false;
    }
}
