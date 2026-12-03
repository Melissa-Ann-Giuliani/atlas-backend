package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.security.SecurityConfig;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TramiteController.class)
@Import(SecurityConfig.class)
@SuppressWarnings("null")
class TramiteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TramiteService tramiteService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void consultarHistorial_AdminGlobal_Retorna200() throws Exception {
        TramiteResponseDTO dto = TramiteResponseDTO.builder()
                .id(1)
                .tipoTramite("DESIGNACION")
                .fechaHora(LocalDateTime.of(2026, 5, 1, 14, 0))
                .estado("VIGENTE")
                .usuarioResponsable(TramiteResponseDTO.UsuarioResumenDTO.builder()
                        .id(2)
                        .username("admin_global")
                        .nombre("Ana")
                        .apellido("Gomez")
                        .build())
                .docenteId(10)
                .docenteNombreCompleto("Perez, Juan")
                .unidadId(1)
                .nroResolucion("RES-123/26")
                .descripcion("Registro de designación")
                .build();

        when(tramiteService.consultarHistorial(any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(dto)));

        mockMvc.perform(get("/api/tramites"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].tipoTramite").value("DESIGNACION"))
                .andExpect(jsonPath("$.content[0].estado").value("VIGENTE"))
                .andExpect(jsonPath("$.content[0].docenteId").value(10))
                .andExpect(jsonPath("$.content[0].docenteNombreCompleto").value("Perez, Juan"))
                .andExpect(jsonPath("$.content[0].usuarioResponsable.username").value("admin_global"));
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = {"ADMIN_UNIDAD"})
    void consultarHistorial_AdminUnidad_Retorna200Vacio() throws Exception {
        when(tramiteService.consultarHistorial(any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/tramites"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(username = "auditor1", roles = {"AUDITOR"})
    void consultarHistorial_AuditorConFiltros_Retorna200() throws Exception {
        when(tramiteService.consultarHistorial(
                eq(10),
                eq("Gomez"),
                eq(TipoTramite.LICENCIA),
                eq(EstadoTramite.VIGENTE),
                eq(LocalDate.of(2026, 1, 1)),
                eq(LocalDate.of(2026, 6, 30)),
                eq(5),
                eq(2),
                any(Pageable.class)))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/tramites")
                        .param("docenteId", "10")
                        .param("docente", "Gomez")
                        .param("tipoTramite", "LICENCIA")
                        .param("estado", "VIGENTE")
                        .param("fechaDesde", "2026-01-01")
                        .param("fechaHasta", "2026-06-30")
                        .param("usuarioResponsableId", "5")
                        .param("unidadId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void consultarHistorial_Docente_Retorna403() throws Exception {
        mockMvc.perform(get("/api/tramites"))
                .andExpect(status().isForbidden());
    }

    @Test
    void consultarHistorial_SinAutenticar_Retorna401() throws Exception {
        mockMvc.perform(get("/api/tramites"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void consultarHistorial_RangoFechasInvalido_Retorna400() throws Exception {
        when(tramiteService.consultarHistorial(any(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha desde no puede ser posterior a la fecha hasta."));

        mockMvc.perform(get("/api/tramites")
                        .param("fechaDesde", "2026-06-30")
                        .param("fechaHasta", "2026-01-01"))
                .andExpect(status().isBadRequest());
    }
}
