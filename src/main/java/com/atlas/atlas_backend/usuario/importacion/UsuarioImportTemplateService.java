package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.unidad.UnidadRepository;
import com.atlas.atlas_backend.usuario.CargoAdminGlobal;
import com.atlas.atlas_backend.usuario.CargoAdminUnidad;
import com.atlas.atlas_backend.usuario.CargoAuditor;
import com.atlas.atlas_backend.usuario.TipoDni;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Name;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class UsuarioImportTemplateService {

    private static final int VALIDATION_LAST_ROW = 1000;

    // Atlas admin green palette matching ExportService
    private static final Color ADMIN_TITLE_COLOR = new Color(26, 46, 28);
    private static final Color ADMIN_HEADER_BG = new Color(42, 75, 47);
    private static final Color ADMIN_SUBHEADER_BG = new Color(239, 246, 240);

    private final UnidadRepository unidadRepository;

    @Autowired
    public UsuarioImportTemplateService(UnidadRepository unidadRepository) {
        this.unidadRepository = unidadRepository;
    }

    public byte[] generateTemplate(boolean includeAllRoles, ImportTemplateFormat format) {
        ImportTemplateFormat effectiveFormat = format != null ? format : ImportTemplateFormat.XLSX;
        List<Unidad> unidades = unidadRepository.findAll().stream()
                .sorted(Comparator.comparing(
                        u -> u.getUnidadNombre() != null ? u.getUnidadNombre().toLowerCase() : ""))
                .toList();

        try (Workbook workbook = createWorkbook(effectiveFormat);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            TemplateStyles styles = new TemplateStyles(workbook);

            Sheet instruccionesSheet = workbook.createSheet(UsuarioImportSchema.SHEET_INSTRUCCIONES);
            Sheet docentesSheet = workbook.createSheet(UsuarioImportSchema.SHEET_DOCENTES);
            Sheet adminUnidadSheet = includeAllRoles
                    ? workbook.createSheet(UsuarioImportSchema.SHEET_ADMIN_UNIDAD)
                    : null;
            Sheet adminGlobalSheet = includeAllRoles
                    ? workbook.createSheet(UsuarioImportSchema.SHEET_ADMIN_GLOBAL)
                    : null;
            Sheet auditoresSheet = includeAllRoles
                    ? workbook.createSheet(UsuarioImportSchema.SHEET_AUDITORES)
                    : null;
            Sheet catalogosSheet = workbook.createSheet(UsuarioImportSchema.SHEET_CATALOGOS);

            populateCatalogosSheet(catalogosSheet, unidades, includeAllRoles);
            int catalogosIdx = workbook.getSheetIndex(catalogosSheet);
            workbook.setSheetHidden(catalogosIdx, true);

            populateInstruccionesSheet(instruccionesSheet, styles, includeAllRoles, unidades);
            populateDocentesSheet(docentesSheet, styles);

            if (includeAllRoles) {
                populateAdminUnidadSheet(adminUnidadSheet, styles, unidades.size());
                populateAdminGlobalSheet(adminGlobalSheet, styles);
                populateAuditoresSheet(auditoresSheet, styles);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Error al generar la plantilla Excel de importación de usuarios", e);
        }
    }

    private Workbook createWorkbook(ImportTemplateFormat format) {
        return switch (format) {
            case XLSX -> new XSSFWorkbook();
            case XLS -> new HSSFWorkbook();
        };
    }

    private void populateCatalogosSheet(Sheet sheet, List<Unidad> unidades, boolean includeAllRoles) {
        List<String> tiposDni = Arrays.stream(TipoDni.values())
                .map(t -> t != null ? t.name() : null)
                .filter(Objects::nonNull)
                .toList();
        List<String> estados = UsuarioImportSchema.ESTADOS_DOCENTE;
        List<String> cargosAdminUnidad = Arrays.stream(CargoAdminUnidad.values())
                .map(c -> c != null ? c.getLabel() : null)
                .filter(Objects::nonNull)
                .toList();
        List<String> cargosAdminGlobal = Arrays.stream(CargoAdminGlobal.values())
                .map(c -> c != null ? c.getLabel() : null)
                .filter(Objects::nonNull)
                .toList();
        List<String> cargosAuditor = Arrays.stream(CargoAuditor.values())
                .map(c -> c != null ? c.getLabel() : null)
                .filter(Objects::nonNull)
                .toList();
        List<String> nombresUnidades = unidades.stream()
                .map(u -> u != null ? u.getUnidadNombre() : null)
                .filter(n -> n != null && !n.isBlank())
                .toList();

        writeCatalogColumn(sheet, 0, "TIPO_DNI", tiposDni);
        writeCatalogColumn(sheet, 1, "ESTADO_DOCENTE", estados);
        if (includeAllRoles) {
            writeCatalogColumn(sheet, 2, "CARGO_ADMIN_UNIDAD", cargosAdminUnidad);
            writeCatalogColumn(sheet, 3, "CARGO_ADMIN_GLOBAL", cargosAdminGlobal);
            writeCatalogColumn(sheet, 4, "CARGO_AUDITOR", cargosAuditor);
            writeCatalogColumn(sheet, 5, "UNIDADES", nombresUnidades);
        }
    }

    private void writeCatalogColumn(Sheet sheet, int colIndex, String title, List<String> values) {
        Row headerRow = sheet.getRow(0);
        if (headerRow == null) {
            headerRow = sheet.createRow(0);
        }
        headerRow.createCell(colIndex).setCellValue(title);

        for (int i = 0; i < values.size(); i++) {
            Row row = sheet.getRow(i + 1);
            if (row == null) {
                row = sheet.createRow(i + 1);
            }
            row.createCell(colIndex).setCellValue(values.get(i));
        }
    }

    private void populateInstruccionesSheet(Sheet sheet, TemplateStyles styles, boolean includeAllRoles,
            List<Unidad> unidades) {
        int rowIdx = 0;

        Row titleRow = sheet.createRow(rowIdx++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("Plantilla de Importación Masiva de Usuarios - ATLAS");
        titleCell.setCellStyle(styles.titleStyle);

        rowIdx++; // blank row

        rowIdx = writeSectionHeader(sheet, rowIdx, "Reglas Generales", styles);
        String[] rules = {
                "1. Complete una fila por cada usuario a importar en la hoja correspondiente a su rol.",
                "2. Las columnas marcadas con asterisco (*) son obligatorias.",
                "3. No modifique los nombres de las hojas ni elimine la fila de encabezados (Fila 1).",
                "4. La importación es atómica (todo o nada): si existe algún error en cualquier fila, no se creará ningún usuario y el sistema informará el detalle exacto para corregir y volver a subir.",
                "5. Para cada usuario creado se generará automáticamente una contraseña provisoria (con cambio obligatorio al ingresar) y se enviará un correo electrónico de bienvenida.",
                "6. Fechas: ingrese con formato DD/MM/AAAA (ej. 15/03/2024) o AAAA-MM-DD (ej. 2024-03-15).",
                "7. Teléfonos: opcional. Si desea cargar más de uno, sepárelos por coma (,) o punto y coma (;). Máximo 20 caracteres por teléfono.",
                "8. DNI y CUIL: ingrese solo números (en CUIL también se aceptan guiones, ej. 20-12345678-9). Debe tener exactamente 11 dígitos.",
                "9. Formatos aceptados al subir el archivo: .xlsx y .xls."
        };
        for (String rule : rules) {
            Row r = sheet.createRow(rowIdx++);
            Cell c = r.createCell(0);
            c.setCellValue(rule);
            c.setCellStyle(styles.textStyle);
        }

        rowIdx++;
        rowIdx = writeSectionHeader(sheet, rowIdx, "Hojas Disponibles en esta Plantilla", styles);
        rowIdx = writeKeyValueRow(sheet, rowIdx, UsuarioImportSchema.SHEET_DOCENTES,
                "Alta masiva de Docentes (obligatorios: Username, Apellido, Nombre, Email Institucional, DNI, CUIL, Fecha Ingreso).",
                styles);
        if (includeAllRoles) {
            rowIdx = writeKeyValueRow(sheet, rowIdx, UsuarioImportSchema.SHEET_ADMIN_UNIDAD,
                    "Alta masiva de Administradores de Unidad (requiere Cargo y Unidad académica existente).", styles);
            rowIdx = writeKeyValueRow(sheet, rowIdx, UsuarioImportSchema.SHEET_ADMIN_GLOBAL,
                    "Alta masiva de Administradores Globales (requiere Cargo).", styles);
            rowIdx = writeKeyValueRow(sheet, rowIdx, UsuarioImportSchema.SHEET_AUDITORES,
                    "Alta masiva de Auditores (requiere Cargo).", styles);
        } else {
            rowIdx = writeKeyValueRow(sheet, rowIdx, "Permisos",
                    "Como Administrador de Unidad, solo está habilitada la importación de usuarios con rol Docente.",
                    styles);
        }

        rowIdx++;
        rowIdx = writeSectionHeader(sheet, rowIdx, "Valores Válidos de Referencia", styles);
        rowIdx = writeKeyValueRow(sheet, rowIdx, "Tipo DNI (Docentes)",
                String.join(", ",
                        Arrays.stream(TipoDni.values()).map(t -> t.name() + " (" + t.getLabel() + ")").toList()),
                styles);
        rowIdx = writeKeyValueRow(sheet, rowIdx, "Estado (Docentes)",
                String.join(", ", UsuarioImportSchema.ESTADOS_DOCENTE) + " (si se omite, se asigna Inactivo)", styles);

        if (includeAllRoles) {
            rowIdx = writeKeyValueRow(sheet, rowIdx, "Cargos Admin de Unidad",
                    String.join(", ", Arrays.stream(CargoAdminUnidad.values())
                            .map(c -> c != null ? c.getLabel() : null)
                            .filter(Objects::nonNull)
                            .toList()),
                    styles);
            rowIdx = writeKeyValueRow(sheet, rowIdx, "Cargos Admin Global",
                    String.join(", ", Arrays.stream(CargoAdminGlobal.values())
                            .map(c -> c != null ? c.getLabel() : null)
                            .filter(Objects::nonNull)
                            .toList()),
                    styles);
            rowIdx = writeKeyValueRow(sheet, rowIdx, "Cargos Auditor",
                    String.join(", ", Arrays.stream(CargoAuditor.values())
                            .map(c -> c != null ? c.getLabel() : null)
                            .filter(Objects::nonNull)
                            .toList()),
                    styles);

            rowIdx++;
            rowIdx = writeSectionHeader(sheet, rowIdx, "Unidades Académicas Disponibles (puede usar el Nombre o el ID)",
                    styles);
            Row unitHeader = sheet.createRow(rowIdx++);
            Cell idH = unitHeader.createCell(0);
            idH.setCellValue("ID Unidad");
            idH.setCellStyle(styles.headerStyle);
            Cell nameH = unitHeader.createCell(1);
            nameH.setCellValue("Nombre de Unidad");
            nameH.setCellStyle(styles.headerStyle);

            for (Unidad u : unidades) {
                Row ur = sheet.createRow(rowIdx++);
                Cell idCell = ur.createCell(0);
                idCell.setCellValue(u.getUnidadId() != null ? String.valueOf(u.getUnidadId()) : "");
                idCell.setCellStyle(styles.borderedStyle);
                Cell nameCell = ur.createCell(1);
                nameCell.setCellValue(u.getUnidadNombre() != null ? u.getUnidadNombre() : "");
                nameCell.setCellStyle(styles.borderedStyle);
            }
        }

        sheet.setColumnWidth(0, 7500);
        sheet.setColumnWidth(1, 24000);
    }

    private int writeSectionHeader(Sheet sheet, int rowIdx, String text, TemplateStyles styles) {
        Row r = sheet.createRow(rowIdx++);
        r.setHeightInPoints(20);
        Cell c0 = r.createCell(0);
        c0.setCellValue(text);
        c0.setCellStyle(styles.sectionStyle);
        Cell c1 = r.createCell(1);
        c1.setCellStyle(styles.sectionStyle);
        return rowIdx;
    }

    private int writeKeyValueRow(Sheet sheet, int rowIdx, String key, String value, TemplateStyles styles) {
        Row r = sheet.createRow(rowIdx++);
        Cell c0 = r.createCell(0);
        c0.setCellValue(key);
        c0.setCellStyle(styles.boldBorderedStyle);
        Cell c1 = r.createCell(1);
        c1.setCellValue(value);
        c1.setCellStyle(styles.borderedStyle);
        return rowIdx;
    }

    private void populateDocentesSheet(Sheet sheet, TemplateStyles styles) {
        configureDataSheetHeaders(sheet, UsuarioImportSchema.DOCENTE_HEADERS, styles);

        // Apply text formatting to identifier/text columns and date formatting to Fecha Ingreso (col 8)
        int[] textCols = { 0, 1, 2, 3, 4, 5, 6, 7, 9, 11, 12 };
        for (int col : textCols) {
            sheet.setDefaultColumnStyle(col, styles.plainTextColumnStyle);
        }
        sheet.setDefaultColumnStyle(8, styles.dateColumnStyle);
        // Dropdown for Tipo DNI (col 4)
        int tipoDniEnd = TipoDni.values().length + 1;
        addCatalogDropdownValidation(sheet, 4, "LIST_TIPO_DNI", "$A$2:$A$" + tipoDniEnd,
                "Tipo DNI", "Seleccione un tipo de documento válido.");

        // Dropdown for Estado (col 11)
        int estadoEnd = UsuarioImportSchema.ESTADOS_DOCENTE.size() + 1;
        addCatalogDropdownValidation(sheet, 11, "LIST_ESTADO_DOCENTE", "$B$2:$B$" + estadoEnd,
                "Estado", "Opcional. Valores válidos: Inactivo, Activo, Licencia.");

        setColumnWidths(sheet, new int[] {
                5500, 5500, 5500, 8000, 3800, 4800, 5200, 3800, 5200, 7500, 5200, 4200, 6500
        });
    }

    private void populateAdminUnidadSheet(Sheet sheet, TemplateStyles styles, int unidadesCount) {
        configureDataSheetHeaders(sheet, UsuarioImportSchema.ADMIN_UNIDAD_HEADERS, styles);
        for (int col = 0; col < UsuarioImportSchema.ADMIN_UNIDAD_HEADERS.size(); col++) {
            sheet.setDefaultColumnStyle(col, styles.plainTextColumnStyle);
        }

        // Dropdown for Cargo * (col 4)
        int cargoEnd = CargoAdminUnidad.values().length + 1;
        addCatalogDropdownValidation(sheet, 4, "LIST_CARGO_ADMIN_UNIDAD", "$C$2:$C$" + cargoEnd,
                "Cargo", "Seleccione un cargo de Administrador de Unidad.");

        // Dropdown for Unidad * (col 5)
        if (unidadesCount > 0) {
            int unidadEnd = unidadesCount + 1;
            addCatalogDropdownValidation(sheet, 5, "LIST_UNIDADES", "$F$2:$F$" + unidadEnd,
                    "Unidad", "Seleccione una unidad académica o ingrese su ID numérico.");
        }

        setColumnWidths(sheet, new int[] { 5500, 5500, 5500, 8000, 7000, 8500, 6500 });
    }

    private void populateAdminGlobalSheet(Sheet sheet, TemplateStyles styles) {
        configureDataSheetHeaders(sheet, UsuarioImportSchema.ADMIN_GLOBAL_HEADERS, styles);
        for (int col = 0; col < UsuarioImportSchema.ADMIN_GLOBAL_HEADERS.size(); col++) {
            sheet.setDefaultColumnStyle(col, styles.plainTextColumnStyle);
        }

        // Dropdown for Cargo * (col 4)
        int cargoEnd = CargoAdminGlobal.values().length + 1;
        addCatalogDropdownValidation(sheet, 4, "LIST_CARGO_ADMIN_GLOBAL", "$D$2:$D$" + cargoEnd,
                "Cargo", "Seleccione un cargo de Administrador Global.");

        setColumnWidths(sheet, new int[] { 5500, 5500, 5500, 8000, 7000, 6500 });
    }

    private void populateAuditoresSheet(Sheet sheet, TemplateStyles styles) {
        configureDataSheetHeaders(sheet, UsuarioImportSchema.AUDITOR_HEADERS, styles);
        for (int col = 0; col < UsuarioImportSchema.AUDITOR_HEADERS.size(); col++) {
            sheet.setDefaultColumnStyle(col, styles.plainTextColumnStyle);
        }

        // Dropdown for Cargo * (col 4)
        int cargoEnd = CargoAuditor.values().length + 1;
        addCatalogDropdownValidation(sheet, 4, "LIST_CARGO_AUDITOR", "$E$2:$E$" + cargoEnd,
                "Cargo", "Seleccione un cargo de Auditor.");

        setColumnWidths(sheet, new int[] { 5500, 5500, 5500, 8000, 7000, 6500 });
    }

    private void configureDataSheetHeaders(Sheet sheet, List<String> headers, TemplateStyles styles) {
        Row headerRow = sheet.createRow(0);
        headerRow.setHeightInPoints(24);
        for (int col = 0; col < headers.size(); col++) {
            Cell cell = headerRow.createCell(col);
            cell.setCellValue(headers.get(col));
            cell.setCellStyle(styles.headerStyle);
        }
        sheet.createFreezePane(0, 1);
    }

    private void addCatalogDropdownValidation(Sheet sheet, int colIndex, String rangeName, String cellRange,
            String promptTitle, String promptText) {
        Workbook wb = sheet.getWorkbook();
        if (wb.getName(rangeName) == null) {
            Name namedRange = wb.createName();
            namedRange.setNameName(rangeName);
            namedRange.setRefersToFormula("'" + UsuarioImportSchema.SHEET_CATALOGOS + "'!" + cellRange);
        }

        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidationConstraint constraint = helper.createFormulaListConstraint(rangeName);
        CellRangeAddressList addressList = new CellRangeAddressList(1, VALIDATION_LAST_ROW, colIndex, colIndex);
        DataValidation validation = helper.createValidation(constraint, addressList);
        validation.setShowErrorBox(false);
        validation.setEmptyCellAllowed(true);
        validation.setShowPromptBox(true);
        validation.createPromptBox(promptTitle, promptText);
        sheet.addValidationData(validation);
    }

    private void setColumnWidths(Sheet sheet, int[] widths) {
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i]);
        }
    }

    private static class TemplateStyles {
        final CellStyle titleStyle;
        final CellStyle sectionStyle;
        final CellStyle headerStyle;
        final CellStyle textStyle;
        final CellStyle borderedStyle;
        final CellStyle boldBorderedStyle;
        final CellStyle plainTextColumnStyle;
        final CellStyle dateColumnStyle;

        TemplateStyles(Workbook wb) {
            boolean isXssf = wb instanceof XSSFWorkbook;
            DataFormat dataFormat = wb.createDataFormat();

            // Title style
            Font titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            if (isXssf && titleFont instanceof XSSFFont xf) {
                xf.setColor(new XSSFColor(ADMIN_TITLE_COLOR, null));
            } else {
                titleFont.setColor(IndexedColors.DARK_GREEN.getIndex());
            }
            this.titleStyle = wb.createCellStyle();
            this.titleStyle.setFont(titleFont);

            // Section header style
            Font sectionFont = wb.createFont();
            sectionFont.setBold(true);
            sectionFont.setFontHeightInPoints((short) 11);
            if (isXssf && sectionFont instanceof XSSFFont xf) {
                xf.setColor(new XSSFColor(ADMIN_TITLE_COLOR, null));
            } else {
                sectionFont.setColor(IndexedColors.DARK_GREEN.getIndex());
            }
            this.sectionStyle = wb.createCellStyle();
            this.sectionStyle.setFont(sectionFont);
            if (isXssf && this.sectionStyle instanceof XSSFCellStyle xcs) {
                xcs.setFillForegroundColor(new XSSFColor(ADMIN_SUBHEADER_BG, null));
            } else {
                this.sectionStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            }
            this.sectionStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            this.sectionStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            applyThinBorders(this.sectionStyle);

            // Table header style
            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 10);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            this.headerStyle = wb.createCellStyle();
            this.headerStyle.setFont(headerFont);
            if (isXssf && this.headerStyle instanceof XSSFCellStyle xcs) {
                xcs.setFillForegroundColor(new XSSFColor(ADMIN_HEADER_BG, null));
            } else {
                this.headerStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            }
            this.headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            this.headerStyle.setAlignment(HorizontalAlignment.CENTER);
            this.headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            applyThinBorders(this.headerStyle);

            // Plain text style
            this.textStyle = wb.createCellStyle();
            this.textStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            // Bordered cell styles
            this.borderedStyle = wb.createCellStyle();
            this.borderedStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            this.borderedStyle.setWrapText(true);
            applyThinBorders(this.borderedStyle);

            Font boldFont = wb.createFont();
            boldFont.setBold(true);
            this.boldBorderedStyle = wb.createCellStyle();
            this.boldBorderedStyle.setFont(boldFont);
            this.boldBorderedStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            applyThinBorders(this.boldBorderedStyle);

            // Column default styles
            this.plainTextColumnStyle = wb.createCellStyle();
            this.plainTextColumnStyle.setDataFormat(dataFormat.getFormat("@"));

            this.dateColumnStyle = wb.createCellStyle();
            this.dateColumnStyle.setDataFormat(dataFormat.getFormat("dd/mm/yyyy"));
        }

        private static void applyThinBorders(CellStyle style) {
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
            short grey = IndexedColors.GREY_25_PERCENT.getIndex();
            style.setTopBorderColor(grey);
            style.setBottomBorderColor(grey);
            style.setLeftBorderColor(grey);
            style.setRightBorderColor(grey);
        }
    }
}
