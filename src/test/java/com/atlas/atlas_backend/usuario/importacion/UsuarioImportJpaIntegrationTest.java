package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.cambio.CambioRepository;
import com.atlas.atlas_backend.tramite.TramiteRepository;
import com.atlas.atlas_backend.unidad.TipoUnidad;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminGlobal;
import com.atlas.atlas_backend.usuario.AdminGlobalRepository;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.Auditor;
import com.atlas.atlas_backend.usuario.AuditorRepository;
import com.atlas.atlas_backend.usuario.CargoAdminGlobal;
import com.atlas.atlas_backend.usuario.CargoAdminUnidad;
import com.atlas.atlas_backend.usuario.CargoAuditor;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import com.atlas.atlas_backend.usuario.Permiso;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@Transactional
class UsuarioImportJpaIntegrationTest {

    @Autowired
    private UsuarioImportTemplateService templateService;

    @Autowired
    private UsuarioImportService importService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    private AdminGlobalRepository adminGlobalRepository;

    @Autowired
    private AuditorRepository auditorRepository;

    @Autowired
    private CambioRepository cambioRepository;

    @Autowired
    private TramiteRepository tramiteRepository;

    @Autowired
    private EntityManager entityManager;

    @MockBean
    private JavaMailSender mailSender;

    private Unidad seedBaseCatalogsAndAdmin(String suffix) {
        Permiso permiso = new Permiso();
        permiso.setNombre("IMP_PERM_" + suffix);
        entityManager.persist(permiso);

        Rol rolDocente = new Rol();
        rolDocente.setNombre("Docente");
        rolDocente.setPermisos(Set.of(permiso));
        entityManager.persist(rolDocente);

        Rol rolAdminUnidad = new Rol();
        rolAdminUnidad.setNombre("Administrador de Unidad");
        rolAdminUnidad.setPermisos(Set.of(permiso));
        entityManager.persist(rolAdminUnidad);

        Rol rolAdminGlobal = new Rol();
        rolAdminGlobal.setNombre("Administrador Global");
        rolAdminGlobal.setPermisos(Set.of(permiso));
        entityManager.persist(rolAdminGlobal);

        Rol rolAuditor = new Rol();
        rolAuditor.setNombre("Auditor");
        rolAuditor.setPermisos(Set.of(permiso));
        entityManager.persist(rolAuditor);

        TipoUnidad tipoUnidad = new TipoUnidad();
        tipoUnidad.setNombre("Dept_" + suffix);
        entityManager.persist(tipoUnidad);

        Unidad unidad = new Unidad();
        unidad.setUnidadNombre("Unidad Import " + suffix);
        unidad.setTipoUnidad(tipoUnidad);
        entityManager.persist(unidad);

        AdminGlobal responsable = new AdminGlobal();
        responsable.setUsername("admin_seed_" + suffix);
        responsable.setContrasenia("$2a$10$hashhashhashhashhashhashhashhashhashhashhashhashhash");
        responsable.setCorreo("admin_seed_" + suffix + "@atlas.edu.ar");
        responsable.setApellido("Admin");
        responsable.setNombre("Seed");
        responsable.setActivo(true);
        responsable.setRol(rolAdminGlobal);
        responsable.setCargoNombre(CargoAdminGlobal.DESPACHO);
        entityManager.persist(responsable);

        entityManager.flush();
        return unidad;
    }

    @Test
    void generateTemplateFillAndImport_AllRoles_Xlsx_EndToEnd() throws Exception {
        Unidad unidad = seedBaseCatalogsAndAdmin("e2e1");

        byte[] templateBytes = templateService.generateTemplate(true, ImportTemplateFormat.XLSX);
        byte[] filledBytes;
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(templateBytes));
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet docentes = wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES);
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("doc_e2e_1");
            d1.createCell(1).setCellValue("Fernández");
            d1.createCell(2).setCellValue("Lucía");
            d1.createCell(3).setCellValue("lfernandez@atlas.edu.ar");
            d1.createCell(4).setCellValue("DNI");
            d1.createCell(5).setCellValue("38111222");
            d1.createCell(6).setCellValue("27-38111222-4");
            d1.createCell(7).setCellValue("9001");
            d1.createCell(8).setCellValue("10/03/2025");
            d1.createCell(9).setCellValue("Calle Falsa 123");
            d1.createCell(10).setCellValue("3");
            d1.createCell(11).setCellValue("Activo");
            d1.createCell(12).setCellValue("261-5551234, 261-5559876");

            Sheet adminUnidad = wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_UNIDAD);
            Row au1 = adminUnidad.createRow(1);
            au1.createCell(0).setCellValue("au_e2e_1");
            au1.createCell(1).setCellValue("Morales");
            au1.createCell(2).setCellValue("Andrés");
            au1.createCell(3).setCellValue("amorales@atlas.edu.ar");
            au1.createCell(4).setCellValue("Vice Director");
            au1.createCell(5).setCellValue(unidad.getUnidadNombre());
            au1.createCell(6).setCellValue("261-4440000");

            Sheet adminGlobal = wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_GLOBAL);
            Row ag1 = adminGlobal.createRow(1);
            ag1.createCell(0).setCellValue("ag_e2e_1");
            ag1.createCell(1).setCellValue("Castro");
            ag1.createCell(2).setCellValue("Valeria");
            ag1.createCell(3).setCellValue("vcastro@atlas.edu.ar");
            ag1.createCell(4).setCellValue("Dirección de Personal");

            Sheet auditores = wb.getSheet(UsuarioImportSchema.SHEET_AUDITORES);
            Row aud1 = auditores.createRow(1);
            aud1.createCell(0).setCellValue("aud_e2e_1");
            aud1.createCell(1).setCellValue("Ríos");
            aud1.createCell(2).setCellValue("Martín");
            aud1.createCell(3).setCellValue("mrios@atlas.edu.ar");
            aud1.createCell(4).setCellValue("Secretaría Académica");

            wb.write(out);
            filledBytes = out.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile("file", "plantilla_completa.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), filledBytes);

        long cambiosBefore = cambioRepository.count();
        long tramitesBefore = tramiteRepository.count();

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin_seed_e2e1", true, false);
        entityManager.flush();
        entityManager.clear();

        assertTrue(result.isExitoso());
        assertEquals(4, result.getTotalProcesados());
        assertEquals(4, result.getTotalCreados());
        assertTrue(result.getErrores().isEmpty());

        Docente savedDoc = docenteRepository.findById(
                Objects.requireNonNull(usuarioRepository.findByUsername("doc_e2e_1").orElseThrow().getId())).orElseThrow();
        assertEquals(38111222L, savedDoc.getDni());
        assertEquals(27381112224L, savedDoc.getCuil());
        assertEquals(9001, savedDoc.getLegajo());
        assertEquals(LocalDate.of(2025, 3, 10), savedDoc.getFechaIngreso());
        assertEquals("Activo", savedDoc.getEstado());
        assertTrue(Boolean.TRUE.equals(savedDoc.getDebeCambiarContrasenia()));
        assertEquals(2, savedDoc.getTelefonos().size());

        AdminUnidad savedAu = adminUnidadRepository.findById(
                Objects.requireNonNull(usuarioRepository.findByUsername("au_e2e_1").orElseThrow().getId())).orElseThrow();
        assertEquals(CargoAdminUnidad.VICEDIRECTOR, savedAu.getCargoNombre());
        assertEquals(unidad.getUnidadId(), savedAu.getUnidad().getUnidadId());
        assertEquals(1, savedAu.getTelefonosUsuario().size());

        AdminGlobal savedAg = adminGlobalRepository.findById(
                Objects.requireNonNull(usuarioRepository.findByUsername("ag_e2e_1").orElseThrow().getId())).orElseThrow();
        assertEquals(CargoAdminGlobal.DIRECCION_DE_PERSONAL, savedAg.getCargoNombre());

        Auditor savedAud = auditorRepository.findById(
                Objects.requireNonNull(usuarioRepository.findByUsername("aud_e2e_1").orElseThrow().getId())).orElseThrow();
        assertEquals(CargoAuditor.SECRETARIA_ACADEMICA, savedAud.getCargoNombre());

        assertEquals(cambiosBefore + 4, cambioRepository.count());
        assertEquals(tramitesBefore + 1, tramiteRepository.count());
    }

    @Test
    void generateTemplateFillAndImport_XlsFormat_AndAtomicFailure_EndToEnd() throws Exception {
        seedBaseCatalogsAndAdmin("e2e2");

        // 1. Atomic failure when one row has an error -> 0 users persisted
        byte[] templateXls = templateService.generateTemplate(false, ImportTemplateFormat.XLS);
        byte[] badXls;
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(templateXls));
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet docentes = wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES);
            Row r1 = docentes.createRow(1);
            r1.createCell(0).setCellValue("should_not_save");
            r1.createCell(1).setCellValue("Bueno");
            r1.createCell(2).setCellValue("Uno");
            r1.createCell(3).setCellValue("bueno1@atlas.edu.ar");
            r1.createCell(5).setCellValue("39111222");
            r1.createCell(6).setCellValue("20391112228");
            r1.createCell(8).setCellValue("12/06/2024");

            Row r2 = docentes.createRow(2);
            r2.createCell(0).setCellValue("malo_row");
            r2.createCell(1).setCellValue("Malo");
            r2.createCell(2).setCellValue("Dos");
            r2.createCell(3).setCellValue("bad-email");
            r2.createCell(5).setCellValue("39222333");
            r2.createCell(6).setCellValue("20392223339");
            r2.createCell(8).setCellValue("12/06/2024");

            wb.write(out);
            badXls = out.toByteArray();
        }

        MockMultipartFile badFile = new MockMultipartFile("file", "fallo.xls",
                ImportTemplateFormat.XLS.getMediaType().toString(), badXls);
        UsuarioImportResultDTO failedResult = importService.importarUsuarios(badFile, "admin_seed_e2e2", false, false);

        assertFalse(failedResult.isExitoso());
        assertEquals(0, failedResult.getTotalCreados());
        assertFalse(failedResult.getErrores().isEmpty());
        assertTrue(usuarioRepository.findByUsername("should_not_save").isEmpty());

        // 2. Valid .xls file succeeds
        byte[] goodXls;
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(templateXls));
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet docentes = wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES);
            Row r1 = docentes.createRow(1);
            r1.createCell(0).setCellValue("doc_xls_ok");
            r1.createCell(1).setCellValue("Silva");
            r1.createCell(2).setCellValue("Jorge");
            r1.createCell(3).setCellValue("jsilva@atlas.edu.ar");
            r1.createCell(5).setCellValue("39111222");
            r1.createCell(6).setCellValue("20391112228");
            r1.createCell(8).setCellValue("12/06/2024");

            wb.write(out);
            goodXls = out.toByteArray();
        }

        MockMultipartFile goodFile = new MockMultipartFile("file", "ok.xls",
                ImportTemplateFormat.XLS.getMediaType().toString(), goodXls);
        UsuarioImportResultDTO okResult = importService.importarUsuarios(goodFile, "admin_seed_e2e2", false, false);

        assertTrue(okResult.isExitoso());
        assertEquals(1, okResult.getTotalCreados());
        assertTrue(usuarioRepository.findByUsername("doc_xls_ok").isPresent());
    }
}
