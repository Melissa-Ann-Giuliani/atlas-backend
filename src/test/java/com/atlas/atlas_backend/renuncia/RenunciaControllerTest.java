package com.atlas.atlas_backend.renuncia;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({RenunciaController.class, MotivoRenunciaController.class})
@ActiveProfiles("test")
@Import(com.atlas.atlas_backend.security.SecurityConfig.class)
@AutoConfigureMockMvc
class RenunciaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RenunciaService renunciaService;

    @MockBean
    private MotivoRenunciaService motivoRenunciaService;

    @MockBean
    private com.atlas.atlas_backend.auth.AuthService authService;

    @MockBean
    private com.atlas.atlas_backend.security.JwtUtil jwtUtil;

    @MockBean
    private com.atlas.atlas_backend.security.CustomUserDetailsService customUserDetailsService;

    @MockBean
    private com.atlas.atlas_backend.usuario.UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void listarMotivos_Authenticated_Returns200() throws Exception {
        MotivoRenuncia m1 = new MotivoRenuncia();
        m1.setId(1);
        m1.setNombre("Renuncia explícita");
        MotivoRenuncia m2 = new MotivoRenuncia();
        m2.setId(2);
        m2.setNombre("Renuncia por jubilación");
        MotivoRenuncia m3 = new MotivoRenuncia();
        m3.setId(3);
        m3.setNombre("Baja por falta de financiamiento");
        MotivoRenuncia m4 = new MotivoRenuncia();
        m4.setId(4);
        m4.setNombre("Cese de actividad en caso de baja por sanción");

        when(motivoRenunciaService.findAll()).thenReturn(List.of(m1, m2, m3, m4));

        mockMvc.perform(get("/api/motivos-renuncia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].nombre").value("Renuncia explícita"))
                .andExpect(jsonPath("$[3].nombre").value("Cese de actividad en caso de baja por sanción"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void registrarRenuncia_Multipart_Returns201() throws Exception {
        RenunciaDetailDTO dto = new RenunciaDetailDTO();
        dto.setRenunciaId(10);
        dto.setNroResolucion("RES-100/2026");
        dto.setEstado(Renuncia.ESTADO_EFECTIVA);
        dto.setMotivoNombre("Renuncia explícita");
        dto.setDocenteNombreCompleto("Perez, Juan");

        when(renunciaService.registrarRenuncia(any(RenunciaCreateRequest.class), any(), eq("admin")))
                .thenReturn(dto);

        String json = """
                {
                  "docenteId": 1,
                  "designacionId": 5,
                  "motivoId": 1,
                  "fechaEfectiva": "2026-06-01",
                  "nroResolucion": "RES-100/2026",
                  "observaciones": "Motivos personales"
                }
                """;

        MockMultipartFile renunciaPart = new MockMultipartFile(
                "renuncia", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile archivoPart = new MockMultipartFile(
                "archivos", "nota.pdf", MediaType.APPLICATION_PDF_VALUE, "pdf".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/renuncias")
                        .file(renunciaPart)
                        .file(archivoPart))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.renunciaId").value(10))
                .andExpect(jsonPath("$.nroResolucion").value("RES-100/2026"))
                .andExpect(jsonPath("$.estado").value("EFECTIVA"));
    }

    @Test
    @WithMockUser(username = "docente", roles = {"DOCENTE"})
    void registrarRenuncia_DocenteRole_Returns403() throws Exception {
        String json = """
                {
                  "docenteId": 1,
                  "designacionId": 5,
                  "motivoId": 1,
                  "fechaEfectiva": "2026-06-01",
                  "nroResolucion": "RES-100/2026"
                }
                """;

        mockMvc.perform(post("/api/renuncias")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content(json))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "auditor", roles = {"AUDITOR"})
    void registrarRenuncia_AuditorRole_Returns403() throws Exception {
        String json = """
                {
                  "docenteId": 1,
                  "designacionId": 5,
                  "motivoId": 1,
                  "fechaEfectiva": "2026-06-01",
                  "nroResolucion": "RES-100/2026"
                }
                """;

        mockMvc.perform(post("/api/renuncias")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content(json))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void registrarRenuncia_MissingNroResolucion_Returns400() throws Exception {
        String json = """
                {
                  "docenteId": 1,
                  "designacionId": 5,
                  "motivoId": 1,
                  "fechaEfectiva": "2026-06-01"
                }
                """;

        mockMvc.perform(post("/api/renuncias")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content(json))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void registrarRenuncia_DuplicateDesignacion_Returns409() throws Exception {
        when(renunciaService.registrarRenuncia(any(), any(), eq("admin")))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe renuncia"));

        String json = """
                {
                  "docenteId": 1,
                  "designacionId": 5,
                  "motivoId": 1,
                  "fechaEfectiva": "2026-06-01",
                  "nroResolucion": "RES-100/2026"
                }
                """;

        mockMvc.perform(post("/api/renuncias")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content(json))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void actualizarResolucion_Returns200() throws Exception {
        RenunciaDetailDTO dto = new RenunciaDetailDTO();
        dto.setRenunciaId(10);
        dto.setNroResolucion("RES-450/2026");
        dto.setEstado(Renuncia.ESTADO_RESUELTA);

        when(renunciaService.actualizarResolucion(eq(10), any(RenunciaResolucionRequest.class), eq("admin")))
                .thenReturn(dto);

        String json = """
                {
                  "nroResolucion": "RES-450/2026",
                  "fechaEfectiva": "2026-07-01"
                }
                """;

        mockMvc.perform(patch("/api/renuncias/10/resolucion")
                        .contentType(Objects.requireNonNull(MediaType.APPLICATION_JSON))
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nroResolucion").value("RES-450/2026"))
                .andExpect(jsonPath("$.estado").value("RESUELTA"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void listarRenuncias_AdminGlobal_Returns200() throws Exception {
        RenunciaListDTO item = new RenunciaListDTO();
        item.setRenunciaId(12);
        item.setNroResolucion("RES-12/2026");
        item.setEstado(Renuncia.ESTADO_EFECTIVA);
        item.setFecha(LocalDate.of(2026, 6, 1));
        item.setFechaEfectiva(LocalDate.of(2026, 6, 1));
        item.setDocenteNombreCompleto("Perez, Juan");

        Page<RenunciaListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(item)));
        when(renunciaService.listarRenuncias(any(), any(), any(), any(), any(), any(), any(), eq("admin")))
                .thenReturn(page);

        mockMvc.perform(get("/api/renuncias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].renunciaId").value(12))
                .andExpect(jsonPath("$.content[0].docenteNombreCompleto").value("Perez, Juan"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void listarRenuncias_FilterByEstado_Returns200WithTotalElements() throws Exception {
        RenunciaListDTO item = new RenunciaListDTO();
        item.setRenunciaId(15);
        item.setNroResolucion("PN-15/2026");
        item.setEstado(Renuncia.ESTADO_PARTE_NOVEDADES);

        Page<RenunciaListDTO> page = new PageImpl<>(
                Objects.requireNonNull(List.of(item)),
                org.springframework.data.domain.PageRequest.of(0, 1),
                3);
        when(renunciaService.listarRenuncias(
                any(), any(), any(), eq("PARTE_NOVEDADES"), any(), any(), any(), eq("admin")))
                .thenReturn(page);

        mockMvc.perform(get("/api/renuncias")
                        .param("estado", "PARTE_NOVEDADES")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].estado").value("PARTE_NOVEDADES"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void listarRenuncias_InvalidEstado_Returns400() throws Exception {
        when(renunciaService.listarRenuncias(
                any(), any(), any(), eq("INVALIDO"), any(), any(), any(), eq("admin")))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Estado de renuncia inválido. Valores permitidos: PARTE_NOVEDADES, RESUELTA, EFECTIVA."));

        mockMvc.perform(get("/api/renuncias").param("estado", "INVALIDO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Estado de renuncia inválido. Valores permitidos: PARTE_NOVEDADES, RESUELTA, EFECTIVA."));
    }

    @Test
    @WithMockUser(username = "jperez", roles = {"DOCENTE"})
    void obtenerDetalle_OwnerDocente_Returns200() throws Exception {
        RenunciaDetailDTO dto = new RenunciaDetailDTO();
        dto.setRenunciaId(12);
        dto.setNroResolucion("RES-12/2026");
        dto.setDocenteNombreCompleto("Perez, Juan");

        when(renunciaService.obtenerDetalle(12, "jperez")).thenReturn(dto);

        mockMvc.perform(get("/api/renuncias/12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.renunciaId").value(12))
                .andExpect(jsonPath("$.nroResolucion").value("RES-12/2026"));
    }

    @Test
    @WithMockUser(username = "otro", roles = {"DOCENTE"})
    void obtenerDetalle_NonOwnerDocente_Returns403() throws Exception {
        when(renunciaService.obtenerDetalle(12, "otro"))
                .thenThrow(new AccessDeniedException("Acceso denegado"));

        mockMvc.perform(get("/api/renuncias/12"))
                .andExpect(status().isForbidden());
    }
}
