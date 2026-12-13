package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.auth.AuthService;
import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.security.SecurityConfig;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AlertaCorreccionController.class)
@ActiveProfiles("test")
@Import(SecurityConfig.class)
@AutoConfigureMockMvc
class AlertaCorreccionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AlertaCorreccionService alertaCorreccionService;

    @MockBean
    private AuthService authService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void listarAlertas_AsAdminGlobal_Returns200() throws Exception {
        AlertaCorreccionResponseDTO dto = AlertaCorreccionResponseDTO.builder()
                .id(100)
                .docenteId(10)
                .docenteNombreCompleto("Perez, Juan")
                .campo("CUIL")
                .campoEtiqueta("CUIL")
                .estado("PENDIENTE")
                .fechaCreacion(LocalDateTime.of(2026, 6, 1, 10, 0))
                .build();

        Page<AlertaCorreccionResponseDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(dto)));
        when(alertaCorreccionService.listarAlertas(
                eq(EstadoAlertaCorreccion.PENDIENTE), isNull(), isNull(), any(Pageable.class), eq("admin_global")))
                .thenReturn(page);

        mockMvc.perform(get("/api/alertas-correccion")
                        .param("estado", "PENDIENTE")
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(100))
                .andExpect(jsonPath("$.content[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = { "ADMIN_UNIDAD" })
    void listarAlertas_EmptyPage_Returns200WithEmptyContent() throws Exception {
        when(alertaCorreccionService.listarAlertas(
                isNull(), isNull(), isNull(), any(Pageable.class), eq("admin_unidad")))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/alertas-correccion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(username = "docente1", roles = { "DOCENTE" })
    void listarAlertas_AsDocente_Returns403() throws Exception {
        mockMvc.perform(get("/api/alertas-correccion"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "auditor1", roles = { "AUDITOR" })
    void listarAlertas_AsAuditor_Returns403() throws Exception {
        mockMvc.perform(get("/api/alertas-correccion"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void actualizarEstado_Resuelta_Returns200() throws Exception {
        AlertaCorreccionResponseDTO dto = AlertaCorreccionResponseDTO.builder()
                .id(100)
                .estado("RESUELTA")
                .fechaResolucion(LocalDateTime.of(2026, 6, 2, 12, 0))
                .resueltoPor(AlertaCorreccionResponseDTO.UsuarioResumenDTO.builder()
                        .id(1)
                        .username("admin_global")
                        .nombre("Carlos")
                        .apellido("Gomez")
                        .rol("ADMIN_GLOBAL")
                        .build())
                .build();

        when(alertaCorreccionService.actualizarEstado(100, EstadoAlertaCorreccion.RESUELTA, "admin_global"))
                .thenReturn(dto);

        mockMvc.perform(patch("/api/alertas-correccion/100/estado")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"estado\":\"RESUELTA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESUELTA"))
                .andExpect(jsonPath("$.resueltoPor.username").value("admin_global"))
                .andExpect(jsonPath("$.fechaResolucion").exists());
    }

    @Test
    @WithMockUser(username = "admin_u1", roles = { "ADMIN_UNIDAD" })
    void actualizarEstado_OutsideUnit_Returns403() throws Exception {
        when(alertaCorreccionService.actualizarEstado(101, EstadoAlertaCorreccion.RESUELTA, "admin_u1"))
                .thenThrow(new AccessDeniedException("Fuera de unidad"));

        mockMvc.perform(patch("/api/alertas-correccion/101/estado")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"estado\":\"RESUELTA\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Fuera de unidad"));
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void actualizarEstado_AlreadyClosed_Returns409() throws Exception {
        when(alertaCorreccionService.actualizarEstado(100, EstadoAlertaCorreccion.DESCARTADA, "admin_global"))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "La alerta ya fue cerrada"));

        mockMvc.perform(patch("/api/alertas-correccion/100/estado")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"estado\":\"DESCARTADA\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("La alerta ya fue cerrada"));
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void actualizarEstado_NotFound_Returns404() throws Exception {
        when(alertaCorreccionService.actualizarEstado(999, EstadoAlertaCorreccion.DESCARTADA, "admin_global"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "No encontrada"));

        mockMvc.perform(patch("/api/alertas-correccion/999/estado")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"estado\":\"DESCARTADA\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "docente1", roles = { "DOCENTE" })
    void actualizarEstado_AsDocente_Returns403() throws Exception {
        mockMvc.perform(patch("/api/alertas-correccion/100/estado")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content("{\"estado\":\"RESUELTA\"}"))
                .andExpect(status().isForbidden());
    }
}
