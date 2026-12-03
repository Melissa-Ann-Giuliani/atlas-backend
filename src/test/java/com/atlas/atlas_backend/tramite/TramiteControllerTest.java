package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.export.ExportFormat;
import com.atlas.atlas_backend.export.ExportService;
import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.security.SecurityConfig;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TramiteController.class)
@Import({SecurityConfig.class, ExportService.class})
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

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void exportarHistorial_XlsxConDatosYFiltros_Retorna200YContenidoEsperado() throws Exception {
        TramiteResponseDTO completo = TramiteResponseDTO.builder()
                .id(2)
                .tipoTramite("DESIGNACION")
                .fechaHora(LocalDateTime.of(2026, 5, 1, 14, 5))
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

        TramiteResponseDTO conNulosYUsername = TramiteResponseDTO.builder()
                .id(1)
                .tipoTramite("MODIFICACION_DATOS")
                .fechaHora(LocalDateTime.of(2026, 4, 20, 9, 30))
                .estado("REGISTRADO")
                .usuarioResponsable(TramiteResponseDTO.UsuarioResumenDTO.builder()
                        .id(3)
                        .username("operador_1")
                        .build())
                .docenteNombreCompleto(null)
                .nroResolucion(null)
                .descripcion(null)
                .build();

        when(tramiteService.consultarHistorial(any(), any(), any(), any(), any(), any(), any(), any(), eq(Pageable.unpaged())))
                .thenReturn(new PageImpl<>(List.of(completo, conNulosYUsername)));

        MvcResult result = mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "xlsx")
                        .param("filtros", "Estado: Vigente")
                        .param("filtros", "Tipo: Designación")
                        .accept(ExportFormat.XLSX.getMediaType()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(ExportFormat.XLSX.getMediaType()))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"historial_tramites.xlsx\""))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var sheet = wb.getSheetAt(0);
            assertEquals("Historial de Trámites", sheet.getRow(0).getCell(0).getStringCellValue());
            assertTrue(sheet.getRow(2).getCell(0).getStringCellValue().contains("Estado: Vigente"));
            assertTrue(sheet.getRow(2).getCell(0).getStringCellValue().contains("Tipo: Designación"));

            // Headers on row 4 when filters banner is present
            var headerRow = sheet.getRow(4);
            assertEquals("Fecha y Hora", headerRow.getCell(0).getStringCellValue());
            assertEquals("Tipo de Trámite", headerRow.getCell(1).getStringCellValue());
            assertEquals("Estado", headerRow.getCell(2).getStringCellValue());
            assertEquals("Docente", headerRow.getCell(3).getStringCellValue());
            assertEquals("Responsable", headerRow.getCell(4).getStringCellValue());
            assertEquals("N° Resolución", headerRow.getCell(5).getStringCellValue());
            assertEquals("Descripción", headerRow.getCell(6).getStringCellValue());

            // First row (complete)
            var row1 = sheet.getRow(5);
            assertEquals("01/05/2026 14:05", row1.getCell(0).getStringCellValue());
            assertEquals("Designación", row1.getCell(1).getStringCellValue());
            assertEquals("Vigente", row1.getCell(2).getStringCellValue());
            assertEquals("Perez, Juan", row1.getCell(3).getStringCellValue());
            assertEquals("Gomez, Ana", row1.getCell(4).getStringCellValue());
            assertEquals("RES-123/26", row1.getCell(5).getStringCellValue());
            assertEquals("Registro de designación", row1.getCell(6).getStringCellValue());

            // Second row (nulls & username fallback)
            var row2 = sheet.getRow(6);
            assertEquals("20/04/2026 09:30", row2.getCell(0).getStringCellValue());
            assertEquals("Modificación de Datos", row2.getCell(1).getStringCellValue());
            assertEquals("Registrado", row2.getCell(2).getStringCellValue());
            assertEquals("-", row2.getCell(3).getStringCellValue());
            assertEquals("operador_1", row2.getCell(4).getStringCellValue());
            assertEquals("-", row2.getCell(5).getStringCellValue());
            assertEquals("-", row2.getCell(6).getStringCellValue());
        }
    }

    @Test
    @WithMockUser(username = "auditor1", roles = {"AUDITOR"})
    void exportarHistorial_PdfAuditorConFiltros_Retorna200() throws Exception {
        when(tramiteService.consultarHistorial(
                eq(10),
                eq("Gomez"),
                eq(TipoTramite.LICENCIA),
                eq(EstadoTramite.FINALIZADO),
                eq(LocalDate.of(2026, 1, 1)),
                eq(LocalDate.of(2026, 6, 30)),
                eq(5),
                eq(2),
                eq(Pageable.unpaged())))
                .thenReturn(Page.empty());

        MvcResult result = mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "pdf")
                        .param("docenteId", "10")
                        .param("docente", "Gomez")
                        .param("tipoTramite", "LICENCIA")
                        .param("estado", "FINALIZADO")
                        .param("fechaDesde", "2026-01-01")
                        .param("fechaHasta", "2026-06-30")
                        .param("usuarioResponsableId", "5")
                        .param("unidadId", "2")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"historial_tramites.pdf\""))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertEquals("%PDF-", new String(bytes, 0, 5, StandardCharsets.US_ASCII));
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = {"ADMIN_UNIDAD"})
    void exportarHistorial_AdminUnidad_Retorna200() throws Exception {
        when(tramiteService.consultarHistorial(any(), any(), any(), any(), any(), any(), any(), any(), eq(Pageable.unpaged())))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "pdf")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
    }

    @Test
    @WithMockUser(username = "docente1", roles = {"DOCENTE"})
    void exportarHistorial_Docente_Retorna403() throws Exception {
        mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "pdf"))
                .andExpect(status().isForbidden());
    }

    @Test
    void exportarHistorial_SinAutenticar_Retorna401() throws Exception {
        mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "pdf"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void exportarHistorial_SinFormato_Retorna400Json() throws Exception {
        mockMvc.perform(get("/api/tramites/exportar")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void exportarHistorial_FormatoInvalidoConAcceptPdf_Retorna400JsonYNo406() throws Exception {
        mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "csv")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = {"ADMIN_GLOBAL"})
    void exportarHistorial_RangoFechasInvalidoConAcceptPdf_Retorna400Json() throws Exception {
        when(tramiteService.consultarHistorial(any(), any(), any(), any(), any(), any(), any(), any(), eq(Pageable.unpaged())))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha desde no puede ser posterior a la fecha hasta."));

        mockMvc.perform(get("/api/tramites/exportar")
                        .param("formato", "pdf")
                        .param("fechaDesde", "2026-06-30")
                        .param("fechaHasta", "2026-01-01")
                        .accept(MediaType.APPLICATION_PDF))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("La fecha desde no puede ser posterior a la fecha hasta."));
    }
}
