package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.security.CustomUserDetailsService;
import com.atlas.atlas_backend.security.JwtAuthenticationFilter;
import com.atlas.atlas_backend.security.JwtUtil;
import com.atlas.atlas_backend.security.SecurityConfig;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(UsuarioImportController.class)
@ActiveProfiles("test")
@Import({ SecurityConfig.class, JwtAuthenticationFilter.class })
@SuppressWarnings("null")
class UsuarioImportControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UsuarioImportTemplateService templateService;

    @MockBean
    private UsuarioImportService importService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void descargarPlantilla_AdminGlobal_Returns200Xlsx() throws Exception {
        when(templateService.generateTemplate(true, ImportTemplateFormat.XLSX))
                .thenReturn(new byte[] { 1, 2, 3 });

        mockMvc.perform(get("/api/usuarios/importar/plantilla"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"plantilla_importacion_usuarios.xlsx\""))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION))
                .andExpect(content().contentType(ImportTemplateFormat.XLSX.getMediaType()));

        verify(templateService).generateTemplate(true, ImportTemplateFormat.XLSX);
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = { "ADMIN_UNIDAD" })
    void descargarPlantilla_AdminUnidad_Xls_Returns200XlsOnlyDocentes() throws Exception {
        when(templateService.generateTemplate(false, ImportTemplateFormat.XLS))
                .thenReturn(new byte[] { 4, 5, 6 });

        mockMvc.perform(get("/api/usuarios/importar/plantilla").param("formato", "xls"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"plantilla_importacion_usuarios.xls\""))
                .andExpect(content().contentType(ImportTemplateFormat.XLS.getMediaType()));

        verify(templateService).generateTemplate(false, ImportTemplateFormat.XLS);
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void descargarPlantilla_FormatoInvalido_Returns400Json() throws Exception {
        mockMvc.perform(get("/api/usuarios/importar/plantilla").param("formato", "csv"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "docente1", roles = { "DOCENTE" })
    void descargarPlantilla_Docente_Returns403() throws Exception {
        mockMvc.perform(get("/api/usuarios/importar/plantilla"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "auditor1", roles = { "AUDITOR" })
    void descargarPlantilla_Auditor_Returns403() throws Exception {
        mockMvc.perform(get("/api/usuarios/importar/plantilla"))
                .andExpect(status().isForbidden());
    }

    @Test
    void descargarPlantilla_Unauthenticated_Returns401() throws Exception {
        mockMvc.perform(get("/api/usuarios/importar/plantilla"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void importarUsuarios_AdminGlobal_Success_Returns201() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "usuarios.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), new byte[] { 10, 20 });

        UsuarioImportResultDTO dto = UsuarioImportResultDTO.builder()
                .exitoso(true)
                .soloValidacion(false)
                .mensaje("Se importaron 3 usuarios exitosamente.")
                .totalProcesados(3)
                .totalCreados(3)
                .creadosPorRol(Map.of("Docente", 3))
                .errores(List.of())
                .advertencias(List.of())
                .build();

        when(importService.importarUsuarios(any(), eq("admin_global"), eq(true), eq(false))).thenReturn(dto);

        mockMvc.perform(multipart("/api/usuarios/importar").file(file))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.exitoso").value(true))
                .andExpect(jsonPath("$.totalCreados").value(3))
                .andExpect(jsonPath("$.creadosPorRol.Docente").value(3));
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void importarUsuarios_SoloValidar_Success_Returns200() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "usuarios.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), new byte[] { 10, 20 });

        UsuarioImportResultDTO dto = UsuarioImportResultDTO.builder()
                .exitoso(true)
                .soloValidacion(true)
                .mensaje("Validación exitosa.")
                .totalProcesados(2)
                .totalCreados(0)
                .creadosPorRol(Map.of("Docente", 2))
                .build();

        when(importService.importarUsuarios(any(), eq("admin_global"), eq(true), eq(true))).thenReturn(dto);

        mockMvc.perform(multipart("/api/usuarios/importar").file(file).param("soloValidar", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.soloValidacion").value(true))
                .andExpect(jsonPath("$.totalCreados").value(0));
    }

    @Test
    @WithMockUser(username = "admin_global", roles = { "ADMIN_GLOBAL" })
    void importarUsuarios_ValidationErrors_Returns400WithDetailedErrors() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "errores.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), new byte[] { 10, 20 });

        UsuarioImportResultDTO dto = UsuarioImportResultDTO.builder()
                .exitoso(false)
                .soloValidacion(false)
                .mensaje("Se encontraron 1 errores de validación. No se importó ningún usuario.")
                .totalProcesados(2)
                .totalCreados(0)
                .errores(List.of(UsuarioImportErrorDTO.builder()
                        .hoja("Docentes")
                        .fila(3)
                        .campo("DNI")
                        .valor("12345678")
                        .mensaje("El DNI ya se encuentra registrado en el sistema.")
                        .build()))
                .build();

        when(importService.importarUsuarios(any(), eq("admin_global"), eq(true), eq(false))).thenReturn(dto);

        mockMvc.perform(multipart("/api/usuarios/importar").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.exitoso").value(false))
                .andExpect(jsonPath("$.totalCreados").value(0))
                .andExpect(jsonPath("$.errores[0].hoja").value("Docentes"))
                .andExpect(jsonPath("$.errores[0].fila").value(3))
                .andExpect(jsonPath("$.errores[0].campo").value("DNI"));
    }

    @Test
    @WithMockUser(username = "admin_unidad", roles = { "ADMIN_UNIDAD" })
    void importarUsuarios_AdminUnidadForbiddenSheet_Returns403Json() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "usuarios.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), new byte[] { 10, 20 });

        when(importService.importarUsuarios(any(), eq("admin_unidad"), eq(false), eq(false)))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Como Administrador de Unidad solo tiene permisos para importar usuarios con rol Docente."));

        mockMvc.perform(multipart("/api/usuarios/importar").file(file))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value(
                        "Como Administrador de Unidad solo tiene permisos para importar usuarios con rol Docente."));
    }

    @Test
    @WithMockUser(username = "docente1", roles = { "DOCENTE" })
    void importarUsuarios_Docente_Returns403() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "usuarios.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), new byte[] { 10, 20 });

        mockMvc.perform(multipart("/api/usuarios/importar").file(file))
                .andExpect(status().isForbidden());
    }
}
