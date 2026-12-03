package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.auth.AuthService;
import com.atlas.atlas_backend.export.ExportFormat;
import com.atlas.atlas_backend.export.ExportService;
import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtAuthenticationFilter;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UsuarioController.class)
@ActiveProfiles("test")
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ExportService.class})
@SuppressWarnings("null")
class UsuarioHistorialControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuthService authService;

    @MockBean
    private AdminGlobalService adminGlobalService;

    @MockBean
    private AdminUnidadService adminUnidadService;

    @MockBean
    private AuditorService auditorService;

    @MockBean
    private DocenteService docenteService;

    @MockBean
    private UsuarioService usuarioService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @MockBean
    private AdminGlobalRepository adminGlobalRepository;

    @MockBean
    private AdminUnidadRepository adminUnidadRepository;

    @MockBean
    private AuditorRepository auditorRepository;

    @MockBean
    private DocenteRepository docenteRepository;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void getHistorial_AdminGlobal_Returns200() throws Exception {
        UsuarioHistorialDTO dto = UsuarioHistorialDTO.builder()
                .id(1)
                .apellido("Perez")
                .nombre("Juan")
                .apellidoYNombre("Perez, Juan")
                .estado("Activo")
                .fechaCreacion(LocalDate.of(2026, 5, 1))
                .rol("Docente")
                .cargo("Titular")
                .ultimoAcceso(LocalDateTime.of(2026, 5, 10, 9, 30))
                .unidad("Informática")
                .build();

        when(usuarioService.consultarHistorialUsuarios(
                eq("Perez"), eq("DOCENTE"), eq("Activo"), eq(2), any(Pageable.class), eq("admin_global")))
                .thenReturn(new PageImpl<>(List.of(dto)));

        mockMvc.perform(get("/api/usuarios/historial")
                        .param("search", "Perez")
                        .param("rol", "DOCENTE")
                        .param("estado", "Activo")
                        .param("unidadId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].apellidoYNombre").value("Perez, Juan"))
                .andExpect(jsonPath("$.content[0].estado").value("Activo"))
                .andExpect(jsonPath("$.content[0].cargo").value("Titular"));
    }

    @Test
    @WithMockUser(username = "auditor1", roles = {"AUDITOR"})
    void getHistorial_Auditor_Returns200() throws Exception {
        when(usuarioService.consultarHistorialUsuarios(any(), any(), any(), any(), any(Pageable.class), eq("auditor1")))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/usuarios/historial"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = {"ADMIN_UNIDAD"})
    void getHistorial_AdminUnidad_Returns200() throws Exception {
        when(usuarioService.consultarHistorialUsuarios(any(), any(), any(), any(), any(Pageable.class), eq("admin_unidad")))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/usuarios/historial"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void getHistorial_Docente_Returns403() throws Exception {
        mockMvc.perform(get("/api/usuarios/historial"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getHistorial_Unauthenticated_Returns401() throws Exception {
        mockMvc.perform(get("/api/usuarios/historial"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void exportHistorial_Docente_Returns403() throws Exception {
        mockMvc.perform(get("/api/usuarios/historial/exportar"))
                .andExpect(status().isForbidden());
    }

    @Test
    void exportHistorial_Unauthenticated_Returns401() throws Exception {
        mockMvc.perform(get("/api/usuarios/historial/exportar"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void exportHistorial_Xlsx_Returns200() throws Exception {
        UsuarioHistorialDTO dto = UsuarioHistorialDTO.builder()
                .id(1)
                .apellidoYNombre("Perez, Juan")
                .estado("Activo")
                .fechaCreacion(LocalDate.of(2026, 5, 1))
                .rol("Docente")
                .cargo("Titular")
                .unidad("Informática")
                .ultimoAcceso(null)
                .build();

        when(usuarioService.obtenerHistorialUsuariosParaExportar(any(), any(), any(), any(), eq("admin_global")))
                .thenReturn(List.of(dto));

        mockMvc.perform(get("/api/usuarios/historial/exportar")
                        .param("formato", "xlsx")
                        .accept(ExportFormat.XLSX.getMediaType()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(ExportFormat.XLSX.getMediaType()));
    }

    @Test
    @WithMockUser(username = "auditor1", roles = {"AUDITOR"})
    void exportHistorial_Pdf_Returns200() throws Exception {
        when(usuarioService.obtenerHistorialUsuariosParaExportar(any(), any(), any(), any(), eq("auditor1")))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/usuarios/historial/exportar")
                        .param("formato", "pdf")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    }

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void exportHistorial_InvalidFormat_Returns400Json() throws Exception {
        when(usuarioService.obtenerHistorialUsuariosParaExportar(any(), any(), any(), any(), eq("admin_global")))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/usuarios/historial/exportar")
                        .param("formato", "csv")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").exists());
    }
}
