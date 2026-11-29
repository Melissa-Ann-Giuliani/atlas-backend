package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.cambio.TipoOperacion;
import com.atlas.atlas_backend.notification.EmailService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.unidad.UnidadRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class AdminUnidadService {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private UnidadRepository unidadRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailService emailService;

    @Autowired
    private com.atlas.atlas_backend.cambio.CambioService cambioService;

    @Transactional
    public AdminUnidad registrarAdminUnidad(AdminUnidadRequest request, StringBuilder warningMessage) throws Exception {
        if (usuarioRepository.findByUsername(request.getUsername()).isPresent()) {
            throw new Exception("Username ya existe");
        }

        if (usuarioRepository.existsByCorreo(request.getCorreo())) {
            throw new Exception("Correo ya existe");
        }

        Rol adminUnidadRol = rolRepository.findByNombre("Administrador de Unidad")
                .or(() -> rolRepository.findByNombre("ADMIN_UNIDAD"))
                .orElseThrow(() -> new Exception("Rol Administrador de Unidad no encontrado"));

        Integer unidadId = request.getUnidadId();
        if (unidadId == null) {
            throw new Exception("El ID de la unidad no puede ser nulo");
        }

        Unidad unidad = unidadRepository.findById(unidadId)
                .orElseThrow(() -> new Exception("Unidad no encontrada"));

        String provisionalPassword = UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        AdminUnidad adminUnidad = new AdminUnidad();
        adminUnidad.setUsername(request.getUsername());
        adminUnidad.setContrasenia(passwordEncoder.encode(provisionalPassword));
        adminUnidad.setCorreo(request.getCorreo());
        adminUnidad.setApellido(request.getApellido());
        adminUnidad.setNombre(request.getNombre());
        adminUnidad.setCargoNombre(request.getCargoNombre());
        adminUnidad.setUnidad(unidad);
        adminUnidad.setActivo(true);
        adminUnidad.setDebeCambiarContrasenia(true);
        adminUnidad.setFechaReset(LocalDateTime.now());
        adminUnidad.setRol(adminUnidadRol);

        AdminUnidad savedUser = adminUnidadRepository.save(adminUnidad);
        if (cambioService != null) {
            cambioService.registrarCambio("admin_de_unidad", "registro", null, savedUser.getUsername(),
                    TipoOperacion.ALTA, null, savedUser, unidad);
        }

        try {
            emailService.sendWelcomeAdminUnidad(savedUser.getCorreo(), provisionalPassword);
        } catch (Exception e) {
            if (warningMessage != null) {
                warningMessage.append("El usuario fue creado, pero falló el envío del correo de bienvenida.");
            }
        }

        return savedUser;
    }

    @Transactional
    public AdminUnidad modificarAdminUnidad(@NonNull Integer id, AdminUnidadUpdateRequest request,
            String authUsername) {
        Usuario usuarioResponsable = usuarioRepository.findByUsername(authUsername)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario autenticado no encontrado"));

        AdminUnidad adminUnidad = adminUnidadRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Administrador de Unidad no encontrado"));

        if (isAdminUnidadRole(usuarioResponsable)) {
            if (!Objects.equals(usuarioResponsable.getId(), id)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "No tiene permisos para modificar el perfil de otro usuario");
            }
            Integer unidadActualId = adminUnidad.getUnidad() != null ? adminUnidad.getUnidad().getUnidadId() : null;
            if (unidadActualId != null && request.getUnidadId() != null
                    && !Objects.equals(unidadActualId, request.getUnidadId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "No tiene permisos para cambiar su propia unidad académica");
            }
        }

        String nuevoUsername = request.getUsername() != null ? request.getUsername().trim() : null;
        String nuevoCorreo = request.getCorreo() != null ? request.getCorreo().trim() : null;

        if (nuevoUsername != null && !nuevoUsername.equalsIgnoreCase(adminUnidad.getUsername())) {
            Optional<Usuario> existingUser = usuarioRepository.findByUsername(nuevoUsername);
            if (existingUser.isPresent() && !Objects.equals(existingUser.get().getId(), id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El nombre de usuario ya se encuentra en uso");
            }
        }

        if (nuevoCorreo != null && !nuevoCorreo.equalsIgnoreCase(adminUnidad.getCorreo())) {
            if (usuarioRepository.existsByCorreoAndIdNot(nuevoCorreo, id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo electrónico ya se encuentra en uso");
            }
        }

        Integer nuevaUnidadId = request.getUnidadId();
        if (nuevaUnidadId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La unidad es obligatoria");
        }

        Unidad nuevaUnidad = unidadRepository.findById(nuevaUnidadId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unidad no encontrada"));

        // Auditar diferencias en cambios
        cambioService.registrarCambio("admin_de_unidad", "username", adminUnidad.getUsername(), nuevoUsername,
                TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);
        cambioService.registrarCambio("admin_de_unidad", "nombre", adminUnidad.getNombre(), request.getNombre(),
                TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);
        cambioService.registrarCambio("admin_de_unidad", "apellido", adminUnidad.getApellido(), request.getApellido(),
                TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);
        cambioService.registrarCambio("admin_de_unidad", "correo", adminUnidad.getCorreo(), nuevoCorreo,
                TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);
        cambioService.registrarCambio("admin_de_unidad", "cargo_ad_nombre", adminUnidad.getCargoNombre(),
                request.getCargoNombre(), TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);
        cambioService.registrarCambio("admin_de_unidad", "unidad_id",
                adminUnidad.getUnidad() != null ? adminUnidad.getUnidad().getUnidadId() : null, nuevaUnidadId,
                TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);

        // Aplicar cambios
        Integer anteriorUnidadId = adminUnidad.getUnidad() != null ? adminUnidad.getUnidad().getUnidadId() : null;
        boolean unidadCambio = !Objects.equals(anteriorUnidadId, nuevaUnidadId);

        adminUnidad.setUsername(nuevoUsername);
        adminUnidad.setNombre(request.getNombre() != null ? request.getNombre().trim() : null);
        adminUnidad.setApellido(request.getApellido() != null ? request.getApellido().trim() : null);
        adminUnidad.setCorreo(nuevoCorreo);
        adminUnidad.setCargoNombre(request.getCargoNombre());
        adminUnidad.setUnidad(nuevaUnidad);

        if (request.getTelefonos() != null) {
            java.util.List<String> telefonosSanitizados = sanitizeTelefonos(request.getTelefonos());
            String anteriores = adminUnidad.getTelefonosUsuario() != null
                    ? String.join(", ", adminUnidad.getTelefonosUsuario())
                    : "";
            String nuevos = String.join(", ", telefonosSanitizados);
            cambioService.registrarCambio("admin_de_unidad", "telefonos", anteriores, nuevos,
                    TipoOperacion.MODIFICACION, usuarioResponsable, adminUnidad, nuevaUnidad);
            adminUnidad.setTelefonosUsuario(telefonosSanitizados);
        }

        if (unidadCambio) {
            adminUnidad.incrementTokenVersion();
        }

        return adminUnidadRepository.save(adminUnidad);
    }

    private boolean isAdminUnidadRole(Usuario usuario) {
        if (usuario == null) {
            return false;
        }
        if (usuario instanceof AdminUnidad) {
            return true;
        }
        if (usuario.getRol() == null || usuario.getRol().getNombre() == null) {
            return false;
        }
        String rolNombre = usuario.getRol().getNombre().trim();
        return rolNombre.equalsIgnoreCase("Admin de unidad")
                || rolNombre.equalsIgnoreCase("Administrador de Unidad")
                || rolNombre.equalsIgnoreCase("ADMIN_UNIDAD")
                || rolNombre.equalsIgnoreCase("ADMIN_DE_UNIDAD")
                || rolNombre.equalsIgnoreCase("ADMINISTRADOR_DE_UNIDAD");
    }

    private java.util.List<String> sanitizeTelefonos(java.util.List<String> telefonos) {
        java.util.LinkedHashSet<String> cleaned = new java.util.LinkedHashSet<>();
        for (String tel : telefonos) {
            if (tel == null) {
                continue;
            }
            String trimmed = tel.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.length() > 20) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Cada teléfono no puede superar los 20 caracteres");
            }
            cleaned.add(trimmed);
        }
        return new java.util.ArrayList<>(cleaned);
    }
}
