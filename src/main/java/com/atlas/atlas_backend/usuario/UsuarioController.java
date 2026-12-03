package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.auth.AuthService;
import com.atlas.atlas_backend.error.ErrorResponse;
import com.atlas.atlas_backend.export.ExportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    @Autowired
    private AuthService authService;

    @Autowired
    private AdminGlobalService adminGlobalService;

    @Autowired
    private AdminUnidadService adminUnidadService;

    @Autowired
    private AuditorService auditorService;

    @Autowired
    private DocenteService docenteService;

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AdminGlobalRepository adminGlobalRepository;

    @Autowired
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    private AuditorRepository auditorRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private ExportService exportService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('AUDITOR')")
    public ResponseEntity<org.springframework.data.domain.Page<UsuarioListDTO>> getUsuarios(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String rol,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        String cleanSearch = (search != null && search.trim().isEmpty()) ? null
                : (search != null ? search.trim() : null);
        String cleanRol = (rol != null && rol.trim().isEmpty()) ? null : (rol != null ? rol.trim() : null);

        int safePage = Math.max(page, 0);
        int safeSize = size > 0 ? size : 20;
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(safePage, safeSize);
        org.springframework.data.domain.Page<Usuario> usuariosPage = usuarioRepository.searchUsuarios(cleanSearch,
                cleanRol, pageable);

        org.springframework.data.domain.Page<UsuarioListDTO> dtoPage = usuariosPage.map(this::toUsuarioListDTO);

        return ResponseEntity.ok(dtoPage);
    }

    @GetMapping("/exportar")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('AUDITOR')")
    public ResponseEntity<?> exportUsuarios(
            @RequestParam(defaultValue = "xlsx") String formato,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String rol,
            @RequestParam(required = false) List<String> filtros) {
        try {
            String cleanSearch = (search != null && search.trim().isEmpty()) ? null
                    : (search != null ? search.trim() : null);
            String cleanRol = (rol != null && rol.trim().isEmpty()) ? null : (rol != null ? rol.trim() : null);

            org.springframework.data.domain.Page<Usuario> usuariosPage = usuarioRepository.searchUsuarios(
                    cleanSearch, cleanRol, org.springframework.data.domain.Pageable.unpaged());

            List<String> headers = List.of(
                    "Usuario", "Apellido", "Nombre", "Correo", "Rol", "Cargo", "Unidad", "DNI", "Legajo", "Activo");

            List<List<String>> rows = usuariosPage.getContent().stream()
                    .map(this::toUsuarioListDTO)
                    .map(u -> List.of(
                            u.getUsername() != null ? u.getUsername() : "",
                            u.getApellido() != null ? u.getApellido() : "",
                            u.getNombre() != null ? u.getNombre() : "",
                            u.getCorreo() != null ? u.getCorreo() : "",
                            u.getRol() != null ? u.getRol() : "",
                            u.getCargo() != null ? u.getCargo() : "",
                            u.getUnidad() != null ? u.getUnidad() : "",
                            u.getDni() != null ? u.getDni() : "",
                            u.getLegajo() != null ? String.valueOf(u.getLegajo()) : "",
                            Boolean.TRUE.equals(u.getActivo()) ? "Sí" : "No"))
                    .toList();

            return exportService.buildExportResponse("listado_usuarios", "Listado de Usuarios", headers, rows, formato,
                    filtros);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    private static final java.time.format.DateTimeFormatter HISTORIAL_DATE_FMT = java.time.format.DateTimeFormatter
            .ofPattern("dd/MM/yyyy");
    private static final java.time.format.DateTimeFormatter HISTORIAL_DATETIME_FMT = java.time.format.DateTimeFormatter
            .ofPattern("dd/MM/yyyy HH:mm");

    @GetMapping("/historial")
    @PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD', 'AUDITOR')")
    public ResponseEntity<org.springframework.data.domain.Page<UsuarioHistorialDTO>> getHistorialUsuarios(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String rol,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer unidadId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            org.springframework.security.core.Authentication authentication) {
        int safePage = Math.max(page, 0);
        int safeSize = size > 0 ? size : 20;
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(safePage, safeSize);
        String authUsername = resolveAuthUsername(authentication);
        org.springframework.data.domain.Page<UsuarioHistorialDTO> result = usuarioService.consultarHistorialUsuarios(
                search, rol, estado, unidadId, pageable, authUsername);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/historial/exportar")
    @PreAuthorize("hasAnyRole('ADMIN_GLOBAL', 'ADMINISTRADOR_GLOBAL', 'ADMIN_UNIDAD', 'ADMINISTRADOR_DE_UNIDAD', 'ADMIN_DE_UNIDAD', 'AUDITOR')")
    public ResponseEntity<?> exportHistorialUsuarios(
            @RequestParam(defaultValue = "xlsx") String formato,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String rol,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer unidadId,
            @RequestParam(required = false) List<String> filtros,
            org.springframework.security.core.Authentication authentication) {
        try {
            String authUsername = resolveAuthUsername(authentication);
            List<UsuarioHistorialDTO> items = usuarioService.obtenerHistorialUsuariosParaExportar(
                    search, rol, estado, unidadId, authUsername);

            List<String> headers = List.of(
                    "Apellido y Nombre", "Estado", "Fecha de Creación", "Rol", "Cargo", "Unidad", "Último Acceso");

            List<List<String>> rows = items.stream()
                    .map(u -> List.of(
                            u.getApellidoYNombre() != null ? u.getApellidoYNombre() : "",
                            u.getEstado() != null ? u.getEstado() : "",
                            u.getFechaCreacion() != null ? u.getFechaCreacion().format(HISTORIAL_DATE_FMT) : "",
                            u.getRol() != null ? u.getRol() : "",
                            u.getCargo() != null ? u.getCargo() : "",
                            u.getUnidad() != null ? u.getUnidad() : "",
                            u.getUltimoAcceso() != null ? u.getUltimoAcceso().format(HISTORIAL_DATETIME_FMT) : ""))
                    .toList();

            return exportService.buildExportResponse("historial_usuarios", "Historial de Usuarios", headers, rows,
                    formato, filtros);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                    .body(new ErrorResponse(e.getMessage()));
        } catch (org.springframework.web.server.ResponseStatusException e) {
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

    private UsuarioListDTO toUsuarioListDTO(Usuario u) {
        UsuarioListDTO dto = new UsuarioListDTO();
        dto.setId(u.getId());
        dto.setUsuarioId(u.getId());
        dto.setUsername(u.getUsername());
        dto.setNombre(u.getNombre());
        dto.setApellido(u.getApellido());
        dto.setCorreo(u.getCorreo());
        dto.setActivo(u.getActivo());
        dto.setRol(u.getRol() != null ? u.getRol().getNombre() : null);

        adminGlobalRepository.findById(Objects.requireNonNull(u.getId())).ifPresent(ag -> {
            if (ag.getCargoNombre() != null) {
                dto.setCargo(ag.getCargoNombre().name());
            }
        });

        adminUnidadRepository.findById(Objects.requireNonNull(u.getId())).ifPresent(au -> {
            if (au.getCargoNombre() != null) {
                dto.setCargo(au.getCargoNombre().name());
            }
            if (au.getUnidad() != null) {
                dto.setUnidad(au.getUnidad().getUnidadNombre());
            }
        });

        auditorRepository.findById(Objects.requireNonNull(u.getId())).ifPresent(aud -> {
            if (aud.getCargoNombre() != null) {
                dto.setCargo(aud.getCargoNombre().name());
            }
        });

        docenteRepository.findById(Objects.requireNonNull(u.getId())).ifPresent(doc -> {
            if (doc.getDni() != null) {
                dto.setDni(String.valueOf(doc.getDni()));
            }
            dto.setEstado(doc.getEstado());
            dto.setLegajo(doc.getLegajo());
        });

        return dto;
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getCurrentUserProfile(org.springframework.security.core.Authentication authentication) {
        try {
            String authUsername = resolveAuthUsername(authentication);
            if (authUsername == null || authUsername.isBlank()) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(new ErrorResponse("Usuario no autenticado"));
            }
            return ResponseEntity.ok(usuarioService.obtenerPerfilActual(authUsername));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage() != null ? e.getMessage() : "Error interno del servidor"));
        }
    }

    private String resolveAuthUsername(org.springframework.security.core.Authentication authentication) {
        String authUsername = authentication != null ? authentication.getName() : null;
        if (authUsername == null) {
            org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                    .getContext().getAuthentication();
            if (auth != null) {
                authUsername = auth.getName();
            }
        }
        return authUsername;
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('AUDITOR')")
    public ResponseEntity<?> getUsuarioById(@PathVariable @NonNull Integer id) {
        return usuarioRepository.findById(id).map(u -> {
            java.util.Map<String, Object> map = new java.util.HashMap<>();
            map.put("id", u.getId());
            map.put("usuarioId", u.getId());
            map.put("username", u.getUsername());
            map.put("nombre", u.getNombre());
            map.put("apellido", u.getApellido());
            map.put("correo", u.getCorreo());
            map.put("emailInstitucional", u.getCorreo());
            map.put("activo", u.getActivo());
            map.put("rol", u.getRol() != null ? u.getRol().getNombre() : null);

            List<String> telefonos = safeCopyTelefonos(u.getTelefonosUsuario());
            map.put("telefonos", telefonos);
            if (u.getFechaCreacion() != null) {
                String fechaStr = u.getFechaCreacion().toString();
                map.put("fechaCreacion", fechaStr);
                map.put("fechaIngreso", fechaStr);
            }

            adminGlobalRepository.findById(id).ifPresent(ag -> {
                if (ag.getCargoNombre() != null) {
                    map.put("cargo", ag.getCargoNombre().name());
                    map.put("cargoNombre", ag.getCargoNombre().name());
                }
            });

            adminUnidadRepository.findById(id).ifPresent(au -> {
                if (au.getCargoNombre() != null) {
                    map.put("cargo", au.getCargoNombre().name());
                    map.put("cargoNombre", au.getCargoNombre().name());
                    map.put("cargoLabel", au.getCargoNombre().getLabel());
                }
                if (au.getUnidad() != null) {
                    map.put("unidadId", au.getUnidad().getUnidadId());
                    map.put("unidad", au.getUnidad().getUnidadNombre());
                    map.put("unidadNombre", au.getUnidad().getUnidadNombre());
                    if (au.getUnidad().getTipoUnidad() != null) {
                        map.put("dependencia", au.getUnidad().getTipoUnidad().getId());
                        map.put("tipoUnidadId", au.getUnidad().getTipoUnidad().getId());
                        map.put("tipoUnidadNombre", au.getUnidad().getTipoUnidad().getTipoUnidadNombre());
                    }
                }
            });

            auditorRepository.findById(id).ifPresent(aud -> {
                if (aud.getCargoNombre() != null) {
                    map.put("cargo", aud.getCargoNombre().name());
                    map.put("cargoNombre", aud.getCargoNombre().name());
                }
            });

            docenteRepository.findById(id).ifPresent(doc -> {
                if (doc.getDni() != null) {
                    map.put("dni", String.valueOf(doc.getDni()));
                }
                if (doc.getCuil() != null) {
                    map.put("cuil", String.valueOf(doc.getCuil()));
                }
                if (doc.getTipoDni() != null) {
                    map.put("tipoDni", doc.getTipoDni());
                }
                if (doc.getDomicilio() != null) {
                    map.put("domicilio", doc.getDomicilio());
                }
                if (doc.getEmailInstitucional() != null) {
                    map.put("emailInstitucional", doc.getEmailInstitucional());
                }
                if (doc.getFechaIngreso() != null) {
                    map.put("fechaIngreso", doc.getFechaIngreso().toString());
                }
                if (doc.getAntigPrevia() != null) {
                    map.put("antigPrevia", doc.getAntigPrevia());
                }
                if (telefonos.isEmpty()) {
                    List<String> docTelefonos = safeCopyTelefonos(doc.getTelefonos());
                    if (!docTelefonos.isEmpty()) {
                        map.put("telefonos", docTelefonos);
                    }
                }
            });

            return ResponseEntity.ok((Object) map);
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping({ "/generar-password", "/generar-contrasenia" })
    public ResponseEntity<?> generarPassword() {
        // Genera una contraseña aleatoria y segura
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%^&*()-_=+";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder contrasenia = new StringBuilder(12);
        for (int i = 0; i < 12; i++) {
            contrasenia.append(chars.charAt(random.nextInt(chars.length())));
        }
        return ResponseEntity.ok(java.util.Map.of("password", contrasenia.toString()));
    }

    @PostMapping("/{userId}/reset-password")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')") // Or equivalent check
    public ResponseEntity<?> adminResetPassword(@PathVariable @NonNull Integer userId) {
        try {
            authService.adminResetPassword(userId);
            return ResponseEntity
                    .ok(java.util.Map.of("message", "Contraseña generada con éxito para usuario " + userId + "."));
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg.contains("inactive")) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(msg));
            } else if (msg.contains("User not found")) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse(msg));
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(msg));
        }
    }

    @PostMapping("/admin-global")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')")
    public ResponseEntity<?> registrarAdminGlobal(@Valid @RequestBody AdminGlobalRequest request) {
        try {
            StringBuilder warningMessage = new StringBuilder();
            AdminGlobal user = adminGlobalService.registrarAdminGlobal(request, warningMessage);

            if (warningMessage.length() > 0) {
                return ResponseEntity.status(HttpStatus.CREATED)
                        .body(java.util.Map.of("message", "Usuario registrado, pero: " + warningMessage.toString(),
                                "usuario", buildAdminGlobalMap(user)));
            }
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(java.util.Map.of("message", "Administrador Global registrado exitosamente", "usuario",
                            buildAdminGlobalMap(user)));
        } catch (Exception e) {
            if (e.getMessage().contains("ya existe")) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @PutMapping("/admin-global/{id}")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL')")
    public ResponseEntity<?> modificarAdminGlobal(
            @PathVariable @NonNull Integer id,
            @Valid @RequestBody AdminGlobalUpdateRequest request,
            org.springframework.security.core.Authentication authentication) {
        try {
            String authUsername = authentication != null ? authentication.getName() : null;
            if (authUsername == null) {
                org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                        .getContext().getAuthentication();
                if (auth != null) {
                    authUsername = auth.getName();
                }
            }

            AdminGlobal updatedAdmin = adminGlobalService.modificarAdminGlobal(id, request, authUsername);
            java.util.Map<String, Object> response = new java.util.HashMap<>();
            response.put("message", "Administrador Global modificado exitosamente");
            response.put("usuario", buildAdminGlobalMap(updatedAdmin));
            return ResponseEntity.ok(response);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage() != null ? e.getMessage() : "Error interno del servidor"));
        }
    }

    @PutMapping("/admin-unidad/{id}")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL') or hasRole('ADMIN_UNIDAD') or hasRole('ADMINISTRADOR_DE_UNIDAD') or hasRole('ADMIN_DE_UNIDAD')")
    public ResponseEntity<?> modificarAdminUnidad(
            @PathVariable @NonNull Integer id,
            @Valid @RequestBody AdminUnidadUpdateRequest request,
            org.springframework.security.core.Authentication authentication) {
        try {
            String authUsername = authentication != null ? authentication.getName() : null;
            if (authUsername == null) {
                org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                        .getContext().getAuthentication();
                if (auth != null) {
                    authUsername = auth.getName();
                }
            }

            AdminUnidad updatedAdmin = adminUnidadService.modificarAdminUnidad(id, request, authUsername);
            java.util.Map<String, Object> response = new java.util.HashMap<>();
            response.put("message", "Administrador de Unidad modificado exitosamente");
            response.put("usuario", buildAdminUnidadMap(updatedAdmin));
            return ResponseEntity.ok(response);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage() != null ? e.getMessage() : "Error interno del servidor"));
        }
    }

    @PutMapping("/auditor/{id}")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL')")
    public ResponseEntity<?> modificarAuditor(
            @PathVariable @NonNull Integer id,
            @Valid @RequestBody AuditorUpdateRequest request,
            org.springframework.security.core.Authentication authentication) {
        try {
            String authUsername = authentication != null ? authentication.getName() : null;
            if (authUsername == null) {
                org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                        .getContext().getAuthentication();
                if (auth != null) {
                    authUsername = auth.getName();
                }
            }

            Auditor updatedAuditor = auditorService.modificarAuditor(id, request, authUsername);
            java.util.Map<String, Object> response = new java.util.HashMap<>();
            response.put("message", "Auditor modificado exitosamente");
            response.put("usuario", buildAuditorMap(updatedAuditor));
            return ResponseEntity.ok(response);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage() != null ? e.getMessage() : "Error interno del servidor"));
        }
    }

    @PatchMapping("/{id}/baja")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMINISTRADOR_GLOBAL')")
    public ResponseEntity<?> darDeBajaUsuario(
            @PathVariable @NonNull Integer id,
            org.springframework.security.core.Authentication authentication) {
        try {
            String authUsername = authentication != null ? authentication.getName() : null;
            if (authUsername == null) {
                org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
                        .getContext().getAuthentication();
                if (auth != null) {
                    authUsername = auth.getName();
                }
            }

            java.util.Map<String, Object> response = usuarioService.darDeBajaUsuario(id, authUsername);
            return ResponseEntity.ok(response);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            String msg = e.getReason() != null ? e.getReason() : e.getMessage();
            return ResponseEntity.status(e.getStatusCode()).body(new ErrorResponse(msg));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage() != null ? e.getMessage() : "Error interno del servidor"));
        }
    }

    @GetMapping("/admin-global/cargos")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')")
    public ResponseEntity<CargoAdminGlobal[]> getCargosAdminGlobal() {
        return ResponseEntity.ok(CargoAdminGlobal.values());
    }

    @GetMapping("/admin-unidad/cargos")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')")
    public ResponseEntity<java.util.List<java.util.Map<String, String>>> getCargosAdminUnidad() {
        java.util.List<java.util.Map<String, String>> cargos = java.util.Arrays.stream(CargoAdminUnidad.values())
                .map(c -> java.util.Map.of(
                        "value", c.name(),
                        "nombre", c.getLabel(),
                        "label", c.getLabel()))
                .toList();
        return ResponseEntity.ok(cargos);
    }

    @GetMapping("/auditor/cargos")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')")
    public ResponseEntity<java.util.List<java.util.Map<String, String>>> getCargosAuditor() {
        java.util.List<java.util.Map<String, String>> cargos = java.util.Arrays.stream(CargoAuditor.values())
                .map(c -> java.util.Map.of(
                        "value", c.name(),
                        "nombre", c.getLabel(),
                        "label", c.getLabel()))
                .toList();
        return ResponseEntity.ok(cargos);
    }

    @GetMapping("/docente/tipos-dni")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD')")
    public ResponseEntity<java.util.List<java.util.Map<String, String>>> getTiposDniDocente() {
        java.util.List<java.util.Map<String, String>> tipos = java.util.Arrays.stream(TipoDni.values())
                .map(t -> java.util.Map.of(
                        "value", t.name(),
                        "nombre", t.getLabel(),
                        "label", t.getLabel()))
                .toList();
        return ResponseEntity.ok(tipos);
    }

    @PostMapping("/admin-unidad")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')")
    public ResponseEntity<?> registrarAdminUnidad(@Valid @RequestBody AdminUnidadRequest request) {
        try {
            StringBuilder warningMessage = new StringBuilder();
            AdminUnidad user = adminUnidadService.registrarAdminUnidad(request, warningMessage);

            if (warningMessage.length() > 0) {
                return ResponseEntity.status(HttpStatus.CREATED)
                        .body(java.util.Map.of("message", "Usuario registrado, pero: " + warningMessage.toString(),
                                "usuario", buildAdminUnidadMap(user)));
            }
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(java.util.Map.of("message", "Administrador de Unidad registrado exitosamente", "usuario",
                            buildAdminUnidadMap(user)));
        } catch (Exception e) {
            e.printStackTrace();
            if (e.getMessage() != null && e.getMessage().contains("ya existe")) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
            }
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(msg));
        }
    }

    @PostMapping("/auditor")
    @PreAuthorize("hasRole('ADMIN_GLOBAL')")
    public ResponseEntity<?> registrarAuditor(@Valid @RequestBody AuditorRequest request) {
        try {
            StringBuilder warningMessage = new StringBuilder();
            Auditor user = auditorService.registrarAuditor(request, warningMessage);

            if (warningMessage.length() > 0) {
                return ResponseEntity.status(HttpStatus.CREATED)
                        .body(java.util.Map.of("message", "Usuario registrado, pero: " + warningMessage.toString(),
                                "usuario", user));
            }
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(java.util.Map.of("message", "Auditor registrado exitosamente", "usuario", user));
        } catch (Exception e) {
            if (e.getMessage().contains("ya existe")) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
            }
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(e.getMessage()));
        }
    }

    @PostMapping("/docente")
    @PreAuthorize("hasRole('ADMIN_GLOBAL') or hasRole('ADMIN_UNIDAD')")
    public ResponseEntity<?> registrarDocente(@Valid @RequestBody DocenteRequest request) {
        try {
            StringBuilder warningMessage = new StringBuilder();
            Docente user = docenteService.registrarDocente(request, warningMessage);

            if (warningMessage.length() > 0) {
                return ResponseEntity.status(HttpStatus.CREATED)
                        .body(java.util.Map.of("message", "Usuario registrado, pero: " + warningMessage.toString(),
                                "usuario", user));
            }
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(java.util.Map.of("message", "Docente registrado exitosamente", "usuario", user));
        } catch (Exception e) {
            e.printStackTrace();
            if (e.getMessage() != null && e.getMessage().contains("ya existe")) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(e.getMessage()));
            }
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ErrorResponse(msg));
        }
    }

    private List<String> safeCopyTelefonos(List<String> telefonos) {
        if (telefonos == null) {
            return new java.util.ArrayList<>();
        }
        try {
            return new java.util.ArrayList<>(telefonos);
        } catch (Exception e) {
            return new java.util.ArrayList<>();
        }
    }

    private java.util.Map<String, Object> buildAdminUnidadMap(AdminUnidad au) {
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        if (au == null) {
            return map;
        }
        map.put("id", au.getId());
        map.put("usuarioId", au.getId());
        map.put("username", au.getUsername());
        map.put("nombre", au.getNombre());
        map.put("apellido", au.getApellido());
        map.put("correo", au.getCorreo());
        map.put("emailInstitucional", au.getCorreo());
        map.put("activo", au.getActivo());
        map.put("telefonos", safeCopyTelefonos(au.getTelefonosUsuario()));
        if (au.getFechaCreacion() != null) {
            String fechaStr = au.getFechaCreacion().toString();
            map.put("fechaCreacion", fechaStr);
            map.put("fechaIngreso", fechaStr);
        }
        if (au.getRol() != null) {
            map.put("rol", au.getRol().getNombre());
        }
        if (au.getCargoNombre() != null) {
            map.put("cargoNombre", au.getCargoNombre().name());
            map.put("cargo", au.getCargoNombre().name());
            map.put("cargoLabel", au.getCargoNombre().getLabel());
        }
        if (au.getUnidad() != null) {
            map.put("unidadId", au.getUnidad().getUnidadId());
            map.put("unidad", au.getUnidad().getUnidadNombre());
            map.put("unidadNombre", au.getUnidad().getUnidadNombre());
            try {
                if (au.getUnidad().getTipoUnidad() != null) {
                    map.put("tipoUnidadId", au.getUnidad().getTipoUnidad().getId());
                    map.put("dependencia", au.getUnidad().getTipoUnidad().getId());
                    map.put("tipoUnidadNombre", au.getUnidad().getTipoUnidad().getTipoUnidadNombre());
                }
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    private java.util.Map<String, Object> buildAdminGlobalMap(AdminGlobal ag) {
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        if (ag == null) {
            return map;
        }
        map.put("id", ag.getId());
        map.put("usuarioId", ag.getId());
        map.put("username", ag.getUsername());
        map.put("nombre", ag.getNombre());
        map.put("apellido", ag.getApellido());
        map.put("correo", ag.getCorreo());
        map.put("emailInstitucional", ag.getCorreo());
        map.put("activo", ag.getActivo());
        map.put("telefonos", safeCopyTelefonos(ag.getTelefonosUsuario()));
        if (ag.getFechaCreacion() != null) {
            String fechaStr = ag.getFechaCreacion().toString();
            map.put("fechaCreacion", fechaStr);
            map.put("fechaIngreso", fechaStr);
        }
        if (ag.getRol() != null) {
            map.put("rol", ag.getRol().getNombre());
        }
        if (ag.getCargoNombre() != null) {
            map.put("cargoNombre", ag.getCargoNombre().name());
            map.put("cargo", ag.getCargoNombre().name());
        }
        return map;
    }

    private java.util.Map<String, Object> buildAuditorMap(Auditor aud) {
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        if (aud == null) {
            return map;
        }
        map.put("id", aud.getId());
        map.put("usuarioId", aud.getId());
        map.put("username", aud.getUsername());
        map.put("nombre", aud.getNombre());
        map.put("apellido", aud.getApellido());
        map.put("correo", aud.getCorreo());
        map.put("activo", aud.getActivo());
        if (aud.getRol() != null) {
            map.put("rol", aud.getRol().getNombre());
        }
        if (aud.getCargoNombre() != null) {
            map.put("cargoNombre", aud.getCargoNombre().name());
            map.put("cargo", aud.getCargoNombre().name());
        }
        return map;
    }

}
