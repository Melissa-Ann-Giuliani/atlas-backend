package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.caracter.Caracter;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.categoria.Categoria;
import com.atlas.atlas_backend.dedicacion.Dedicacion;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.origen.Origen;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.Tramite;
import com.atlas.atlas_backend.tramite.TramiteRepository;
import com.atlas.atlas_backend.unidad.TipoUnidad;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.Permiso;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.Usuario;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:licenciamanagementdb;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "atlas.licencias.sync-on-startup=false"
})
class LicenciaManagementJpaIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private LicenciaExpirationService licenciaExpirationService;

    @Autowired
    private TramiteRepository tramiteRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private JavaMailSender mailSender;

    @Test
    void rf13FullLifecycle_ListReviewApproveRejectScheduledActivationAndOverlapRules() throws Exception {
        LocalDate today = LocalDate.now();

        record Rf13Fixtures(
                Integer unitMatId,
                Integer unitHistId,
                Integer doc1Id,
                Integer des1Id,
                Integer cargo1Id,
                Integer des1SecondId,
                Integer cargo1SecondId,
                Integer doc2Id,
                Integer des2Id,
                Integer cargo2Id,
                Integer doc3Id,
                Integer des3Id,
                Integer cargo3Id) {}

        Rf13Fixtures fx = Objects.requireNonNull(transactionTemplate.execute(status -> {
            Permiso p = new Permiso();
            p.setNombre("RF13_PERM");
            entityManager.persist(p);

            Rol rolGlobal = new Rol();
            rolGlobal.setNombre("Administrador Global");
            rolGlobal.setPermisos(Set.of(p));
            entityManager.persist(rolGlobal);

            Rol rolUnidad = new Rol();
            rolUnidad.setNombre("Administrador de Unidad");
            rolUnidad.setPermisos(Set.of(p));
            entityManager.persist(rolUnidad);

            Rol rolDoc = new Rol();
            rolDoc.setNombre("Docente");
            rolDoc.setPermisos(Set.of(p));
            entityManager.persist(rolDoc);

            TipoUnidad tipo = new TipoUnidad();
            tipo.setNombre("Departamento RF13");
            entityManager.persist(tipo);

            Unidad uMat = new Unidad();
            uMat.setUnidadNombre("Matemática RF13");
            uMat.setTipoUnidad(tipo);
            entityManager.persist(uMat);

            Unidad uHist = new Unidad();
            uHist.setUnidadNombre("Historia RF13");
            uHist.setTipoUnidad(tipo);
            entityManager.persist(uHist);

            Usuario adminGlobal = new Usuario();
            adminGlobal.setUsername("rf13_admin_global");
            adminGlobal.setContrasenia("secret");
            adminGlobal.setCorreo("rf13_global@test.com");
            adminGlobal.setApellido("Global");
            adminGlobal.setNombre("Admin");
            adminGlobal.setActivo(true);
            adminGlobal.setRol(rolGlobal);
            entityManager.persist(adminGlobal);

            AdminUnidad adminMat = new AdminUnidad();
            adminMat.setUsername("rf13_admin_mat");
            adminMat.setContrasenia("secret");
            adminMat.setCorreo("rf13_mat@test.com");
            adminMat.setApellido("Unidad");
            adminMat.setNombre("Mat");
            adminMat.setActivo(true);
            adminMat.setRol(rolUnidad);
            adminMat.setCargoNombre(com.atlas.atlas_backend.usuario.CargoAdminUnidad.DIRECTOR);
            adminMat.setUnidad(uMat);
            entityManager.persist(adminMat);

            Origen origen = new Origen();
            origen.setOrigenNombre("Planta RF13");
            entityManager.persist(origen);

            Caracter car = new Caracter();
            car.setCaracterNombre("Efectivo RF13");
            entityManager.persist(car);

            Categoria cat = new Categoria();
            cat.setCategoriaNombre("Adjunto RF13");
            entityManager.persist(cat);

            Dedicacion ded = new Dedicacion();
            ded.setDedicacionNombre("Exclusiva RF13");
            ded.setDedicacionHoras(40);
            entityManager.persist(ded);

            MotivoLicencia motivo = new MotivoLicencia();
            motivo.setId(601);
            motivo.setNombre("Enfermedad RF13");
            motivo.setDiasCorresp(30);
            entityManager.persist(motivo);

            PersistedTriple d1 = persistDocente(rolDoc, "rf13_doc1", 9501, 70000001L, 20700000001L,
                    "Activo", "Activo", "Asignado", 9601L, origen, car, cat, ded, uMat);

            Designacion des1Second = new Designacion();
            des1Second.setDesignacionNumeroResolucion("RES-9501-B");
            des1Second.setDesignacionFechaInicio(LocalDate.of(2026, 1, 1));
            des1Second.setDesignacionFechaFin(LocalDate.of(2027, 12, 31));
            des1Second.setDesignacionEstadoActual("Activo");
            des1Second.setUsuarioId(d1.docente().getId());
            entityManager.persist(des1Second);

            Cargo cargo1Second = new Cargo();
            cargo1Second.setCodigo(9602L);
            cargo1Second.setHorasOcupadas(10);
            cargo1Second.setFechaCreacion(LocalDate.of(2025, 1, 1));
            cargo1Second.setOrigen(origen);
            cargo1Second.setCaracter(car);
            cargo1Second.setCategoria(cat);
            cargo1Second.setDedicacion(ded);
            cargo1Second.setDesignacion(des1Second);
            cargo1Second.setUnidad(uMat);
            cargo1Second.setEstado("Asignado");
            entityManager.persist(cargo1Second);

            PersistedTriple d2 = persistDocente(rolDoc, "rf13_doc2", 9502, 70000002L, 20700000002L,
                    "Activo", "Activo", "Asignado", 9603L, origen, car, cat, ded, uHist);

            PersistedTriple d3 = persistDocente(rolDoc, "rf13_doc3", 9503, 70000003L, 20700000003L,
                    "Activo", "Activo", "Asignado", 9604L, origen, car, cat, ded, uMat);

            entityManager.flush();
            return new Rf13Fixtures(
                    uMat.getUnidadId(), uHist.getUnidadId(),
                    d1.docente().getId(), d1.designacion().getDesignacionId(), d1.cargo().getId(),
                    des1Second.getDesignacionId(), cargo1Second.getId(),
                    d2.docente().getId(), d2.designacion().getDesignacionId(), d2.cargo().getId(),
                    d3.docente().getId(), d3.designacion().getDesignacionId(), d3.cargo().getId());
        }));

        // 1. Doc 1 submits immediate leave (starts today)
        String sol1Json = """
                {
                  "designacionId": %d,
                  "motivoId": 601,
                  "fechaInicio": "%s",
                  "cantidadDias": 20,
                  "observaciones": "Reposo inmediato"
                }
                """.formatted(fx.des1Id(), today);
        String sol1Resp = mockMvc.perform(multipart("/api/licencias/solicitar")
                        .file(new MockMultipartFile("solicitud", "", MediaType.APPLICATION_JSON_VALUE, sol1Json.getBytes(StandardCharsets.UTF_8)))
                        .with(Objects.requireNonNull(user("rf13_doc1").roles("DOCENTE"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int lic1Id = objectMapper.readTree(sol1Resp).get("id").asInt();

        // 2. Doc 2 (Historia) submits future leave (starts in 10 days)
        String sol2Json = """
                {
                  "designacionId": %d,
                  "motivoId": 601,
                  "fechaInicio": "%s",
                  "cantidadDias": 4,
                  "observaciones": "Cirugía programada"
                }
                """.formatted(fx.des2Id(), today.plusDays(10));
        String sol2Resp = mockMvc.perform(multipart("/api/licencias/solicitar")
                        .file(new MockMultipartFile("solicitud", "", MediaType.APPLICATION_JSON_VALUE, sol2Json.getBytes(StandardCharsets.UTF_8)))
                        .with(Objects.requireNonNull(user("rf13_doc2").roles("DOCENTE"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int lic2Id = objectMapper.readTree(sol2Resp).get("id").asInt();

        // 3. Doc 3 (Mat) submits leave to be rejected
        String sol3Json = """
                {
                  "designacionId": %d,
                  "motivoId": 601,
                  "fechaInicio": "%s",
                  "cantidadDias": 3,
                  "observaciones": "Observacion docente original"
                }
                """.formatted(fx.des3Id(), today.plusDays(2));
        String sol3Resp = mockMvc.perform(multipart("/api/licencias/solicitar")
                        .file(new MockMultipartFile("solicitud", "", MediaType.APPLICATION_JSON_VALUE, sol3Json.getBytes(StandardCharsets.UTF_8)))
                        .with(Objects.requireNonNull(user("rf13_doc3").roles("DOCENTE"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int lic3Id = objectMapper.readTree(sol3Resp).get("id").asInt();

        // 4. List pending solicitudes: ADMIN_GLOBAL sees all 3; ADMIN_UNIDAD (Mat) sees only Mat (2), ignoring unidadId=Hist
        mockMvc.perform(get("/api/licencias/solicitudes")
                        .with(Objects.requireNonNull(user("rf13_admin_global").roles("ADMIN_GLOBAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/api/licencias/solicitudes")
                        .param("unidadId", String.valueOf(fx.unitHistId()))
                        .with(Objects.requireNonNull(user("rf13_admin_mat").roles("ADMIN_UNIDAD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // 5. ADMIN_UNIDAD (Mat) cannot review Historia's request (403), but can review Mat's (200)
        mockMvc.perform(get("/api/licencias/" + lic2Id)
                        .with(Objects.requireNonNull(user("rf13_admin_mat").roles("ADMIN_UNIDAD"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/licencias/" + lic1Id)
                        .with(Objects.requireNonNull(user("rf13_admin_mat").roles("ADMIN_UNIDAD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docenteLegajo").value(9501))
                .andExpect(jsonPath("$.observaciones").value("Reposo inmediato"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));

        // 6. Approve lic1 (immediate) with manual resolution
        mockMvc.perform(put("/api/licencias/" + lic1Id + "/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{\"nroResolucion\":\"RES-RF13/01\"}")
                        .with(Objects.requireNonNull(user("rf13_admin_mat").roles("ADMIN_UNIDAD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"))
                .andExpect(jsonPath("$.nroResolucion").value("RES-RF13/01"))
                .andExpect(jsonPath("$.estadoAplicadoInmediatamente").value(true))
                .andExpect(jsonPath("$.detalle.docenteLegajo").value(9501));

        transactionTemplate.executeWithoutResult(status -> {
            entityManager.clear();
            assertEquals("Licencia", entityManager.find(Docente.class, fx.doc1Id()).getEstado());
            assertEquals("Licencia", entityManager.find(Designacion.class, fx.des1Id()).getDesignacionEstadoActual());
            assertEquals("Licencia", entityManager.find(Cargo.class, fx.cargo1Id()).getEstado());
            List<Tramite> tramites = tramiteRepository.findAll();
            assertTrue(tramites.stream().anyMatch(t ->
                    t.getTipoTramite() == TipoTramite.SOLICITUD_LICENCIA
                            && Objects.equals(t.getEntidadReferenciaId(), lic1Id)
                            && t.getEstado() == EstadoTramite.FINALIZADO));
            assertTrue(tramites.stream().anyMatch(t ->
                    t.getTipoTramite() == TipoTramite.LICENCIA
                            && Objects.equals(t.getEntidadReferenciaId(), lic1Id)
                            && t.getEstado() == EstadoTramite.VIGENTE
                            && "RES-RF13/01".equals(t.getNroResolucion())));
        });

        // Owner DOCENTE can retrieve their approved leave details; other DOCENTE gets 403
        mockMvc.perform(get("/api/licencias/" + lic1Id)
                        .with(Objects.requireNonNull(user("rf13_doc1").roles("DOCENTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nroResolucion").value("RES-RF13/01"))
                .andExpect(jsonPath("$.estado").value("APROBADA"));

        mockMvc.perform(get("/api/licencias/" + lic1Id)
                        .with(Objects.requireNonNull(user("rf13_doc2").roles("DOCENTE"))))
                .andExpect(status().isForbidden());

        // 7. Overlap rules (R2-B):
        // 7a. Same designation overlap -> 409 Conflict
        Integer overlapSameDesId = Objects.requireNonNull(transactionTemplate.execute(status -> {
            Designacion d1Ref = entityManager.find(Designacion.class, fx.des1Id());
            d1Ref.setDesignacionEstadoActual("Activo");
            MotivoLicencia mRef = entityManager.find(MotivoLicencia.class, 601);
            Licencia l = new Licencia();
            l.setFechaInicio(today.plusDays(1));
            l.setFechaFinEstim(today.plusDays(4));
            l.setCantidadDias(3);
            l.setEstado("PENDIENTE");
            l.setMotivo(mRef);
            l.setDesignacion(d1Ref);
            entityManager.persist(l);
            entityManager.flush();
            return l.getId();
        }));

        mockMvc.perform(put("/api/licencias/" + overlapSameDesId + "/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}")
                        .with(Objects.requireNonNull(user("rf13_admin_global").roles("ADMIN_GLOBAL"))))
                .andExpect(status().isConflict());

        // Restore d1Ref to Licencia so GET /api/licencias regression check stays accurate
        transactionTemplate.executeWithoutResult(status -> {
            Designacion d1Ref = entityManager.find(Designacion.class, fx.des1Id());
            d1Ref.setDesignacionEstadoActual("Licencia");
            entityManager.flush();
        });

        // 7b. Different designation of same teacher -> 200 OK (allowed per R2-B)
        Integer overlapOtherDesId = Objects.requireNonNull(transactionTemplate.execute(status -> {
            Designacion d1SecondRef = entityManager.find(Designacion.class, fx.des1SecondId());
            MotivoLicencia mRef = entityManager.find(MotivoLicencia.class, 601);
            Licencia l = new Licencia();
            l.setFechaInicio(today.plusDays(1));
            l.setFechaFinEstim(today.plusDays(4));
            l.setCantidadDias(3);
            l.setEstado("PENDIENTE");
            l.setMotivo(mRef);
            l.setDesignacion(d1SecondRef);
            entityManager.persist(l);
            entityManager.flush();
            return l.getId();
        }));

        mockMvc.perform(put("/api/licencias/" + overlapOtherDesId + "/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}")
                        .with(Objects.requireNonNull(user("rf13_admin_global").roles("ADMIN_GLOBAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"));

        // 8. Approve lic2 (future start) without nroResolucion -> auto-generated code + deferred activation
        String lic2ApproveResp = mockMvc.perform(put("/api/licencias/" + lic2Id + "/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}")
                        .with(Objects.requireNonNull(user("rf13_admin_global").roles("ADMIN_GLOBAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"))
                .andExpect(jsonPath("$.estadoAplicadoInmediatamente").value(false))
                .andReturn().getResponse().getContentAsString();
        JsonNode lic2Node = objectMapper.readTree(lic2ApproveResp);
        assertEquals("LIC-" + lic2Id + "/" + today.getYear(), lic2Node.get("nroResolucion").asText());

        // Remains Activo/Asignado before start date
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.clear();
            assertEquals("Activo", entityManager.find(Docente.class, fx.doc2Id()).getEstado());
            assertEquals("Activo", entityManager.find(Designacion.class, fx.des2Id()).getDesignacionEstadoActual());
            assertEquals("Asignado", entityManager.find(Cargo.class, fx.cargo2Id()).getEstado());
        });

        // Scheduler runs on fechaInicio (today + 10) -> transitions to Licencia
        int activated = licenciaExpirationService.activarLicenciasProgramadas(today.plusDays(10));
        assertTrue(activated >= 1);
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.clear();
            assertEquals("Licencia", entityManager.find(Docente.class, fx.doc2Id()).getEstado());
            assertEquals("Licencia", entityManager.find(Designacion.class, fx.des2Id()).getDesignacionEstadoActual());
            assertEquals("Licencia", entityManager.find(Cargo.class, fx.cargo2Id()).getEstado());
        });

        // Scheduler runs after fechaFinEstim (today + 15) -> transitions back to Activo/Asignado and FINALIZADA
        licenciaExpirationService.sincronizarLicenciasVencidas(today.plusDays(15));
        transactionTemplate.executeWithoutResult(status -> {
            entityManager.clear();
            assertEquals("Activo", entityManager.find(Docente.class, fx.doc2Id()).getEstado());
            assertEquals("Activo", entityManager.find(Designacion.class, fx.des2Id()).getDesignacionEstadoActual());
            assertEquals("Asignado", entityManager.find(Cargo.class, fx.cargo2Id()).getEstado());
            assertEquals("FINALIZADA", entityManager.find(Licencia.class, lic2Id).getEstado());
        });

        // 9. Reject lic3 with motivoRechazo
        mockMvc.perform(put("/api/licencias/" + lic3Id + "/rechazar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{\"motivoRechazo\":\"Documentación incompleta\"}")
                        .with(Objects.requireNonNull(user("rf13_admin_mat").roles("ADMIN_UNIDAD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.detalle.observaciones").value("Observacion docente original"))
                .andExpect(jsonPath("$.detalle.motivoRechazo").value("Documentación incompleta"));

        transactionTemplate.executeWithoutResult(status -> {
            entityManager.clear();
            assertEquals("Activo", entityManager.find(Docente.class, fx.doc3Id()).getEstado());
            assertEquals("Activo", entityManager.find(Designacion.class, fx.des3Id()).getDesignacionEstadoActual());
            assertEquals("Asignado", entityManager.find(Cargo.class, fx.cargo3Id()).getEstado());
            List<Tramite> tramites = tramiteRepository.findAll();
            assertTrue(tramites.stream().anyMatch(t ->
                    t.getTipoTramite() == TipoTramite.SOLICITUD_LICENCIA
                            && Objects.equals(t.getEntidadReferenciaId(), lic3Id)
                            && t.getEstado() == EstadoTramite.ANULADO));
        });

        // Re-approving a RECHAZADA request -> 409 Conflict
        mockMvc.perform(put("/api/licencias/" + lic3Id + "/aprobar")
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("{}")
                        .with(Objects.requireNonNull(user("rf13_admin_mat").roles("ADMIN_UNIDAD"))))
                .andExpect(status().isConflict());

        // Regression check: GET /api/licencias excludes PENDIENTE and RECHAZADA requests
        mockMvc.perform(get("/api/licencias")
                        .with(Objects.requireNonNull(user("rf13_admin_global").roles("ADMIN_GLOBAL"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].nroResolucion").value("RES-RF13/01"));
    }

    private record PersistedTriple(Docente docente, Designacion designacion, Cargo cargo) {}

    private PersistedTriple persistDocente(
            Rol rolDocente,
            String username,
            Integer legajo,
            Long dni,
            Long cuil,
            String docenteEstado,
            String designacionEstado,
            String cargoEstado,
            Long cargoCodigo,
            Origen origen,
            Caracter caracter,
            Categoria categoria,
            Dedicacion dedicacion,
            Unidad unidad) {
        Docente doc = new Docente();
        doc.setUsername(username);
        doc.setContrasenia("secret");
        doc.setCorreo(username + "@test.com");
        doc.setApellido("Apellido");
        doc.setNombre("Nombre");
        doc.setActivo(true);
        doc.setRol(rolDocente);
        doc.setLegajo(legajo);
        doc.setTipoDni("DNI");
        doc.setDni(dni);
        doc.setCuil(cuil);
        doc.setEmailInstitucional(username + "@uni.edu");
        doc.setFechaIngreso(LocalDate.of(2020, 1, 1));
        doc.setEstado(docenteEstado);
        entityManager.persist(doc);

        Designacion des = new Designacion();
        des.setDesignacionNumeroResolucion("RES-" + legajo);
        des.setDesignacionFechaInicio(LocalDate.of(2026, 1, 1));
        des.setDesignacionFechaFin(LocalDate.of(2027, 12, 31));
        des.setDesignacionEstadoActual(designacionEstado);
        des.setUsuarioId(doc.getId());
        entityManager.persist(des);

        Cargo cargo = new Cargo();
        cargo.setCodigo(cargoCodigo);
        cargo.setHorasOcupadas(10);
        cargo.setFechaCreacion(LocalDate.of(2025, 1, 1));
        cargo.setOrigen(origen);
        cargo.setCaracter(caracter);
        cargo.setCategoria(categoria);
        cargo.setDedicacion(dedicacion);
        cargo.setDesignacion(des);
        cargo.setUnidad(unidad);
        cargo.setEstado(cargoEstado);
        entityManager.persist(cargo);

        return new PersistedTriple(doc, des, cargo);
    }
}
