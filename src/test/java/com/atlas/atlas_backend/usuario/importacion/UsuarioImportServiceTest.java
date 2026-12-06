package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.notification.EmailService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.unidad.UnidadRepository;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.RolRepository;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.ImportPlan;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.PersistenceResult;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.RoleType;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.WelcomeEmailTask;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsuarioImportServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private DocenteRepository docenteRepository;

    @Mock
    private AdminUnidadRepository adminUnidadRepository;

    @Mock
    private RolRepository rolRepository;

    @Mock
    private UnidadRepository unidadRepository;

    @Mock
    private UsuarioImportPersistenceService persistenceService;

    @Mock
    private EmailService emailService;

    @InjectMocks
    private UsuarioImportService importService;

    private Unidad unidadInformatica;
    private Rol rolDocente;
    private Rol rolAdminUnidad;
    private Rol rolAdminGlobal;
    private Rol rolAuditor;

    @BeforeEach
    void setUp() {
        unidadInformatica = new Unidad();
        unidadInformatica.setUnidadId(5);
        unidadInformatica.setUnidadNombre("Departamento de Informática");

        rolDocente = new Rol();
        rolDocente.setId(1);
        rolDocente.setNombre("Docente");

        rolAdminUnidad = new Rol();
        rolAdminUnidad.setId(2);
        rolAdminUnidad.setNombre("Administrador de Unidad");

        rolAdminGlobal = new Rol();
        rolAdminGlobal.setId(3);
        rolAdminGlobal.setNombre("Administrador Global");

        rolAuditor = new Rol();
        rolAuditor.setId(4);
        rolAuditor.setNombre("Auditor");

        lenient().when(unidadRepository.findAll()).thenReturn(List.of(unidadInformatica));
        lenient().when(usuarioRepository.findExistingUsernamesLower(anyCollection())).thenReturn(Set.of());
        lenient().when(usuarioRepository.findExistingCorreosLower(anyCollection())).thenReturn(Set.of());
        lenient().when(docenteRepository.findExistingEmailsInstitucionalesLower(anyCollection())).thenReturn(Set.of());
        lenient().when(docenteRepository.findExistingDnis(anyCollection())).thenReturn(Set.of());
        lenient().when(docenteRepository.findExistingCuils(anyCollection())).thenReturn(Set.of());
        lenient().when(docenteRepository.findExistingLegajos(anyCollection())).thenReturn(Set.of());
        lenient().when(rolRepository.findByNombre("Docente")).thenReturn(Optional.of(rolDocente));
        lenient().when(rolRepository.findByNombre("Administrador de Unidad")).thenReturn(Optional.of(rolAdminUnidad));
        lenient().when(rolRepository.findByNombre("Administrador Global")).thenReturn(Optional.of(rolAdminGlobal));
        lenient().when(rolRepository.findByNombre("Auditor")).thenReturn(Optional.of(rolAuditor));
    }

    @Test
    void importarUsuarios_AllRolesValid_Xlsx_PersistsAtomicallyAndSendsWelcomeEmails() throws Exception {
        byte[] xlsxBytes = buildWorkbookBytes(false, wb -> {
            Sheet docentes = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_DOCENTES, UsuarioImportSchema.DOCENTE_HEADERS);
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("jperez");
            d1.createCell(1).setCellValue("Pérez");
            d1.createCell(2).setCellValue("Juan");
            d1.createCell(3).setCellValue("jperez@atlas.edu.ar");
            d1.createCell(4).setCellValue("DNI");
            d1.createCell(5).setCellValue("30.123.456");
            d1.createCell(6).setCellValue("20-30123456-7");
            d1.createCell(7).setCellValue(1001);
            d1.createCell(8).setCellValue("15/03/2023");
            d1.createCell(9).setCellValue("Av. Siempreviva 742");
            d1.createCell(10).setCellValue(4);
            d1.createCell(11).setCellValue("Activo");
            d1.createCell(12).setCellValue("261-1111111; 261-2222222");

            Sheet adminUnidad = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_ADMIN_UNIDAD, UsuarioImportSchema.ADMIN_UNIDAD_HEADERS);
            Row au1 = adminUnidad.createRow(1);
            au1.createCell(0).setCellValue("mgarcia");
            au1.createCell(1).setCellValue("García");
            au1.createCell(2).setCellValue("María");
            au1.createCell(3).setCellValue("mgarcia@atlas.edu.ar");
            au1.createCell(4).setCellValue("Director");
            au1.createCell(5).setCellValue("Departamento de Informática");

            Sheet adminGlobal = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_ADMIN_GLOBAL, UsuarioImportSchema.ADMIN_GLOBAL_HEADERS);
            Row ag1 = adminGlobal.createRow(1);
            ag1.createCell(0).setCellValue("rlopez");
            ag1.createCell(1).setCellValue("López");
            ag1.createCell(2).setCellValue("Roberto");
            ag1.createCell(3).setCellValue("rlopez@atlas.edu.ar");
            ag1.createCell(4).setCellValue("Despacho");

            Sheet auditores = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_AUDITORES, UsuarioImportSchema.AUDITOR_HEADERS);
            Row aud1 = auditores.createRow(1);
            aud1.createCell(0).setCellValue("cdiaz");
            aud1.createCell(1).setCellValue("Díaz");
            aud1.createCell(2).setCellValue("Clara");
            aud1.createCell(3).setCellValue("cdiaz@atlas.edu.ar");
            aud1.createCell(4).setCellValue("Decano");
        });

        Usuario caller = new Usuario();
        caller.setId(99);
        caller.setUsername("admin");
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(caller));

        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("Docente", 1);
        counts.put("Administrador de Unidad", 1);
        counts.put("Administrador Global", 1);
        counts.put("Auditor", 1);
        List<WelcomeEmailTask> emailTasks = List.of(
                new WelcomeEmailTask(RoleType.DOCENTE, "jperez@atlas.edu.ar", "pass1"),
                new WelcomeEmailTask(RoleType.ADMIN_UNIDAD, "mgarcia@atlas.edu.ar", "pass2"),
                new WelcomeEmailTask(RoleType.ADMIN_GLOBAL, "rlopez@atlas.edu.ar", "pass3"),
                new WelcomeEmailTask(RoleType.AUDITOR, "cdiaz@atlas.edu.ar", "pass4"));
        when(persistenceService.persistAll(any(ImportPlan.class), eq(caller), any()))
                .thenReturn(new PersistenceResult(counts, emailTasks));

        MockMultipartFile file = new MockMultipartFile("file", "usuarios.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), xlsxBytes);

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin", true, false);

        assertTrue(result.isExitoso());
        assertFalse(result.isSoloValidacion());
        assertEquals(4, result.getTotalProcesados());
        assertEquals(4, result.getTotalCreados());
        assertTrue(result.getErrores().isEmpty());
        assertTrue(result.getAdvertencias().isEmpty());

        ArgumentCaptor<ImportPlan> planCaptor = ArgumentCaptor.forClass(ImportPlan.class);
        verify(persistenceService).persistAll(planCaptor.capture(), eq(caller), isNull());
        ImportPlan capturedPlan = planCaptor.getValue();
        assertEquals(1, capturedPlan.docentes().size());
        assertEquals(30123456L, capturedPlan.docentes().get(0).dni());
        assertEquals(20301234567L, capturedPlan.docentes().get(0).cuil());
        assertEquals(LocalDate.of(2023, 3, 15), capturedPlan.docentes().get(0).fechaIngreso());
        assertEquals(List.of("261-1111111", "261-2222222"), capturedPlan.docentes().get(0).telefonos());
        assertEquals(1, capturedPlan.adminUnidades().size());
        assertEquals(5, capturedPlan.adminUnidades().get(0).unidad().getUnidadId());
        assertEquals(1, capturedPlan.adminGlobales().size());
        assertEquals(1, capturedPlan.auditores().size());

        verify(emailService).sendWelcomeDocente("jperez@atlas.edu.ar", "pass1");
        verify(emailService).sendWelcomeAdminUnidad("mgarcia@atlas.edu.ar", "pass2");
        verify(emailService).sendWelcomeAdminGlobal("rlopez@atlas.edu.ar", "pass3");
        verify(emailService).sendWelcomeAuditor("cdiaz@atlas.edu.ar", "pass4");
    }

    @Test
    void importarUsuarios_LegacyXlsFormat_ParsesNumericCuilAndUnitId() throws Exception {
        byte[] xlsBytes = buildWorkbookBytes(true, wb -> {
            Sheet docentes = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_DOCENTES, UsuarioImportSchema.DOCENTE_HEADERS);
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("docxls");
            d1.createCell(1).setCellValue("Suárez");
            d1.createCell(2).setCellValue("Ana");
            d1.createCell(3).setCellValue("asuarez@atlas.edu.ar");
            d1.createCell(5).setCellValue(28999111);
            d1.createCell(6).setCellValue(27289991114d);
            d1.createCell(8).setCellValue("2022-08-01");

            Sheet adminUnidad = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_ADMIN_UNIDAD, UsuarioImportSchema.ADMIN_UNIDAD_HEADERS);
            Row au1 = adminUnidad.createRow(1);
            au1.createCell(0).setCellValue("auxls");
            au1.createCell(1).setCellValue("Méndez");
            au1.createCell(2).setCellValue("Luis");
            au1.createCell(3).setCellValue("lmendez@atlas.edu.ar");
            au1.createCell(4).setCellValue("SECRETARIA_ADMINISTRATIVA");
            au1.createCell(5).setCellValue(5);
        });

        when(persistenceService.persistAll(any(), any(), any()))
                .thenReturn(new PersistenceResult(Map.of("Docente", 1, "Administrador de Unidad", 1), List.of()));

        MockMultipartFile file = new MockMultipartFile("file", "usuarios.xls",
                ImportTemplateFormat.XLS.getMediaType().toString(), xlsBytes);

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin", true, false);

        assertTrue(result.isExitoso());
        assertEquals(2, result.getTotalCreados());

        ArgumentCaptor<ImportPlan> captor = ArgumentCaptor.forClass(ImportPlan.class);
        verify(persistenceService).persistAll(captor.capture(), any(), any());
        assertEquals(27289991114L, captor.getValue().docentes().get(0).cuil());
        assertEquals("DNI", captor.getValue().docentes().get(0).tipoDni());
        assertEquals("Inactivo", captor.getValue().docentes().get(0).estado());
        assertEquals(0, captor.getValue().docentes().get(0).antigPrevia());
        assertEquals(5, captor.getValue().adminUnidades().get(0).unidad().getUnidadId());
    }

    @Test
    void importarUsuarios_ValidationErrors_AllOrNothing_PersistsNothing() throws Exception {
        byte[] xlsxBytes = buildWorkbookBytes(false, wb -> {
            Sheet docentes = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_DOCENTES, UsuarioImportSchema.DOCENTE_HEADERS);
            // Row 2: valid
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("valido1");
            d1.createCell(1).setCellValue("Gómez");
            d1.createCell(2).setCellValue("Pedro");
            d1.createCell(3).setCellValue("pgomez@atlas.edu.ar");
            d1.createCell(5).setCellValue("31111222");
            d1.createCell(6).setCellValue("20311112225");
            d1.createCell(8).setCellValue("01/02/2021");

            // Row 3: invalid email, invalid CUIL, invalid date
            Row d2 = docentes.createRow(2);
            d2.createCell(0).setCellValue("invalido2");
            d2.createCell(1).setCellValue("Ruiz");
            d2.createCell(2).setCellValue("Laura");
            d2.createCell(3).setCellValue("correo-invalido");
            d2.createCell(5).setCellValue("32222333");
            d2.createCell(6).setCellValue("12345");
            d2.createCell(8).setCellValue("no-es-fecha");
        });

        MockMultipartFile file = new MockMultipartFile("file", "errores.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), xlsxBytes);

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin", true, false);

        assertFalse(result.isExitoso());
        assertEquals(2, result.getTotalProcesados());
        assertEquals(0, result.getTotalCreados());
        assertEquals(3, result.getErrores().size());
        assertTrue(result.getErrores().stream().allMatch(e -> e.getFila() == 3));
        verify(persistenceService, never()).persistAll(any(), any(), any());
        verifyNoInteractions(emailService);
    }

    @Test
    void importarUsuarios_IntraFileAndDatabaseDuplicates_ReportsAllConflictsAndPersistsNothing() throws Exception {
        byte[] xlsxBytes = buildWorkbookBytes(false, wb -> {
            Sheet docentes = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_DOCENTES, UsuarioImportSchema.DOCENTE_HEADERS);
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("existente");
            d1.createCell(1).setCellValue("Uno");
            d1.createCell(2).setCellValue("User");
            d1.createCell(3).setCellValue("dup@atlas.edu.ar");
            d1.createCell(5).setCellValue("33333333");
            d1.createCell(6).setCellValue("20333333339");
            d1.createCell(8).setCellValue("10/01/2020");

            Row d2 = docentes.createRow(2);
            d2.createCell(0).setCellValue("EXISTENTE");
            d2.createCell(1).setCellValue("Dos");
            d2.createCell(2).setCellValue("User");
            d2.createCell(3).setCellValue("dup@atlas.edu.ar");
            d2.createCell(5).setCellValue("33333333");
            d2.createCell(6).setCellValue("20333333339");
            d2.createCell(8).setCellValue("10/01/2020");
        });

        when(usuarioRepository.findExistingUsernamesLower(anyCollection())).thenReturn(Set.of("existente"));
        when(docenteRepository.findExistingDnis(anyCollection())).thenReturn(Set.of(33333333L));

        MockMultipartFile file = new MockMultipartFile("file", "duplicados.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), xlsxBytes);

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin", true, false);

        assertFalse(result.isExitoso());
        assertEquals(0, result.getTotalCreados());
        assertTrue(result.getErrores().stream().anyMatch(e -> e.getFila() == 3 && e.getMensaje().contains("duplicado dentro del archivo")));
        assertTrue(result.getErrores().stream().anyMatch(e -> e.getFila() == 2 && e.getMensaje().contains("ya existe en el sistema")));
        assertTrue(result.getErrores().stream().anyMatch(e -> e.getCampo().equals("DNI") && e.getMensaje().contains("ya se encuentra registrado")));
        verify(persistenceService, never()).persistAll(any(), any(), any());
    }

    @Test
    void importarUsuarios_AdminUnidadWithNonDocenteRows_ThrowsForbidden() throws Exception {
        byte[] xlsxBytes = buildWorkbookBytes(false, wb -> {
            Sheet adminGlobal = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_ADMIN_GLOBAL, UsuarioImportSchema.ADMIN_GLOBAL_HEADERS);
            Row ag1 = adminGlobal.createRow(1);
            ag1.createCell(0).setCellValue("otroadmin");
            ag1.createCell(1).setCellValue("Sosa");
            ag1.createCell(2).setCellValue("Carlos");
            ag1.createCell(3).setCellValue("csosa@atlas.edu.ar");
            ag1.createCell(4).setCellValue("Despacho");
        });

        MockMultipartFile file = new MockMultipartFile("file", "prohibido.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), xlsxBytes);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> importService.importarUsuarios(file, "admin_unidad", false, false));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(persistenceService, never()).persistAll(any(), any(), any());
    }

    @Test
    void importarUsuarios_SoloValidarTrue_ReturnsPreviewWithoutPersistingOrEmailing() throws Exception {
        byte[] xlsxBytes = buildWorkbookBytes(false, wb -> {
            Sheet docentes = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_DOCENTES, UsuarioImportSchema.DOCENTE_HEADERS);
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("preview1");
            d1.createCell(1).setCellValue("Torres");
            d1.createCell(2).setCellValue("Sofía");
            d1.createCell(3).setCellValue("storres@atlas.edu.ar");
            d1.createCell(5).setCellValue("34555666");
            d1.createCell(6).setCellValue("27345556661");
            d1.createCell(8).setCellValue("05/05/2024");
        });

        MockMultipartFile file = new MockMultipartFile("file", "preview.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), xlsxBytes);

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin", true, true);

        assertTrue(result.isExitoso());
        assertTrue(result.isSoloValidacion());
        assertEquals(1, result.getTotalProcesados());
        assertEquals(0, result.getTotalCreados());
        assertEquals(1, result.getCreadosPorRol().get("Docente"));
        verify(persistenceService, never()).persistAll(any(), any(), any());
        verifyNoInteractions(emailService);
    }

    @Test
    void importarUsuarios_EmailFailure_ReturnsSuccessWithWarning() throws Exception {
        byte[] xlsxBytes = buildWorkbookBytes(false, wb -> {
            Sheet docentes = createSheetWithHeaders(wb, UsuarioImportSchema.SHEET_DOCENTES, UsuarioImportSchema.DOCENTE_HEADERS);
            Row d1 = docentes.createRow(1);
            d1.createCell(0).setCellValue("docmail");
            d1.createCell(1).setCellValue("Vega");
            d1.createCell(2).setCellValue("Diego");
            d1.createCell(3).setCellValue("dvega@atlas.edu.ar");
            d1.createCell(5).setCellValue("35666777");
            d1.createCell(6).setCellValue("20356667772");
            d1.createCell(8).setCellValue("01/04/2024");
        });

        when(persistenceService.persistAll(any(), any(), any()))
                .thenReturn(new PersistenceResult(
                        Map.of("Docente", 1),
                        List.of(new WelcomeEmailTask(RoleType.DOCENTE, "dvega@atlas.edu.ar", "pass123"))));
        doThrow(new RuntimeException("SMTP down")).when(emailService).sendWelcomeDocente(anyString(), anyString());

        MockMultipartFile file = new MockMultipartFile("file", "mailwarn.xlsx",
                ImportTemplateFormat.XLSX.getMediaType().toString(), xlsxBytes);

        UsuarioImportResultDTO result = importService.importarUsuarios(file, "admin", true, false);

        assertTrue(result.isExitoso());
        assertEquals(1, result.getTotalCreados());
        assertEquals(1, result.getAdvertencias().size());
        assertTrue(result.getAdvertencias().get(0).contains("dvega@atlas.edu.ar"));
    }

    @Test
    void importarUsuarios_InvalidExtension_ThrowsBadRequest() {
        MockMultipartFile csvFile = new MockMultipartFile("file", "usuarios.csv", "text/csv", "a,b,c".getBytes());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> importService.importarUsuarios(csvFile, "admin", true, false));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    private Sheet createSheetWithHeaders(Workbook wb, String name, List<String> headers) {
        Sheet sheet = wb.createSheet(name);
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < headers.size(); i++) {
            headerRow.createCell(i).setCellValue(headers.get(i));
        }
        return sheet;
    }

    private byte[] buildWorkbookBytes(boolean legacyXls, java.util.function.Consumer<Workbook> populator) throws Exception {
        try (Workbook wb = legacyXls ? new HSSFWorkbook() : new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            populator.accept(wb);
            wb.write(out);
            return out.toByteArray();
        }
    }
}
