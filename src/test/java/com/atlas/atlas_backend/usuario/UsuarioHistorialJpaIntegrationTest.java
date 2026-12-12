package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.caracter.Caracter;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.categoria.Categoria;
import com.atlas.atlas_backend.dedicacion.Dedicacion;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.licencia.Licencia;
import com.atlas.atlas_backend.licencia.MotivoLicencia;
import com.atlas.atlas_backend.origen.Origen;
import com.atlas.atlas_backend.unidad.TipoUnidad;
import com.atlas.atlas_backend.unidad.Unidad;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@Transactional
class UsuarioHistorialJpaIntegrationTest {

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private EntityManager entityManager;

    @MockBean
    private JavaMailSender mailSender;

    @Test
    void consultarHistorialUsuarios_OrdenCronologicoFiltrosYRbacUnidad_EndToEnd() {
        Permiso permiso = new Permiso();
        permiso.setNombre("HIST_TEST_PERM");
        entityManager.persist(permiso);

        Rol rolGlobal = new Rol();
        rolGlobal.setNombre("Administrador Global");
        rolGlobal.setPermisos(Set.of(permiso));
        entityManager.persist(rolGlobal);

        Rol rolUnidad = new Rol();
        rolUnidad.setNombre("Administrador de Unidad");
        rolUnidad.setPermisos(Set.of(permiso));
        entityManager.persist(rolUnidad);

        Rol rolAuditor = new Rol();
        rolAuditor.setNombre("Auditor");
        rolAuditor.setPermisos(Set.of(permiso));
        entityManager.persist(rolAuditor);

        Rol rolDocente = new Rol();
        rolDocente.setNombre("Docente");
        rolDocente.setPermisos(Set.of(permiso));
        entityManager.persist(rolDocente);

        TipoUnidad tipoUnidad = new TipoUnidad();
        tipoUnidad.setNombre("Dept_HistTest");
        entityManager.persist(tipoUnidad);

        Unidad u1 = new Unidad();
        u1.setUnidadNombre("Unidad Uno Hist");
        u1.setTipoUnidad(tipoUnidad);
        entityManager.persist(u1);

        Unidad u2 = new Unidad();
        u2.setUnidadNombre("Unidad Dos Hist");
        u2.setTipoUnidad(tipoUnidad);
        entityManager.persist(u2);

        Origen origen = new Origen();
        origen.setOrigenNombre("Presupuesto Hist");
        entityManager.persist(origen);

        Caracter caracter = new Caracter();
        caracter.setCaracterNombre("Regular Hist");
        entityManager.persist(caracter);

        Categoria catTitular = new Categoria();
        catTitular.setCategoriaNombre("Titular");
        entityManager.persist(catTitular);

        Categoria catAdjunto = new Categoria();
        catAdjunto.setCategoriaNombre("Adjunto");
        entityManager.persist(catAdjunto);

        Dedicacion dedicacion = new Dedicacion();
        dedicacion.setDedicacionNombre("Exclusiva");
        dedicacion.setDedicacionHoras(40);
        entityManager.persist(dedicacion);

        MotivoLicencia motivo = new MotivoLicencia();
        motivo.setId(9901);
        motivo.setNombre("Enfermedad");
        motivo.setDiasCorresp(30);
        entityManager.persist(motivo);

        // 1. AdminGlobal (oldest)
        AdminGlobal adminGlobal = new AdminGlobal();
        adminGlobal.setUsername("rf38_ag");
        adminGlobal.setContrasenia("pass");
        adminGlobal.setCorreo("rf38_ag@test.com");
        adminGlobal.setNombre("Ana");
        adminGlobal.setApellido("GlobalRF38");
        adminGlobal.setActivo(true);
        adminGlobal.setRol(rolGlobal);
        adminGlobal.setCargoNombre(CargoAdminGlobal.DIRECCION_DE_PERSONAL);
        adminGlobal.setFechaCreacion(LocalDate.of(2026, 1, 10));
        adminGlobal.setUltimoAcceso(LocalDateTime.of(2026, 6, 1, 9, 0));
        entityManager.persist(adminGlobal);

        // 2. AdminUnidad U1
        AdminUnidad adminU1 = new AdminUnidad();
        adminU1.setUsername("rf38_au1");
        adminU1.setContrasenia("pass");
        adminU1.setCorreo("rf38_au1@test.com");
        adminU1.setNombre("Bruno");
        adminU1.setApellido("Unidad1RF38");
        adminU1.setActivo(true);
        adminU1.setRol(rolUnidad);
        adminU1.setCargoNombre(CargoAdminUnidad.DIRECTOR);
        adminU1.setUnidad(u1);
        adminU1.setFechaCreacion(LocalDate.of(2026, 2, 10));
        entityManager.persist(adminU1);

        // 3. Auditor
        Auditor auditor = new Auditor();
        auditor.setUsername("rf38_aud");
        auditor.setContrasenia("pass");
        auditor.setCorreo("rf38_aud@test.com");
        auditor.setNombre("Carla");
        auditor.setApellido("AuditorRF38");
        auditor.setActivo(true);
        auditor.setRol(rolAuditor);
        auditor.setCargoNombre(CargoAuditor.DECANO);
        auditor.setFechaCreacion(LocalDate.of(2026, 3, 10));
        entityManager.persist(auditor);

        // 4. Docente U1 en licencia (activo=true, active Licencia today)
        Docente docLicU1 = new Docente();
        docLicU1.setUsername("rf38_doc_lic");
        docLicU1.setContrasenia("pass");
        docLicU1.setCorreo("rf38_doc_lic@test.com");
        docLicU1.setEmailInstitucional("rf38_doc_lic@test.com");
        docLicU1.setNombre("Diego");
        docLicU1.setApellido("LicenciaRF38");
        docLicU1.setActivo(true);
        docLicU1.setRol(rolDocente);
        docLicU1.setDni(40111222L);
        docLicU1.setCuil(20401112221L);
        docLicU1.setFechaIngreso(LocalDate.of(2020, 1, 1));
        docLicU1.setEstado("Activo");
        docLicU1.setFechaCreacion(LocalDate.of(2026, 4, 10));
        entityManager.persist(docLicU1);

        // 5. Docente U1 dado de baja (activo=false, historical cargo in U1) — same date as #4 to test id DESC tie-breaker
        Docente docBajaU1 = new Docente();
        docBajaU1.setUsername("rf38_doc_baja");
        docBajaU1.setContrasenia("pass");
        docBajaU1.setCorreo("rf38_doc_baja@test.com");
        docBajaU1.setEmailInstitucional("rf38_doc_baja@test.com");
        docBajaU1.setNombre("Elena");
        docBajaU1.setApellido("BajaRF38");
        docBajaU1.setActivo(false);
        docBajaU1.setRol(rolDocente);
        docBajaU1.setDni(40222333L);
        docBajaU1.setCuil(27402223331L);
        docBajaU1.setFechaIngreso(LocalDate.of(2019, 1, 1));
        docBajaU1.setEstado("Inactivo");
        docBajaU1.setFechaCreacion(LocalDate.of(2026, 4, 10));
        entityManager.persist(docBajaU1);

        // 6. Docente U2 activo (newest)
        Docente docU2 = new Docente();
        docU2.setUsername("rf38_doc_u2");
        docU2.setContrasenia("pass");
        docU2.setCorreo("rf38_doc_u2@test.com");
        docU2.setEmailInstitucional("rf38_doc_u2@test.com");
        docU2.setNombre("Fabio");
        docU2.setApellido("Unidad2RF38");
        docU2.setActivo(true);
        docU2.setRol(rolDocente);
        docU2.setDni(40333444L);
        docU2.setCuil(20403334441L);
        docU2.setFechaIngreso(LocalDate.of(2022, 1, 1));
        docU2.setEstado("Activo");
        docU2.setFechaCreacion(LocalDate.of(2026, 5, 10));
        entityManager.persist(docU2);

        // Designaciones, Cargos & Licencias
        Designacion desLic = new Designacion();
        desLic.setDesignacionNumeroResolucion("RES-RF38-1");
        desLic.setDesignacionFechaInicio(LocalDate.of(2024, 1, 1));
        desLic.setDesignacionFechaFin(LocalDate.now().plusYears(1));
        desLic.setDesignacionEstadoActual("Licencia");
        desLic.setUsuarioId(docLicU1.getId());
        entityManager.persist(desLic);

        Cargo cargoLic = new Cargo();
        cargoLic.setCodigo(900001L);
        cargoLic.setHorasOcupadas(40);
        cargoLic.setFechaCreacion(LocalDate.of(2024, 1, 1));
        cargoLic.setOrigen(origen);
        cargoLic.setCaracter(caracter);
        cargoLic.setCategoria(catTitular);
        cargoLic.setDedicacion(dedicacion);
        cargoLic.setDesignacion(desLic);
        cargoLic.setUnidad(u1);
        cargoLic.setEstado("Licencia");
        entityManager.persist(cargoLic);

        Licencia lic = new Licencia();
        lic.setNroResolucion("LIC-RF38-1");
        lic.setFechaInicio(LocalDate.now().minusDays(3));
        lic.setFechaFin(LocalDate.now().plusDays(10));
        lic.setMotivo(motivo);
        lic.setCantidadDias(14);
        lic.setEstado("APROBADA");
        lic.setDesignacion(desLic);
        entityManager.persist(lic);

        Designacion desHist = new Designacion();
        desHist.setDesignacionNumeroResolucion("RES-RF38-2");
        desHist.setDesignacionFechaInicio(LocalDate.of(2021, 1, 1));
        desHist.setDesignacionFechaFin(LocalDate.of(2023, 12, 31));
        desHist.setDesignacionEstadoActual("Finalizada");
        desHist.setUsuarioId(docBajaU1.getId());
        entityManager.persist(desHist);

        Cargo cargoHist = new Cargo();
        cargoHist.setCodigo(900002L);
        cargoHist.setHorasOcupadas(40);
        cargoHist.setFechaCreacion(LocalDate.of(2021, 1, 1));
        cargoHist.setOrigen(origen);
        cargoHist.setCaracter(caracter);
        cargoHist.setCategoria(catAdjunto);
        cargoHist.setDedicacion(dedicacion);
        cargoHist.setDesignacion(desHist);
        cargoHist.setUnidad(u1);
        cargoHist.setEstado("Dado de baja");
        entityManager.persist(cargoHist);

        Designacion desU2 = new Designacion();
        desU2.setDesignacionNumeroResolucion("RES-RF38-3");
        desU2.setDesignacionFechaInicio(LocalDate.of(2024, 1, 1));
        desU2.setDesignacionFechaFin(null);
        desU2.setDesignacionEstadoActual("Activo");
        desU2.setUsuarioId(docU2.getId());
        entityManager.persist(desU2);

        Cargo cargoU2 = new Cargo();
        cargoU2.setCodigo(900003L);
        cargoU2.setHorasOcupadas(40);
        cargoU2.setFechaCreacion(LocalDate.of(2024, 1, 1));
        cargoU2.setOrigen(origen);
        cargoU2.setCaracter(caracter);
        cargoU2.setCategoria(catTitular);
        cargoU2.setDedicacion(dedicacion);
        cargoU2.setDesignacion(desU2);
        cargoU2.setUnidad(u2);
        cargoU2.setEstado("Asignado");
        entityManager.persist(cargoU2);

        entityManager.flush();
        entityManager.clear();

        // 1. ADMIN_GLOBAL sees all 6 RF38 users ordered by fechaCreacion DESC, id DESC
        Page<UsuarioHistorialDTO> globalPage = usuarioService.consultarHistorialUsuarios(
                "RF38", null, null, null, PageRequest.of(0, 20), "rf38_ag");
        assertEquals(6, globalPage.getTotalElements());
        List<Integer> orderedIds = globalPage.getContent().stream().map(dto -> dto.getId()).toList();
        assertEquals(List.of(
                docU2.getId(),
                docBajaU1.getId(),
                docLicU1.getId(),
                auditor.getId(),
                adminU1.getId(),
                adminGlobal.getId()), orderedIds);

        // Verify ultimoAcceso persisted and null handled
        UsuarioHistorialDTO agDto = globalPage.getContent().get(5);
        assertEquals(LocalDateTime.of(2026, 6, 1, 9, 0), agDto.getUltimoAcceso());
        assertEquals("Dirección de Personal", agDto.getCargo());
        assertNull(globalPage.getContent().get(0).getUltimoAcceso());

        // 2. ADMIN_UNIDAD (U1) ignores client unidadId=U2 and sees ONLY U1 users (docBajaU1, docLicU1, adminU1)
        Page<UsuarioHistorialDTO> unitPage = usuarioService.consultarHistorialUsuarios(
                "RF38", null, null, u2.getUnidadId(), PageRequest.of(0, 20), "rf38_au1");
        assertEquals(3, unitPage.getTotalElements());
        assertEquals(List.of(docBajaU1.getId(), docLicU1.getId(), adminU1.getId()),
                unitPage.getContent().stream().map(dto -> dto.getId()).toList());
        assertEquals("Dado de baja", unitPage.getContent().get(0).getEstado());
        assertEquals("Adjunto", unitPage.getContent().get(0).getCargo());
        assertEquals("De licencia", unitPage.getContent().get(1).getEstado());
        assertEquals("Titular", unitPage.getContent().get(1).getCargo());
        assertEquals("Activo", unitPage.getContent().get(2).getEstado());
        assertEquals("Director", unitPage.getContent().get(2).getCargo());

        // 3. Filter by estado = "De licencia" as AUDITOR
        Page<UsuarioHistorialDTO> licenciaPage = usuarioService.consultarHistorialUsuarios(
                "RF38", null, "De licencia", null, PageRequest.of(0, 20), "rf38_aud");
        assertEquals(1, licenciaPage.getTotalElements());
        assertEquals(docLicU1.getId(), licenciaPage.getContent().get(0).getId());

        // 4. Filter by estado = "Dado de baja" + rol = "DOCENTE"
        Page<UsuarioHistorialDTO> bajaDocPage = usuarioService.consultarHistorialUsuarios(
                "RF38", "DOCENTE", "Dado de baja", null, PageRequest.of(0, 20), "rf38_ag");
        assertEquals(1, bajaDocPage.getTotalElements());
        assertEquals(docBajaU1.getId(), bajaDocPage.getContent().get(0).getId());

        // 5. Filter by estado = "Activo" -> excludes docLicU1 and docBajaU1 (4 active remaining)
        Page<UsuarioHistorialDTO> activoPage = usuarioService.consultarHistorialUsuarios(
                "RF38", null, "Activo", null, PageRequest.of(0, 20), "rf38_ag");
        assertEquals(4, activoPage.getTotalElements());

        // 6. Dual-role user present in BOTH admin_de_unidad AND docentes (like mgomez in init-atlas-db.sql)
        // Must NOT throw WrongClassException in consultarHistorialUsuarios (size=1000 or auth as dual-role) nor in export
        entityManager.createNativeQuery("""
                INSERT INTO docentes (usuario_id, docente_legajo, docente_dni, docente_cuil,
                                      docente_email_institucional, docente_fecha_ingreso, docente_estado)
                VALUES (:uid, 998877, 33111222, 27331112223, 'rf38_au1_doc@test.com', DATE '2020-01-01', 'Activo')
                """)
                .setParameter("uid", adminU1.getId())
                .executeUpdate();
        entityManager.flush();
        entityManager.clear();

        // 6a. Query with ALL filters null and size=1000 as ADMIN_GLOBAL
        Page<UsuarioHistorialDTO> allNullPage = usuarioService.consultarHistorialUsuarios(
                null, null, null, null, PageRequest.of(0, 1000), "rf38_ag");
        assertTrue(allNullPage.getTotalElements() >= 6);
        UsuarioHistorialDTO dualUserDto = allNullPage.getContent().stream()
                .filter(dto -> adminU1.getId().equals(dto.getId()))
                .findFirst()
                .orElseThrow();
        assertEquals("Director, Docente", dualUserDto.getCargo());
        assertEquals("Unidad Uno Hist", dualUserDto.getUnidad());
        assertEquals("Activo", dualUserDto.getEstado());

        // 6a-bis. Filtering by rol=DOCENTE includes the dual-role AdminUnidad + Docente user
        Page<UsuarioHistorialDTO> docenteRolePage = usuarioService.consultarHistorialUsuarios(
                "RF38", "DOCENTE", null, null, PageRequest.of(0, 1000), "rf38_ag");
        assertTrue(docenteRolePage.getContent().stream().anyMatch(dto -> adminU1.getId().equals(dto.getId())));

        // 6b. Query logged in AS the dual-role ADMIN_UNIDAD user
        entityManager.clear();
        Page<UsuarioHistorialDTO> dualAuthPage = usuarioService.consultarHistorialUsuarios(
                null, null, null, null, PageRequest.of(0, 1000), "rf38_au1");
        assertEquals(3, dualAuthPage.getTotalElements());

        // 6c. Export (unpaged) with all filters null
        entityManager.clear();
        List<UsuarioHistorialDTO> exported = usuarioService.obtenerHistorialUsuariosParaExportar(
                null, null, null, null, "rf38_ag");
        assertTrue(exported.size() >= 6);
    }
}
