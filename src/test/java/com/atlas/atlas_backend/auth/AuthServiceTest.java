package com.atlas.atlas_backend.auth;

import com.atlas.atlas_backend.notification.EmailService;
import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.RolRepository;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("null")
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private CustomUserDetailsService userDetailsService;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private RolRepository rolRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailService emailService;

    @Mock
    private AdminUnidadRepository adminUnidadRepository;

    @InjectMocks
    private AuthService authService;

    private Usuario usuario;
    private UserDetails userDetails;

    @BeforeEach
    void setUp() {
        Rol rol = new Rol();
        rol.setId(1);
        rol.setNombre("ADMIN_GLOBAL");

        usuario = new Usuario();
        usuario.setId(10);
        usuario.setUsername("jdoe");
        usuario.setNombre("Juan");
        usuario.setApellido("Doe");
        usuario.setCorreo("jdoe@atlas.edu");
        usuario.setActivo(true);
        usuario.setRol(rol);
        usuario.setTokenVersion(1);
        usuario.setDebeCambiarContrasenia(false);
        usuario.setUltimoAcceso(null);

        userDetails = new User("jdoe", "encoded", List.of(new SimpleGrantedAuthority("ROLE_ADMIN_GLOBAL")));
    }

    @Test
    void authenticate_Success_UpdatesUltimoAccesoAndPersists() throws Exception {
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(usuario));
        when(userDetailsService.loadUserByUsername("jdoe")).thenReturn(userDetails);
        when(adminUnidadRepository.findById(10)).thenReturn(Optional.empty());
        when(jwtUtil.generateToken(eq(userDetails), anyMap())).thenReturn("jwt-token-123");

        AuthResponse response = authService.authenticate(new AuthRequest("jdoe", "secret123"));

        LocalDateTime after = LocalDateTime.now().plusSeconds(1);
        assertNotNull(response);
        assertEquals("jwt-token-123", response.getToken());
        assertEquals("jdoe", response.getUsername());
        assertEquals("ADMIN_GLOBAL", response.getRol());
        assertEquals(Boolean.FALSE, response.getDebeCambiarContrasenia());
        assertNotNull(usuario.getUltimoAcceso());
        assertFalse(usuario.getUltimoAcceso().isBefore(before));
        assertFalse(usuario.getUltimoAcceso().isAfter(after));
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void authenticate_ProvisionalPasswordValid_ReturnsDebeCambiarContraseniaTrue() throws Exception {
        usuario.setDebeCambiarContrasenia(true);
        usuario.setFechaReset(LocalDateTime.now().minusHours(1));
        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(usuario));
        when(userDetailsService.loadUserByUsername("jdoe")).thenReturn(userDetails);
        when(adminUnidadRepository.findById(10)).thenReturn(Optional.empty());
        when(jwtUtil.generateToken(eq(userDetails), anyMap())).thenReturn("jwt-token-provisional");

        AuthResponse response = authService.authenticate(new AuthRequest("jdoe", "provisional123"));

        assertNotNull(response);
        assertEquals(Boolean.TRUE, response.getDebeCambiarContrasenia());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void authenticate_InvalidCredentials_DoesNotModifyUltimoAcceso() {
        LocalDateTime previousAccess = LocalDateTime.of(2026, 1, 10, 8, 30);
        usuario.setUltimoAcceso(previousAccess);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        Exception ex = assertThrows(Exception.class,
                () -> authService.authenticate(new AuthRequest("jdoe", "wrong")));

        assertEquals("Invalid username or password", ex.getMessage());
        assertEquals(previousAccess, usuario.getUltimoAcceso());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void authenticate_InactiveAccount_DoesNotModifyUltimoAcceso() {
        LocalDateTime previousAccess = LocalDateTime.of(2026, 2, 15, 11, 0);
        usuario.setActivo(false);
        usuario.setUltimoAcceso(previousAccess);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new DisabledException("Account is disabled"));

        Exception ex = assertThrows(Exception.class,
                () -> authService.authenticate(new AuthRequest("jdoe", "secret123")));

        assertEquals("Account is inactive, please contact support.", ex.getMessage());
        assertEquals(previousAccess, usuario.getUltimoAcceso());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void authenticate_ExpiredProvisionalPassword_DoesNotModifyUltimoAcceso() {
        LocalDateTime previousAccess = LocalDateTime.of(2026, 3, 1, 9, 15);
        usuario.setDebeCambiarContrasenia(true);
        usuario.setFechaReset(LocalDateTime.now().minusHours(25));
        usuario.setUltimoAcceso(previousAccess);

        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(usuario));

        Exception ex = assertThrows(Exception.class,
                () -> authService.authenticate(new AuthRequest("jdoe", "temp123")));

        assertTrue(ex.getMessage().contains("Provisional password has expired"));
        assertEquals(previousAccess, usuario.getUltimoAcceso());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void renewToken_DoesNotModifyUltimoAcceso() throws Exception {
        LocalDateTime previousAccess = LocalDateTime.of(2026, 4, 2, 14, 0);
        usuario.setUltimoAcceso(previousAccess);

        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("jdoe");
        when(jwtUtil.parseAndValidateClaims("valid-token")).thenReturn(claims);
        when(jwtUtil.extractTokenVersion(claims)).thenReturn(1);
        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(usuario));
        when(userDetailsService.loadUserByUsername("jdoe")).thenReturn(userDetails);
        when(adminUnidadRepository.findById(10)).thenReturn(Optional.empty());
        when(jwtUtil.generateToken(eq(userDetails), anyMap())).thenReturn("renewed-jwt");

        AuthResponse response = authService.renewToken("valid-token");

        assertEquals("renewed-jwt", response.getToken());
        assertEquals(previousAccess, usuario.getUltimoAcceso());
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void changePassword_Success_IncrementsTokenVersionAndSaves() {
        usuario.setContrasenia("encodedOld");
        usuario.setDebeCambiarContrasenia(true);
        usuario.setFechaReset(LocalDateTime.now());
        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("oldpass123", "encodedOld")).thenReturn(true);
        when(passwordEncoder.encode("newpass123")).thenReturn("encodedNew");

        authService.changePassword("jdoe", "oldpass123", "newpass123");

        assertEquals("encodedNew", usuario.getContrasenia());
        assertEquals(Boolean.FALSE, usuario.getDebeCambiarContrasenia());
        assertNull(usuario.getFechaReset());
        assertEquals(2, usuario.getTokenVersion());
        verify(usuarioRepository).save(usuario);
    }
}
