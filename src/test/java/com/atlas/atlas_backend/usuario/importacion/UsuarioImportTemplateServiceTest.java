package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.unidad.UnidadRepository;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioImportTemplateServiceTest {

    @Mock
    private UnidadRepository unidadRepository;

    @InjectMocks
    private UsuarioImportTemplateService templateService;

    @Test
    void generateTemplate_AdminGlobal_Xlsx_IncludesAllSheetsHeadersAndCatalogs() throws Exception {
        Unidad u1 = new Unidad();
        u1.setUnidadId(1);
        u1.setUnidadNombre("Departamento de Informática");
        Unidad u2 = new Unidad();
        u2.setUnidadId(2);
        u2.setUnidadNombre("Departamento de Física");
        when(unidadRepository.findAll()).thenReturn(List.of(u1, u2));

        byte[] bytes = templateService.generateTemplate(true, ImportTemplateFormat.XLSX);
        assertNotNull(bytes);
        assertTrue(bytes.length > 0);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertInstanceOf(XSSFWorkbook.class, wb);
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_INSTRUCCIONES));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_UNIDAD));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_GLOBAL));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_AUDITORES));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_CATALOGOS));

            int catalogIdx = wb.getSheetIndex(UsuarioImportSchema.SHEET_CATALOGOS);
            assertTrue(wb.isSheetHidden(catalogIdx));

            Sheet docentesSheet = wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES);
            Row headerRow = docentesSheet.getRow(0);
            assertEquals(UsuarioImportSchema.DOCENTE_HEADERS.size(), headerRow.getLastCellNum());
            assertEquals("Username *", headerRow.getCell(0).getStringCellValue());
            assertEquals("CUIL *", headerRow.getCell(6).getStringCellValue());
            assertFalse(docentesSheet.getDataValidations().isEmpty());

            Sheet adminUnidadSheet = wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_UNIDAD);
            assertFalse(adminUnidadSheet.getDataValidations().isEmpty());
        }
    }

    @Test
    void generateTemplate_AdminUnidad_Xlsx_IncludesOnlyInstruccionesAndDocentes() throws Exception {
        when(unidadRepository.findAll()).thenReturn(List.of());

        byte[] bytes = templateService.generateTemplate(false, ImportTemplateFormat.XLSX);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_INSTRUCCIONES));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES));
            assertNull(wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_UNIDAD));
            assertNull(wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_GLOBAL));
            assertNull(wb.getSheet(UsuarioImportSchema.SHEET_AUDITORES));
        }
    }

    @Test
    void generateTemplate_AdminGlobal_Xls_GeneratesValidHssfWorkbook() throws Exception {
        Unidad u1 = new Unidad();
        u1.setUnidadId(10);
        u1.setUnidadNombre("Escuela de Ingeniería");
        when(unidadRepository.findAll()).thenReturn(List.of(u1));

        byte[] bytes = templateService.generateTemplate(true, ImportTemplateFormat.XLS);
        assertNotNull(bytes);
        assertTrue(bytes.length > 0);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertInstanceOf(HSSFWorkbook.class, wb);
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_DOCENTES));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_UNIDAD));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_ADMIN_GLOBAL));
            assertNotNull(wb.getSheet(UsuarioImportSchema.SHEET_AUDITORES));
            assertNotNull(wb.getName("LIST_UNIDADES"));
        }
    }
}
