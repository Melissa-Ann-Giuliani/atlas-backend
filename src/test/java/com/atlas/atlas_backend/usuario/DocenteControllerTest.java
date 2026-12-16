package com.atlas.atlas_backend.usuario;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Objects;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DocenteController.class)
@org.springframework.test.context.ActiveProfiles("test")
@org.springframework.context.annotation.Import(com.atlas.atlas_backend.security.SecurityConfig.class)
@AutoConfigureMockMvc
public class DocenteControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockBean
        private DocenteService docenteService;

        @MockBean
        private com.atlas.atlas_backend.auth.AuthService authService; // Needed for Security context

        @MockBean
        private com.atlas.atlas_backend.security.JwtUtil jwtUtil;

        @MockBean
        private com.atlas.atlas_backend.security.CustomUserDetailsService customUserDetailsService;

        @MockBean
        private UsuarioRepository usuarioRepository;

        @MockBean
        private com.atlas.atlas_backend.export.ExportService exportService;

        @MockBean
        private com.atlas.atlas_backend.notification.AlertaCorreccionService alertaCorreccionService;

        @Test
        @WithMockUser(username = "admin", roles = { "ADMIN_GLOBAL" })
        void getActiveTeachers_Returns200AndPageOfTeachers() throws Exception {
                DocenteListDTO dto = new DocenteListDTO() {
                        public Integer getUsuarioId() { return 1; }
                        public Integer getLegajo() { return 12345; }
                        public String getNombre() { return "Juan"; }
                        public String getApellido() { return "Perez"; }
                        public String getOrigen() { return null; }
                        public String getUnidad() { return null; }
                        public String getTipoUnidadNombre() { return null; }
                        public String getCategoria() { return null; }
                        public String getDedicacion() { return null; }
                        public String getCaracter() { return null; }
                        public String getEstado() { return null; }
                };

                Page<DocenteListDTO> mockPage = new PageImpl<>
                (Objects.requireNonNull(List.of(dto)));

                when(docenteService.getActiveTeachers(anyString(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                                .thenReturn(mockPage);

                mockMvc.perform(get("/api/docentes")
                                .param("page", "0")
                                .param("size", "10"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.content[0].usuarioId").value(1))
                                .andExpect(jsonPath("$.content[0].nombre").value("Juan"))
                                .andExpect(jsonPath("$.content[0].apellido").value("Perez"));
        }

        @Test
        @WithMockUser(username = "admin", roles = { "ADMIN_GLOBAL" })
        void getActiveTeachers_Returns500OnException() throws Exception {
                when(docenteService.getActiveTeachers(anyString(), any(), any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                                .thenThrow(new RuntimeException("Database error"));

                mockMvc.perform(get("/api/docentes"))
                                .andExpect(status().isInternalServerError());
        }

        @Test
        @WithMockUser(username = "admin", roles = { "ADMIN_GLOBAL" })
        void getTeacherDetails_Returns200AndTeacherProfile() throws Exception {
                DocenteDetailsDTO dto = new DocenteDetailsDTO();
                DocenteDetailsDTO.PersonalData personalData = new DocenteDetailsDTO.PersonalData();
                personalData.setNombre("Ana");
                personalData.setApellido("Gomez");
                dto.setDatosPersonales(personalData);

                when(docenteService.getTeacherProfile(anyInt())).thenReturn(dto);

                mockMvc.perform(get("/api/docentes/1"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.datosPersonales.nombre").value("Ana"))
                                .andExpect(jsonPath("$.datosPersonales.apellido").value("Gomez"));
        }

        @Test
        @WithMockUser(username = "admin", roles = { "ADMIN_GLOBAL" })
        void getTeacherDetails_Returns404OnException() throws Exception {
                when(docenteService.getTeacherProfile(anyInt())).thenThrow(new RuntimeException("Teacher not found"));

                mockMvc.perform(get("/api/docentes/999"))
                                .andExpect(status().isNotFound());
        }

        @Test
        @WithMockUser(username = "admin", roles = { "ADMIN_GLOBAL" })
        void modificarPerfilDocente_Returns200AndUpdatedProfile() throws Exception {
                DocenteDetailsDTO dto = new DocenteDetailsDTO();
                DocenteDetailsDTO.PersonalData personalData = new DocenteDetailsDTO.PersonalData();
                personalData.setNombre("Carlos");
                personalData.setApellido("Lopez");
                dto.setDatosPersonales(personalData);

                when(docenteService.modificarPerfilDocente(eq(1), any(DocenteProfileUpdateRequest.class), anyString()))
                                .thenReturn(dto);

                String requestJson = """
                        {
                            "nombre": "Carlos",
                            "apellido": "Lopez",
                            "emailInstitucional": "carlos@facultad.edu",
                            "fechaIngreso": "2020-01-01"
                        }
                        """;

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/docentes/1")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content(requestJson))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.datosPersonales.nombre").value("Carlos"))
                                .andExpect(jsonPath("$.datosPersonales.apellido").value("Lopez"));
        }

        @Test
        @WithMockUser(username = "admin_unidad", roles = { "ADMIN_UNIDAD" })
        void modificarPerfilDocente_WhenForbidden_Returns403() throws Exception {
                when(docenteService.modificarPerfilDocente(eq(1), any(DocenteProfileUpdateRequest.class), anyString()))
                                .thenThrow(new org.springframework.security.access.AccessDeniedException("No tiene permisos para modificar docentes de otra unidad"));

                String requestJson = """
                        {
                            "nombre": "Carlos",
                            "apellido": "Lopez",
                            "emailInstitucional": "carlos@facultad.edu",
                            "fechaIngreso": "2020-01-01"
                        }
                        """;

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/docentes/1")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content(requestJson))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.message").value("No tiene permisos para modificar docentes de otra unidad"));
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void getTeacherDetails_AsDocenteOwnProfile_Returns200() throws Exception {
                DocenteDetailsDTO dto = new DocenteDetailsDTO();
                DocenteDetailsDTO.PersonalData personalData = new DocenteDetailsDTO.PersonalData();
                personalData.setUsuarioId(2);
                personalData.setNombre("Juan");
                personalData.setApellido("Perez");
                dto.setDatosPersonales(personalData);

                when(docenteService.getTeacherProfileForSelf(eq(2), eq("jperez"))).thenReturn(dto);

                mockMvc.perform(get("/api/docentes/2"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.datosPersonales.nombre").value("Juan"))
                                .andExpect(jsonPath("$.datosPersonales.apellido").value("Perez"));
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void getTeacherDetails_AsDocenteOtherProfile_Returns403() throws Exception {
                when(docenteService.getTeacherProfileForSelf(eq(99), eq("jperez")))
                                .thenThrow(new org.springframework.security.access.AccessDeniedException("Un docente solo puede consultar su propio perfil"));

                mockMvc.perform(get("/api/docentes/99"))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.message").value("Un docente solo puede consultar su propio perfil"));
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void notificarErrorDocente_AsDocenteOwnProfile_Returns201() throws Exception {
                com.atlas.atlas_backend.notification.AlertaCorreccionResponseDTO responseDto =
                                com.atlas.atlas_backend.notification.AlertaCorreccionResponseDTO.builder()
                                                .id(100)
                                                .docenteId(10)
                                                .docenteNombreCompleto("Perez, Juan")
                                                .campo("DOMICILIO")
                                                .campoEtiqueta("Domicilio")
                                                .valorActual("Calle Falsa 123")
                                                .descripcion("La dirección actual está desactualizada")
                                                .estado("PENDIENTE")
                                                .destinatariosNotificados(2)
                                                .build();

                when(alertaCorreccionService.notificarErrorDocente(
                                eq(10),
                                any(com.atlas.atlas_backend.notification.NotificarErrorDocenteRequest.class),
                                eq("jperez")))
                                .thenReturn(responseDto);

                String body = """
                        {
                            "campo": "DOMICILIO",
                            "descripcion": "La dirección actual está desactualizada"
                        }
                        """;

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content(body))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.id").value(100))
                                .andExpect(jsonPath("$.docenteId").value(10))
                                .andExpect(jsonPath("$.campo").value("DOMICILIO"))
                                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                                .andExpect(jsonPath("$.destinatariosNotificados").value(2));
        }

        @Test
        @WithMockUser(username = "auditor1", roles = { "AUDITOR" })
        void notificarErrorDocente_AsAuditor_Returns201() throws Exception {
                com.atlas.atlas_backend.notification.AlertaCorreccionResponseDTO responseDto =
                                com.atlas.atlas_backend.notification.AlertaCorreccionResponseDTO.builder()
                                                .id(101)
                                                .docenteId(10)
                                                .campo("CUIL")
                                                .estado("PENDIENTE")
                                                .destinatariosNotificados(3)
                                                .build();

                when(alertaCorreccionService.notificarErrorDocente(
                                eq(10),
                                any(com.atlas.atlas_backend.notification.NotificarErrorDocenteRequest.class),
                                eq("auditor1")))
                                .thenReturn(responseDto);

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"CUIL\"}"))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.campo").value("CUIL"))
                                .andExpect(jsonPath("$.destinatariosNotificados").value(3));
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void notificarErrorDocente_AsDocenteOtherProfile_Returns403() throws Exception {
                when(alertaCorreccionService.notificarErrorDocente(
                                eq(11),
                                any(com.atlas.atlas_backend.notification.NotificarErrorDocenteRequest.class),
                                eq("jperez")))
                                .thenThrow(new org.springframework.security.access.AccessDeniedException(
                                                "Un docente solo puede notificar errores sobre su propia información."));

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/11/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"DNI\"}"))
                                .andExpect(status().isForbidden())
                                .andExpect(jsonPath("$.message")
                                                .value("Un docente solo puede notificar errores sobre su propia información."));
        }

        @Test
        @WithMockUser(username = "admin", roles = { "ADMIN_GLOBAL" })
        void notificarErrorDocente_AsAdminGlobal_Returns403() throws Exception {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"DNI\"}"))
                                .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(username = "admin_u", roles = { "ADMIN_UNIDAD" })
        void notificarErrorDocente_AsAdminUnidad_Returns403() throws Exception {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"DNI\"}"))
                                .andExpect(status().isForbidden());
        }

        @Test
        void notificarErrorDocente_Unauthenticated_Returns401() throws Exception {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"DNI\"}"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void notificarErrorDocente_InvalidCampo_Returns400() throws Exception {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"CAMPO_INEXISTENTE\"}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").exists());
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void notificarErrorDocente_NullCampo_Returns400() throws Exception {
                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":null}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.message").exists());
        }

        @Test
        @WithMockUser(username = "auditor1", roles = { "AUDITOR" })
        void notificarErrorDocente_DocenteNotFound_Returns404() throws Exception {
                when(alertaCorreccionService.notificarErrorDocente(
                                eq(99999),
                                any(com.atlas.atlas_backend.notification.NotificarErrorDocenteRequest.class),
                                eq("auditor1")))
                                .thenThrow(new org.springframework.web.server.ResponseStatusException(
                                                org.springframework.http.HttpStatus.NOT_FOUND,
                                                "No se encontró el docente con ID 99999"));

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/99999/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"LEGAJO\"}"))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.message").value("No se encontró el docente con ID 99999"));
        }

        @Test
        @WithMockUser(username = "jperez", roles = { "DOCENTE" })
        void notificarErrorDocente_DuplicatePending_Returns409() throws Exception {
                when(alertaCorreccionService.notificarErrorDocente(
                                eq(10),
                                any(com.atlas.atlas_backend.notification.NotificarErrorDocenteRequest.class),
                                eq("jperez")))
                                .thenThrow(new org.springframework.web.server.ResponseStatusException(
                                                org.springframework.http.HttpStatus.CONFLICT,
                                                "Ya existe una notificación de corrección pendiente para el campo CUIL de este docente."));

                mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .post("/api/docentes/10/notificar-error")
                                .contentType(Objects.requireNonNull(org.springframework.http.MediaType.APPLICATION_JSON))
                                .content("{\"campo\":\"CUIL\"}"))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.message")
                                                .value("Ya existe una notificación de corrección pendiente para el campo CUIL de este docente."));
        }
}

