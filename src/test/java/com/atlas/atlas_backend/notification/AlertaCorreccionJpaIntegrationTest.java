package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.caracter.Caracter;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.categoria.Categoria;
import com.atlas.atlas_backend.dedicacion.Dedicacion;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.origen.Origen;
import com.atlas.atlas_backend.unidad.TipoUnidad;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
class AlertaCorreccionJpaIntegrationTest {

    @Autowired
    private AlertaCorreccionService alertaCorreccionService;

    @Autowired
    private AlertaCorreccionRepository alertaCorreccionRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockBean
    private JavaMailSender mailSender;

    @Test
    void flujoCompletoNotificacionYAislamientoPorUnidad_EndToEnd() {
        record Fixture(
                Integer docU1Id,
                Integer docU2Id,
                Integer docSinUnidadId,
                Integer unidad1Id,
                Integer unidad2Id) {}

        Fixture fx = transactionTemplate.execute(status -> {
            Permiso perm = new Permiso();
            perm.setNombre("RF41_PERM");
            entityManager.persist(perm);

            Rol rolGlobal = new Rol();
            rolGlobal.setNombre("ADMIN_GLOBAL");
            rolGlobal.setPermisos(Set.of(perm));
            entityManager.persist(rolGlobal);

            Rol rolUnidad = new Rol();
            rolUnidad.setNombre("ADMIN_UNIDAD");
            rolUnidad.setPermisos(Set.of(perm));
            entityManager.persist(rolUnidad);

            Rol rolAuditor = new Rol();
            rolAuditor.setNombre("AUDITOR");
            rolAuditor.setPermisos(Set.of(perm));
            entityManager.persist(rolAuditor);

            Rol rolDocente = new Rol();
            rolDocente.setNombre("DOCENTE");
            rolDocente.setPermisos(Set.of(perm));
            entityManager.persist(rolDocente);

            TipoUnidad tipo = new TipoUnidad();
            tipo.setNombre("Depto_RF41");
            entityManager.persist(tipo);

            Unidad u1 = new Unidad();
            u1.setUnidadNombre("RF41 Unidad Uno");
            u1.setTipoUnidad(tipo);
            entityManager.persist(u1);

            Unidad u2 = new Unidad();
            u2.setUnidadNombre("RF41 Unidad Dos");
            u2.setTipoUnidad(tipo);
            entityManager.persist(u2);

            AdminGlobal ag = new AdminGlobal();
            ag.setUsername("rf41_ag");
            ag.setContrasenia("pass");
            ag.setCorreo("rf41.ag@uni.edu");
            ag.setNombre("Global");
            ag.setApellido("RF41");
            ag.setActivo(true);
            ag.setRol(rolGlobal);
            ag.setCargoNombre(CargoAdminGlobal.DESPACHO);
            entityManager.persist(ag);

            AdminUnidad au1 = new AdminUnidad();
            au1.setUsername("rf41_au1");
            au1.setContrasenia("pass");
            au1.setCorreo("rf41.au1@uni.edu");
            au1.setNombre("AdminU1");
            au1.setApellido("RF41");
            au1.setActivo(true);
            au1.setRol(rolUnidad);
            au1.setCargoNombre(CargoAdminUnidad.DIRECTOR);
            au1.setUnidad(u1);
            entityManager.persist(au1);

            AdminUnidad au2 = new AdminUnidad();
            au2.setUsername("rf41_au2");
            au2.setContrasenia("pass");
            au2.setCorreo("rf41.au2@uni.edu");
            au2.setNombre("AdminU2");
            au2.setApellido("RF41");
            au2.setActivo(true);
            au2.setRol(rolUnidad);
            au2.setCargoNombre(CargoAdminUnidad.DIRECTOR);
            au2.setUnidad(u2);
            entityManager.persist(au2);

            Auditor auditor = new Auditor();
            auditor.setUsername("rf41_auditor");
            auditor.setContrasenia("pass");
            auditor.setCorreo("rf41.auditor@uni.edu");
            auditor.setNombre("Auditor");
            auditor.setApellido("RF41");
            auditor.setActivo(true);
            auditor.setRol(rolAuditor);
            auditor.setCargoNombre(CargoAuditor.values()[0]);
            entityManager.persist(auditor);

            Docente docU1 = persistDocente(rolDocente, "rf41_doc1", 94101, 39410001L, 20394100017L, "doc1.rf41@uni.edu", "Calle 1");
            Docente docU2 = persistDocente(rolDocente, "rf41_doc2", 94102, 39410002L, 20394100027L, "doc2.rf41@uni.edu", "Calle 2");
            Docente docSinUnidad = persistDocente(rolDocente, "rf41_doc3", 94103, 39410003L, 20394100037L, "doc3.rf41@uni.edu", "Calle 3");

            Origen origen = new Origen();
            origen.setOrigenNombre("RF41 Origen");
            entityManager.persist(origen);

            Caracter caracter = new Caracter();
            caracter.setCaracterNombre("RF41 Regular");
            entityManager.persist(caracter);

            Categoria categoria = new Categoria();
            categoria.setCategoriaNombre("RF41 Titular");
            entityManager.persist(categoria);

            Dedicacion dedicacion = new Dedicacion();
            dedicacion.setDedicacionNombre("RF41 Simple");
            dedicacion.setDedicacionHoras(10);
            entityManager.persist(dedicacion);

            persistDesignacionYCargo(docU1.getId(), "RF41-RES-1", 941001L, u1, origen, caracter, categoria, dedicacion);
            persistDesignacionYCargo(docU2.getId(), "RF41-RES-2", 941002L, u2, origen, caracter, categoria, dedicacion);

            entityManager.flush();
            return new Fixture(docU1.getId(), docU2.getId(), docSinUnidad.getId(), u1.getUnidadId(), u2.getUnidadId());
        });

        assertNotNull(fx);

        // 1. Docente U1 reports own DOMICILIO -> notifies AdminUnidad U1 + AdminGlobal (at least 2)
        AlertaCorreccionResponseDTO a1 = alertaCorreccionService.notificarErrorDocente(
                fx.docU1Id(),
                new NotificarErrorDocenteRequest(CampoDocente.DOMICILIO, "Domicilio incorrecto", null),
                "rf41_doc1");
        assertEquals("PENDIENTE", a1.getEstado());
        assertEquals("Calle 1", a1.getValorActual());
        assertTrue(a1.getDestinatariosNotificados() >= 2);

        // Duplicate PENDIENTE for same (docente, campo) fails with 409
        assertThrows(ResponseStatusException.class, () -> alertaCorreccionService.notificarErrorDocente(
                fx.docU1Id(),
                new NotificarErrorDocenteRequest(CampoDocente.DOMICILIO, "Repetido", null),
                "rf41_auditor"));

        // 2. Auditor reports error on Docente U2 and Docente sin unidad
        AlertaCorreccionResponseDTO a2 = alertaCorreccionService.notificarErrorDocente(
                fx.docU2Id(),
                new NotificarErrorDocenteRequest(CampoDocente.CUIL, "CUIL erróneo", null),
                "rf41_auditor");
        AlertaCorreccionResponseDTO a3 = alertaCorreccionService.notificarErrorDocente(
                fx.docSinUnidadId(),
                new NotificarErrorDocenteRequest(CampoDocente.EMAIL_INSTITUCIONAL, null, null),
                "rf41_auditor");

        assertTrue(alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                fx.docU1Id(), CampoDocente.DOMICILIO, EstadoAlertaCorreccion.PENDIENTE));

        // 3. Admin Unidad 1 lists alerts (even passing unidadId=u2) -> only sees a1
        Page<AlertaCorreccionResponseDTO> u1Page = alertaCorreccionService.listarAlertas(
                EstadoAlertaCorreccion.PENDIENTE, null, fx.unidad2Id(), PageRequest.of(0, 20), "rf41_au1");
        assertEquals(1, u1Page.getTotalElements());
        assertEquals(a1.getId(), u1Page.getContent().get(0).getId());

        // 4. Admin Global lists all pending alerts -> sees a1, a2, a3
        Page<AlertaCorreccionResponseDTO> globalPage = alertaCorreccionService.listarAlertas(
                EstadoAlertaCorreccion.PENDIENTE, null, null, PageRequest.of(0, 20), "rf41_ag");
        assertTrue(globalPage.getTotalElements() >= 3);
        assertTrue(globalPage.getContent().stream().anyMatch(x -> x.getId().equals(a3.getId())));

        // 5. Admin Unidad 1 cannot resolve alert belonging to U2
        assertThrows(AccessDeniedException.class, () -> alertaCorreccionService.actualizarEstado(
                a2.getId(), EstadoAlertaCorreccion.RESUELTA, "rf41_au1"));

        // 6. Admin Unidad 1 resolves a1 -> succeeds and allows future alert on same field
        AlertaCorreccionResponseDTO resolved = alertaCorreccionService.actualizarEstado(
                a1.getId(), EstadoAlertaCorreccion.RESUELTA, "rf41_au1");
        assertEquals("RESUELTA", resolved.getEstado());
        assertNotNull(resolved.getFechaResolucion());
        assertEquals("rf41_au1", resolved.getResueltoPor().getUsername());
    }

    private Docente persistDocente(
            Rol rolDocente, String username, Integer legajo, Long dni, Long cuil, String email, String domicilio) {
        Docente d = new Docente();
        d.setUsername(username);
        d.setContrasenia("pass");
        d.setCorreo(email);
        d.setNombre("Nombre_" + username);
        d.setApellido("Apellido_" + username);
        d.setActivo(true);
        d.setRol(rolDocente);
        d.setLegajo(legajo);
        d.setTipoDni("DNI");
        d.setDni(dni);
        d.setCuil(cuil);
        d.setEmailInstitucional(email);
        d.setFechaIngreso(LocalDate.of(2021, 1, 1));
        d.setDomicilio(domicilio);
        d.setEstado("Activo");
        entityManager.persist(d);
        return d;
    }

    private void persistDesignacionYCargo(
            Integer docenteId,
            String nroResolucion,
            Long codigoCargo,
            Unidad unidad,
            Origen origen,
            Caracter caracter,
            Categoria categoria,
            Dedicacion dedicacion) {
        Designacion des = new Designacion();
        des.setUsuarioId(docenteId);
        des.setDesignacionNumeroResolucion(nroResolucion);
        des.setDesignacionFechaInicio(LocalDate.of(2025, 1, 1));
        des.setDesignacionEstadoActual("Activa");
        entityManager.persist(des);

        Cargo cargo = new Cargo();
        cargo.setCodigo(codigoCargo);
        cargo.setHorasOcupadas(10);
        cargo.setFechaCreacion(LocalDate.of(2025, 1, 1));
        cargo.setOrigen(origen);
        cargo.setCaracter(caracter);
        cargo.setCategoria(categoria);
        cargo.setDedicacion(dedicacion);
        cargo.setDesignacion(des);
        cargo.setUnidad(unidad);
        cargo.setEstado("Asignado");
        entityManager.persist(cargo);
    }
}
