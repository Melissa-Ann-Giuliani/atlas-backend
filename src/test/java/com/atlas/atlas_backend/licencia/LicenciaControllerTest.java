package com.atlas.atlas_backend.licencia;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LicenciaController.class)
@org.springframework.test.context.ActiveProfiles("test")
@org.springframework.context.annotation.Import(com.atlas.atlas_backend.security.SecurityConfig.class)
@AutoConfigureMockMvc
public class LicenciaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LicenciaService licenciaService;

    @MockBean
    private com.atlas.atlas_backend.auth.AuthService authService;

    @MockBean
    private com.atlas.atlas_backend.security.JwtUtil jwtUtil;

    @MockBean
    private com.atlas.atlas_backend.security.CustomUserDetailsService customUserDetailsService;

    @MockBean
    private com.atlas.atlas_backend.usuario.UsuarioRepository usuarioRepository;

    @MockBean
    private com.atlas.atlas_backend.export.ExportService exportService;

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void getActiveLicencias_AuthorizedRole_Returns200() throws Exception {
        LicenciaListDTO dto = new LicenciaListDTO() {
            public Integer getId() { return 1; }
            public String getNroResolucion() { return "RES-2026-100"; }
            public Integer getMotivoId() { return 1; }
            public String getMotivoNombre() { return "Maternidad"; }
            public String getDocenteNombreCompleto() { return "Perez, Juan"; }
            public LocalDate getFechaInicio() { return LocalDate.of(2026, 5, 1); }
            public LocalDate getFechaFin() { return LocalDate.of(2026, 7, 31); }
            public Integer getDiasUsados() { return 90; }
            public Integer getDiasRestantes() { return 0; }
            public String getEstado() { return "Activa"; }
            public Integer getDocenteId() { return 5; }
        };

        Page<LicenciaListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(dto)));
        when(licenciaService.getActiveLicencias(anyString(), any(), any(), any(), any(), any(), any()))
                .thenReturn(page);

        mockMvc.perform(get("/api/licencias")
                        .param("search", "Perez")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].nroResolucion").value("RES-2026-100"))
                .andExpect(jsonPath("$.content[0].motivoNombre").value("Maternidad"))
                .andExpect(jsonPath("$.content[0].docenteNombreCompleto").value("Perez, Juan"))
                .andExpect(jsonPath("$.content[0].diasRestantes").value(0))
                .andExpect(jsonPath("$.content[0].estado").value("Activa"));
    }

    @Test
    @WithMockUser(username = "docente", roles = {"DOCENTE"})
    void getActiveLicencias_UnauthorizedRole_Returns403() throws Exception {
        mockMvc.perform(get("/api/licencias"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getActiveLicencias_Unauthenticated_ReturnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/licencias"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void getLicenciaDetails_Success_Returns200() throws Exception {
        LicenciaDetailDTO dto = new LicenciaDetailDTO();
        dto.setId(1);
        dto.setNroResolucion("RES-2026-100");
        dto.setMotivoNombre("Maternidad");
        dto.setDocenteNombreCompleto("Gutierrez, Pablo");
        dto.setDocenteDni(40111222L);
        dto.setEstado("Activa");

        when(licenciaService.getLicenciaDetails(1, "admin")).thenReturn(dto);

        mockMvc.perform(get("/api/licencias/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nroResolucion").value("RES-2026-100"))
                .andExpect(jsonPath("$.docenteNombreCompleto").value("Gutierrez, Pablo"))
                .andExpect(jsonPath("$.docenteDni").value(40111222));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void getLicenciaDetails_NotFound_Returns404() throws Exception {
        when(licenciaService.getLicenciaDetails(99, "admin"))
                .thenThrow(new NoSuchElementException("No existe"));

        mockMvc.perform(get("/api/licencias/99"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = {"ADMIN_UNIDAD"})
    void getLicenciaDetails_ForbiddenUnit_Returns403() throws Exception {
        when(licenciaService.getLicenciaDetails(1, "admin_unidad"))
                .thenThrow(new AccessDeniedException("No pertenece a su unidad"));

        mockMvc.perform(get("/api/licencias/1"))
                .andExpect(status().isForbidden());
    }

    // --- RF-12: POST /api/licencias/solicitar ---

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void solicitarLicencia_DocenteValidRequest_Returns201() throws Exception {
        SolicitarLicenciaResponseDTO res = new SolicitarLicenciaResponseDTO();
        res.setId(42);
        res.setEstado("PENDIENTE");
        res.setDesignacionId(10);
        res.setMotivoNombre("Enfermedad");
        res.setFechaInicio(LocalDate.of(2026, 7, 1));
        res.setFechaFinEstim(LocalDate.of(2026, 7, 6));
        res.setCantidadDias(5);
        res.setObservaciones("Certificado médico adjunto");
        res.setMensaje(LicenciaService.MENSAJE_SOLICITUD_ENVIADA);

        when(licenciaService.solicitarLicencia(eq("docente1"), any(SolicitarLicenciaRequest.class), any()))
                .thenReturn(res);

        String json = """
                {
                  "designacionId": 10,
                  "motivoId": 2,
                  "fechaInicio": "2026-07-01",
                  "cantidadDias": 5,
                  "observaciones": "Certificado médico adjunto"
                }
                """;

        MockMultipartFile solicitudPart = new MockMultipartFile(
                "solicitud", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile archivoPart = new MockMultipartFile(
                "archivos", "certificado.pdf", MediaType.APPLICATION_PDF_VALUE, "PDFDATA".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/licencias/solicitar")
                        .file(solicitudPart)
                        .file(archivoPart))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.mensaje").value(LicenciaService.MENSAJE_SOLICITUD_ENVIADA));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void solicitarLicencia_ActiveOrPendingConflict_Returns409() throws Exception {
        when(licenciaService.solicitarLicencia(eq("docente1"), any(SolicitarLicenciaRequest.class), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Ya posee una licencia activa o pendiente."));

        String json = """
                {
                  "designacionId": 10,
                  "motivoId": 2,
                  "fechaInicio": "2026-07-01",
                  "cantidadDias": 5
                }
                """;
        MockMultipartFile solicitudPart = new MockMultipartFile(
                "solicitud", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/licencias/solicitar").file(solicitudPart))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Ya posee una licencia activa o pendiente."));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void solicitarLicencia_InvalidDays_Returns400() throws Exception {
        String json = """
                {
                  "designacionId": 10,
                  "motivoId": 2,
                  "fechaInicio": "2026-07-01",
                  "cantidadDias": 0
                }
                """;
        MockMultipartFile solicitudPart = new MockMultipartFile(
                "solicitud", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/licencias/solicitar").file(solicitudPart))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void solicitarLicencia_NonDocenteRole_Returns403() throws Exception {
        String json = """
                {
                  "designacionId": 10,
                  "motivoId": 2,
                  "fechaInicio": "2026-07-01",
                  "cantidadDias": 5
                }
                """;
        MockMultipartFile solicitudPart = new MockMultipartFile(
                "solicitud", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/licencias/solicitar").file(solicitudPart))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "auditor", roles = {"AUDITOR"})
    void solicitarLicencia_AuditorRole_Returns403() throws Exception {
        String json = """
                {
                  "designacionId": 10,
                  "motivoId": 2,
                  "fechaInicio": "2026-07-01",
                  "cantidadDias": 5
                }
                """;
        MockMultipartFile solicitudPart = new MockMultipartFile(
                "solicitud", "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/licencias/solicitar").file(solicitudPart))
                .andExpect(status().isForbidden());
    }

    // --- RF-13: GET /api/licencias/solicitudes, GET /api/licencias/{id} (DOCENTE), PUT aprobar/rechazar ---

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void getSolicitudesLicencia_AdminGlobal_Returns200() throws Exception {
        LicenciaSolicitudListDTO item = new LicenciaSolicitudListDTO() {
            public Integer getId() { return 10; }
            public String getNroResolucion() { return null; }
            public Integer getDocenteId() { return 50; }
            public Integer getDocenteLegajo() { return 12345; }
            public String getDocenteNombreCompleto() { return "Gutierrez, Pablo"; }
            public String getUnidadNombre() { return "Matemática"; }
            public Integer getMotivoId() { return 2; }
            public String getMotivoNombre() { return "Enfermedad"; }
            public LocalDate getFechaInicio() { return LocalDate.of(2026, 7, 1); }
            public LocalDate getFechaFinEstim() { return LocalDate.of(2026, 7, 6); }
            public LocalDate getFechaFin() { return null; }
            public Integer getCantidadDias() { return 5; }
            public String getEstado() { return "PENDIENTE"; }
            public Boolean getTieneAdjuntos() { return true; }
        };
        Page<LicenciaSolicitudListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(item)));
        when(licenciaService.getSolicitudesLicencia(eq("admin"), eq("PENDIENTE"), any(), any(), any(), any(), any(), any()))
                .thenReturn(page);

        mockMvc.perform(get("/api/licencias/solicitudes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].docenteLegajo").value(12345))
                .andExpect(jsonPath("$.content[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.content[0].tieneAdjuntos").value(true));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void getSolicitudesLicencia_DocenteRole_Returns403() throws Exception {
        mockMvc.perform(get("/api/licencias/solicitudes"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "auditor", roles = {"AUDITOR"})
    void getSolicitudesLicencia_AuditorRole_Returns403() throws Exception {
        mockMvc.perform(get("/api/licencias/solicitudes"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void getLicenciaDetails_DocenteOwner_Returns200() throws Exception {
        LicenciaDetailDTO dto = new LicenciaDetailDTO();
        dto.setId(10);
        dto.setNroResolucion("LIC-10/2026");
        dto.setDocenteLegajo(12345);
        dto.setEstado("APROBADA");

        when(licenciaService.getLicenciaDetails(10, "docente1")).thenReturn(dto);

        mockMvc.perform(get("/api/licencias/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.docenteLegajo").value(12345))
                .andExpect(jsonPath("$.estado").value("APROBADA"));
    }

    @Test
    @WithMockUser(username = "otro_docente", roles = {"DOCENTE"})
    void getLicenciaDetails_DocenteNotOwner_Returns403() throws Exception {
        when(licenciaService.getLicenciaDetails(10, "otro_docente"))
                .thenThrow(new AccessDeniedException("No tiene permisos"));

        mockMvc.perform(get("/api/licencias/10"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void aprobarLicencia_ValidRequest_Returns200() throws Exception {
        LicenciaDetailDTO detalle = new LicenciaDetailDTO();
        detalle.setId(10);
        detalle.setNroResolucion("RES-LIC-2026/01");
        detalle.setDocenteLegajo(12345);
        detalle.setEstado("APROBADA");

        GestionLicenciaResponseDTO res = new GestionLicenciaResponseDTO();
        res.setId(10);
        res.setEstado("APROBADA");
        res.setNroResolucion("RES-LIC-2026/01");
        res.setAprobadoPorNombre("Lopez, Ana");
        res.setEstadoAplicadoInmediatamente(true);
        res.setDetalle(detalle);
        res.setMensaje(LicenciaService.MENSAJE_LICENCIA_APROBADA);

        when(licenciaService.aprobarLicencia(eq(10), eq("admin"), any())).thenReturn(res);

        mockMvc.perform(put("/api/licencias/10/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{\"nroResolucion\":\"RES-LIC-2026/01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"))
                .andExpect(jsonPath("$.nroResolucion").value("RES-LIC-2026/01"))
                .andExpect(jsonPath("$.estadoAplicadoInmediatamente").value(true))
                .andExpect(jsonPath("$.detalle.docenteLegajo").value(12345));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void aprobarLicencia_ResolutionTooLong_Returns400() throws Exception {
        mockMvc.perform(put("/api/licencias/10/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{\"nroResolucion\":\"123456789012345678901\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void aprobarLicencia_OverlapConflict_Returns409() throws Exception {
        when(licenciaService.aprobarLicencia(eq(13), eq("admin"), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Superposición de licencia."));

        mockMvc.perform(put("/api/licencias/13/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Superposición de licencia."));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void aprobarLicencia_DocenteRole_Returns403() throws Exception {
        mockMvc.perform(put("/api/licencias/10/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void rechazarLicencia_ValidRequest_Returns200() throws Exception {
        GestionLicenciaResponseDTO res = new GestionLicenciaResponseDTO();
        res.setId(12);
        res.setEstado("RECHAZADA");
        res.setMensaje(LicenciaService.MENSAJE_LICENCIA_RECHAZADA);

        when(licenciaService.rechazarLicencia(eq(12), eq("admin"), any())).thenReturn(res);

        mockMvc.perform(put("/api/licencias/12/rechazar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{\"motivoRechazo\":\"Falta firma\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.mensaje").value(LicenciaService.MENSAJE_LICENCIA_RECHAZADA));
    }

    @Test
    @WithMockUser(username = "auditor", roles = {"AUDITOR"})
    void rechazarLicencia_AuditorRole_Returns403() throws Exception {
        mockMvc.perform(put("/api/licencias/12/rechazar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    // --- RF-14: diasRestantes in listing, detail & export ---

    @Test
    @WithMockUser(username = "auditor", roles = {"AUDITOR"})
    void getActiveLicencias_AuditorRole_ReturnsDiasRestantes() throws Exception {
        LicenciaListDTO dto = new LicenciaListDTO() {
            public Integer getId() { return 2; }
            public String getNroResolucion() { return "RES-2026-200"; }
            public Integer getMotivoId() { return 2; }
            public String getMotivoNombre() { return "Enfermedad"; }
            public String getDocenteNombreCompleto() { return "Gomez, Laura"; }
            public LocalDate getFechaInicio() { return LocalDate.of(2026, 5, 1); }
            public LocalDate getFechaFin() { return LocalDate.of(2026, 5, 10); }
            public Integer getDiasUsados() { return 10; }
            public Integer getDiasRestantes() { return 20; }
            public String getEstado() { return "Activa"; }
            public Integer getDocenteId() { return 8; }
        };

        Page<LicenciaListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(dto)));
        when(licenciaService.getActiveLicencias(eq("auditor"), any(), any(), any(), any(), any(), any()))
                .thenReturn(page);

        mockMvc.perform(get("/api/licencias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].docenteId").value(8))
                .andExpect(jsonPath("$.content[0].diasUsados").value(10))
                .andExpect(jsonPath("$.content[0].diasRestantes").value(20));
    }

    @Test
    @WithMockUser(username = "auditor", roles = {"AUDITOR"})
    void getLicenciaDetails_AuditorRole_ReturnsDiasRestantesPeriodoAndSaldo() throws Exception {
        SaldoLicenciaDTO saldo = new SaldoLicenciaDTO(
                LocalDate.of(2026, 4, 1),
                LocalDate.of(2027, 3, 31),
                "2026/2027",
                141, 10, 131,
                List.of(new SaldoPorMotivoDTO(2, "Enfermedad", 30, 10, 20)));

        LicenciaDetailDTO dto = new LicenciaDetailDTO();
        dto.setId(42);
        dto.setDocenteId(8);
        dto.setDocenteLegajo(54321);
        dto.setDocenteNombreCompleto("Gomez, Laura");
        dto.setDiasRestantes(23);
        dto.setDiasRestantesPeriodo(20);
        dto.setSaldoLicenciaDocente(saldo);

        when(licenciaService.getLicenciaDetails(42, "auditor")).thenReturn(dto);

        mockMvc.perform(get("/api/licencias/42"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docenteId").value(8))
                .andExpect(jsonPath("$.docenteLegajo").value(54321))
                .andExpect(jsonPath("$.docenteNombreCompleto").value("Gomez, Laura"))
                .andExpect(jsonPath("$.diasRestantes").value(23))
                .andExpect(jsonPath("$.diasRestantesPeriodo").value(20))
                .andExpect(jsonPath("$.saldoLicenciaDocente.periodoEtiqueta").value("2026/2027"))
                .andExpect(jsonPath("$.saldoLicenciaDocente.saldosPorMotivo[0].diasRestantes").value(20));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN_GLOBAL"})
    void exportActiveLicencias_IncludesDiasRestantesColumn() throws Exception {
        LicenciaListDTO dto = new LicenciaListDTO() {
            public Integer getId() { return 2; }
            public String getNroResolucion() { return "RES-2026-200"; }
            public Integer getMotivoId() { return 2; }
            public String getMotivoNombre() { return "Enfermedad"; }
            public String getDocenteNombreCompleto() { return "Gomez, Laura"; }
            public LocalDate getFechaInicio() { return LocalDate.of(2026, 5, 1); }
            public LocalDate getFechaFin() { return LocalDate.of(2026, 5, 10); }
            public Integer getDiasUsados() { return 10; }
            public Integer getDiasRestantes() { return 20; }
            public String getEstado() { return "Activa"; }
            public Integer getDocenteId() { return 8; }
        };

        Page<LicenciaListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(dto)));
        when(licenciaService.getActiveLicencias(eq("admin"), any(), any(), any(), any(), any(), any()))
                .thenReturn(page);
        when(exportService.buildExportResponse(
                eq("listado_licencias"),
                eq("Listado de Licencias"),
                eq(List.of("Nro. Resolución", "Motivo", "Docente", "Fecha Inicio", "Fecha Fin", "Días Usados", "Días Restantes", "Estado")),
                eq(List.of(List.of("RES-2026-200", "Enfermedad", "Gomez, Laura", "01/05/2026", "10/05/2026", "10", "20", "Activa"))),
                eq("xlsx"),
                any()))
                .thenReturn(org.springframework.http.ResponseEntity.ok("XLSX_BYTES".getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/licencias/exportar").param("formato", "xlsx"))
                .andExpect(status().isOk());
    }
}
