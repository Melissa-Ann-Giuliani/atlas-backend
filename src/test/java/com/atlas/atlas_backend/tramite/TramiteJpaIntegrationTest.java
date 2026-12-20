package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.unidad.TipoUnidad;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminGlobal;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.Auditor;
import com.atlas.atlas_backend.usuario.CargoAdminGlobal;
import com.atlas.atlas_backend.usuario.CargoAdminUnidad;
import com.atlas.atlas_backend.usuario.CargoAuditor;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.Permiso;
import com.atlas.atlas_backend.usuario.Rol;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@Transactional
class TramiteJpaIntegrationTest {

    @Autowired
    private TramiteService tramiteService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockBean
    private JavaMailSender mailSender;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void consultarHistorial_FiltrosYRbacPorUnidadYRol_EndToEnd() {
        record Fixture(Integer adminGlobalId, Integer doc1Id, Integer doc2Id, Integer unidad1Id, Integer unidad2Id) {}

        Fixture fixture = transactionTemplate.execute(status -> {
            Permiso permiso = new Permiso();
            permiso.setNombre("TRAMITE_TEST_PERM");
            entityManager.persist(permiso);

            Rol rolGlobal = new Rol();
            rolGlobal.setNombre("ADMIN_GLOBAL");
            rolGlobal.setPermisos(Set.of(permiso));
            entityManager.persist(rolGlobal);

            Rol rolUnidad = new Rol();
            rolUnidad.setNombre("ADMIN_UNIDAD");
            rolUnidad.setPermisos(Set.of(permiso));
            entityManager.persist(rolUnidad);

            Rol rolAuditor = new Rol();
            rolAuditor.setNombre("AUDITOR");
            rolAuditor.setPermisos(Set.of(permiso));
            entityManager.persist(rolAuditor);

            Rol rolDocente = new Rol();
            rolDocente.setNombre("DOCENTE");
            rolDocente.setPermisos(Set.of(permiso));
            entityManager.persist(rolDocente);

            TipoUnidad tipoUnidad = new TipoUnidad();
            tipoUnidad.setNombre("Facultad_TramiteTest");
            entityManager.persist(tipoUnidad);

            Unidad u1 = new Unidad();
            u1.setUnidadNombre("Unidad Uno Tramite");
            u1.setTipoUnidad(tipoUnidad);
            entityManager.persist(u1);

            Unidad u2 = new Unidad();
            u2.setUnidadNombre("Unidad Dos Tramite");
            u2.setTipoUnidad(tipoUnidad);
            entityManager.persist(u2);

            AdminGlobal adminGlobal = new AdminGlobal();
            adminGlobal.setUsername("ag_tramite_test");
            adminGlobal.setContrasenia("pass");
            adminGlobal.setCorreo("ag_tramite@test.com");
            adminGlobal.setNombre("Global");
            adminGlobal.setApellido("Admin");
            adminGlobal.setActivo(true);
            adminGlobal.setRol(rolGlobal);
            adminGlobal.setCargoNombre(CargoAdminGlobal.DESPACHO);
            entityManager.persist(adminGlobal);

            AdminUnidad adminU1 = new AdminUnidad();
            adminU1.setUsername("au1_tramite_test");
            adminU1.setContrasenia("pass");
            adminU1.setCorreo("au1_tramite@test.com");
            adminU1.setNombre("Unidad1");
            adminU1.setApellido("Admin");
            adminU1.setActivo(true);
            adminU1.setRol(rolUnidad);
            adminU1.setCargoNombre(CargoAdminUnidad.DIRECTOR);
            adminU1.setUnidad(u1);
            entityManager.persist(adminU1);

            Auditor auditor = new Auditor();
            auditor.setUsername("aud_tramite_test");
            auditor.setContrasenia("pass");
            auditor.setCorreo("aud_tramite@test.com");
            auditor.setNombre("Carlos");
            auditor.setApellido("Auditor");
            auditor.setActivo(true);
            auditor.setRol(rolAuditor);
            auditor.setCargoNombre(CargoAuditor.DECANO);
            entityManager.persist(auditor);

            Docente doc1 = new Docente();
            doc1.setUsername("doc1_tramite_test");
            doc1.setContrasenia("pass");
            doc1.setCorreo("doc1_tramite@test.com");
            doc1.setEmailInstitucional("doc1_tramite@test.com");
            doc1.setNombre("Juan");
            doc1.setApellido("Perez");
            doc1.setActivo(true);
            doc1.setRol(rolDocente);
            doc1.setDni(40111222L);
            doc1.setCuil(20401112221L);
            doc1.setFechaIngreso(LocalDate.of(2020, 1, 1));
            doc1.setEstado("Activo");
            entityManager.persist(doc1);

            Docente doc2 = new Docente();
            doc2.setUsername("doc2_tramite_test");
            doc2.setContrasenia("pass");
            doc2.setCorreo("doc2_tramite@test.com");
            doc2.setEmailInstitucional("doc2_tramite@test.com");
            doc2.setNombre("Maria");
            doc2.setApellido("Gomez");
            doc2.setActivo(true);
            doc2.setRol(rolDocente);
            doc2.setDni(40222333L);
            doc2.setCuil(27402223331L);
            doc2.setFechaIngreso(LocalDate.of(2021, 1, 1));
            doc2.setEstado("Activo");
            entityManager.persist(doc2);

            // Tramite 1: DESIGNACION for doc1 in U1
            Tramite t1 = new Tramite();
            t1.setTipoTramite(TipoTramite.DESIGNACION);
            t1.setFechaHora(LocalDateTime.of(2026, 3, 10, 9, 0));
            t1.setEstado(EstadoTramite.VIGENTE);
            t1.setDocente(doc1);
            t1.setUnidad(u1);
            t1.setUsuarioResponsable(adminGlobal);
            t1.setEntidadReferenciaId(101);
            t1.setNroResolucion("RES-101/26");
            t1.setDescripcion("Registro de designación");
            entityManager.persist(t1);

            // Tramite 2: LICENCIA for doc2 in U2
            Tramite t2 = new Tramite();
            t2.setTipoTramite(TipoTramite.LICENCIA);
            t2.setFechaHora(LocalDateTime.of(2026, 3, 11, 11, 30));
            t2.setEstado(EstadoTramite.VIGENTE);
            t2.setDocente(doc2);
            t2.setUnidad(u2);
            t2.setUsuarioResponsable(adminGlobal);
            t2.setEntidadReferenciaId(202);
            t2.setNroResolucion("RES-202/26");
            t2.setDescripcion("Licencia anual");
            entityManager.persist(t2);

            // Tramite 3: MODIFICACION_DATOS for doc1 in U1
            Tramite t3 = new Tramite();
            t3.setTipoTramite(TipoTramite.MODIFICACION_DATOS);
            t3.setFechaHora(LocalDateTime.of(2026, 3, 12, 16, 0));
            t3.setEstado(EstadoTramite.REGISTRADO);
            t3.setDocente(doc1);
            t3.setUnidad(u1);
            t3.setUsuarioResponsable(adminU1);
            t3.setEntidadReferenciaId(doc1.getId());
            t3.setDescripcion("Modificación de datos: domicilio");
            entityManager.persist(t3);

            entityManager.flush();
            return new Fixture(adminGlobal.getId(), doc1.getId(), doc2.getId(), u1.getUnidadId(), u2.getUnidadId());
        });

        assertNotNull(fixture);

        // 1. ADMIN_UNIDAD (U1) -> only sees U1 trámites (t3, t1), even if passing unidad2Id!
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("au1_tramite_test", "pass", List.of()));
        Page<TramiteResponseDTO> unitResult = tramiteService.consultarHistorial(
                null, null, null, null, null, null, null, fixture.unidad2Id(), PageRequest.of(0, 20));
        assertEquals(2, unitResult.getTotalElements());
        assertEquals("MODIFICACION_DATOS", unitResult.getContent().get(0).getTipoTramite());
        assertEquals("DESIGNACION", unitResult.getContent().get(1).getTipoTramite());
        assertTrue(unitResult.getContent().stream().allMatch(t -> fixture.unidad1Id().equals(t.getUnidadId())));

        // 2. AUDITOR -> sees all 3 trámites ordered fechaHora DESC (t3, t2, t1)
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("aud_tramite_test", "pass", List.of()));
        Page<TramiteResponseDTO> auditorResult = tramiteService.consultarHistorial(
                null, null, null, null, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), null, null,
                PageRequest.of(0, 20));
        assertEquals(3, auditorResult.getTotalElements());
        assertEquals("MODIFICACION_DATOS", auditorResult.getContent().get(0).getTipoTramite());
        assertEquals("LICENCIA", auditorResult.getContent().get(1).getTipoTramite());
        assertEquals("DESIGNACION", auditorResult.getContent().get(2).getTipoTramite());

        // 3. actualizarEstado transitions LICENCIA 202 to FINALIZADO
        tramiteService.actualizarEstado(TipoTramite.LICENCIA, 202, EstadoTramite.FINALIZADO);

        // 4. Combined filter as ADMIN_GLOBAL (docente="gomez", tipoTramite=LICENCIA, estado=FINALIZADO, date range)
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ag_tramite_test", "pass", List.of()));
        Page<TramiteResponseDTO> filtered = tramiteService.consultarHistorial(
                null,
                "gomez",
                TipoTramite.LICENCIA,
                EstadoTramite.FINALIZADO,
                LocalDate.of(2026, 3, 11),
                LocalDate.of(2026, 3, 11),
                fixture.adminGlobalId(),
                fixture.unidad2Id(),
                PageRequest.of(0, 20));
        assertEquals(1, filtered.getTotalElements());
        assertEquals("Gomez, Maria", filtered.getContent().get(0).getDocenteNombreCompleto());
        assertEquals("FINALIZADO", filtered.getContent().get(0).getEstado());

        // 5. No matching trámites returns empty 200-ready Page
        Page<TramiteResponseDTO> empty = tramiteService.consultarHistorial(
                null, "Inexistente", null, null, null, null, null, null, PageRequest.of(0, 20));
        assertEquals(0, empty.getTotalElements());
        assertTrue(empty.getContent().isEmpty());
    }
}
