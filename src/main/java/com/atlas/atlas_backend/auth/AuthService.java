package com.atlas.atlas_backend.auth;

import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.RolRepository;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.atlas.atlas_backend.notification.EmailService;
import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String PROVISIONAL_PASSWORD_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    private static final int PROVISIONAL_PASSWORD_LENGTH = 16;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private CustomUserDetailsService userDetailsService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailService emailService;

    @Autowired
    private com.atlas.atlas_backend.usuario.AdminUnidadRepository adminUnidadRepository;

    public AuthResponse authenticate(AuthRequest authRequest) throws Exception {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(authRequest.getUsername(), authRequest.getPassword()));
        } catch (DisabledException e) {
            throw new Exception("Account is inactive, please contact support.", e);
        } catch (org.springframework.security.core.AuthenticationException e) {
            throw new Exception("Invalid username or password", e);
        }

        Usuario usuario = usuarioRepository.findByUsername(authRequest.getUsername())
                .orElseThrow(() -> new Exception("User not found"));

        if (Boolean.TRUE.equals(usuario.getDebeCambiarContrasenia()) && usuario.getFechaReset() != null) {
            if (usuario.getFechaReset().plusHours(24).isBefore(LocalDateTime.now())) {
                throw new Exception("Provisional password has expired. Please request a new one.");
            }
        }

        final UserDetails userDetails = userDetailsService.loadUserByUsername(authRequest.getUsername());
        usuario.setUltimoAcceso(LocalDateTime.now());
        usuarioRepository.save(usuario);
        return buildAuthResponse(usuario, userDetails);
    }

    private AuthResponse buildAuthResponse(Usuario usuario, UserDetails userDetails) {
        java.util.Map<String, Object> extraClaims = new java.util.HashMap<>();
        extraClaims.put("tokenVersion", usuario.getTokenVersion() != null ? usuario.getTokenVersion() : 0);
        if (usuario.getId() != null) {
            extraClaims.put("id", usuario.getId());
            extraClaims.put("usuarioId", usuario.getId());
        }
        if (usuario.getNombre() != null) {
            extraClaims.put("nombre", usuario.getNombre());
        }
        if (usuario.getApellido() != null) {
            extraClaims.put("apellido", usuario.getApellido());
        }

        Integer unidadId = null;
        String unidadNombre = null;
        Integer tipoUnidadId = null;
        String tipoUnidadNombre = null;

        if (usuario.getId() != null) {
            java.util.Optional<com.atlas.atlas_backend.usuario.AdminUnidad> adminOpt = adminUnidadRepository.findById(usuario.getId().intValue());
            if (adminOpt.isPresent() && adminOpt.get().getUnidad() != null) {
                com.atlas.atlas_backend.unidad.Unidad u = adminOpt.get().getUnidad();
                unidadId = u.getUnidadId();
                unidadNombre = u.getUnidadNombre();
                extraClaims.put("unidadId", unidadId);
                extraClaims.put("unidadNombre", unidadNombre);

                if (u.getTipoUnidad() != null) {
                    tipoUnidadId = u.getTipoUnidad().getTipoUnidadId();
                    tipoUnidadNombre = u.getTipoUnidad().getTipoUnidadNombre();
                    extraClaims.put("tipoUnidadId", tipoUnidadId);
                    extraClaims.put("tipoUnidadNombre", tipoUnidadNombre);
                }
            }
        }

        final String jwt = jwtUtil.generateToken(userDetails, extraClaims);

        AuthResponse authResponse = new AuthResponse(jwt);
        authResponse.setUsername(usuario.getUsername());
        String roleStr = userDetails.getAuthorities().isEmpty() ? null : userDetails.getAuthorities().iterator().next().getAuthority();
        if (roleStr != null && roleStr.startsWith("ROLE_")) {
            roleStr = roleStr.substring(5);
        }
        authResponse.setRol(roleStr);
        authResponse.setUnidadId(unidadId);
        authResponse.setUnidadNombre(unidadNombre);
        authResponse.setTipoUnidadId(tipoUnidadId);
        authResponse.setTipoUnidadNombre(tipoUnidadNombre);
        authResponse.setDebeCambiarContrasenia(Boolean.TRUE.equals(usuario.getDebeCambiarContrasenia()));

        return authResponse;
    }

    public void register(RegisterRequest request) throws Exception {
        if (usuarioRepository.findByUsername(request.getUsername()).isPresent()) {
            throw new Exception("Username already exists");
        }

        Usuario newUsuario = new Usuario();
        newUsuario.setUsername(request.getUsername());
        newUsuario.setContrasenia(passwordEncoder.encode(request.getPassword()));
        newUsuario.setCorreo(request.getEmail());
        newUsuario.setNombre(request.getNombre());
        newUsuario.setApellido(request.getApellido());
        newUsuario.setActivo(true);

        // Assign a default role, usually "USER" (or ID 1). Assuming ID 1 exists or
        // fetching by name.
        Rol defaultRol = rolRepository.findById(1)
                .orElseThrow(() -> new Exception("Default role not found"));
        newUsuario.setRol(defaultRol);

        usuarioRepository.save(newUsuario);
    }

    public void resetPassword(String username, String correo) throws Exception {
        Usuario usuario = usuarioRepository.findByUsernameAndCorreo(username, correo)
                .orElseThrow(() -> new Exception("No account found matching the provided credentials."));

        if (!usuario.getActivo()) {
            throw new Exception("Account is inactive, please contact support.");
        }

        String provisionalPassword = generateProvisionalPassword();
        usuario.setContrasenia(passwordEncoder.encode(provisionalPassword));
        usuario.setDebeCambiarContrasenia(true);
        usuario.setFechaReset(LocalDateTime.now());
        usuario.incrementTokenVersion();

        usuarioRepository.save(usuario);
        emailService.sendProvisionalPassword(usuario.getCorreo(), provisionalPassword);
    }

    public AuthResponse renewToken(String token) throws Exception {
        io.jsonwebtoken.Claims claims = jwtUtil.parseAndValidateClaims(token);
        String username = claims.getSubject();
        Integer tokenVersion = jwtUtil.extractTokenVersion(claims);

        if (username == null || username.isBlank() || tokenVersion == null) {
            throw new IllegalArgumentException("Token inválido o expirado");
        }

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Token inválido o expirado"));

        if (!Boolean.TRUE.equals(usuario.getActivo())) {
            throw new IllegalArgumentException("Token inválido o expirado");
        }

        Integer currentVersion = usuario.getTokenVersion() != null ? usuario.getTokenVersion() : 0;
        if (!currentVersion.equals(tokenVersion)) {
            throw new IllegalArgumentException("Token inválido o expirado");
        }

        UserDetails userDetails = userDetailsService.loadUserByUsername(username);
        if (!userDetails.isEnabled()) {
            throw new IllegalArgumentException("Token inválido o expirado");
        }

        return buildAuthResponse(usuario, userDetails);
    }

    public void adminResetPassword(@NonNull Integer userId) throws Exception {
        Usuario usuario = usuarioRepository.findById(userId)
                .orElseThrow(() -> new Exception("User not found."));

        if (!usuario.getActivo()) {
            throw new Exception("Cannot reset password for an inactive account.");
        }

        String provisionalPassword = generateProvisionalPassword();
        usuario.setContrasenia(passwordEncoder.encode(provisionalPassword));
        usuario.setDebeCambiarContrasenia(true);
        usuario.setFechaReset(LocalDateTime.now());
        usuario.incrementTokenVersion();

        usuarioRepository.save(usuario);
        emailService.sendProvisionalPassword(usuario.getCorreo(), provisionalPassword);
    }

    public void changePassword(String username, String currentPassword, String newPassword) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Usuario no autenticado");
        }
        if (currentPassword == null || currentPassword.isBlank()) {
            throw new IllegalArgumentException("La contraseña actual es obligatoria");
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new IllegalArgumentException("La nueva contraseña debe tener al menos 8 caracteres");
        }

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));

        if (!Boolean.TRUE.equals(usuario.getActivo())) {
            throw new IllegalArgumentException("La cuenta se encuentra inactiva");
        }

        if (!passwordEncoder.matches(currentPassword, usuario.getContrasenia())) {
            throw new IllegalArgumentException("La contraseña actual es incorrecta");
        }

        usuario.setContrasenia(passwordEncoder.encode(newPassword));
        usuario.setDebeCambiarContrasenia(false);
        usuario.setFechaReset(null);
        usuario.incrementTokenVersion();
        usuarioRepository.save(usuario);
    }

    private String generateProvisionalPassword() {
        StringBuilder sb = new StringBuilder(PROVISIONAL_PASSWORD_LENGTH);
        for (int i = 0; i < PROVISIONAL_PASSWORD_LENGTH; i++) {
            sb.append(PROVISIONAL_PASSWORD_CHARS.charAt(SECURE_RANDOM.nextInt(PROVISIONAL_PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }
}
