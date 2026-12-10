package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.notification.EmailService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.unidad.UnidadRepository;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.CargoAdminGlobal;
import com.atlas.atlas_backend.usuario.CargoAdminUnidad;
import com.atlas.atlas_backend.usuario.CargoAuditor;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.RolRepository;
import com.atlas.atlas_backend.usuario.TipoDni;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.AdminGlobalRow;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.AdminUnidadRow;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.AuditorRow;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.DocenteRow;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.ImportPlan;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.PersistenceResult;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.RoleType;
import com.atlas.atlas_backend.usuario.importacion.UsuarioImportPersistenceService.WelcomeEmailTask;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

@Service
public class UsuarioImportService {

    private static final int MAX_TOTAL_ROWS = 5000;
    private static final int DB_QUERY_BATCH_SIZE = 500;
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final List<DateTimeFormatter> SUPPORTED_DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"));

    private final UsuarioRepository usuarioRepository;
    private final DocenteRepository docenteRepository;
    private final AdminUnidadRepository adminUnidadRepository;
    private final RolRepository rolRepository;
    private final UnidadRepository unidadRepository;
    private final UsuarioImportPersistenceService persistenceService;
    private final EmailService emailService;

    @Autowired
    public UsuarioImportService(
            UsuarioRepository usuarioRepository,
            DocenteRepository docenteRepository,
            AdminUnidadRepository adminUnidadRepository,
            RolRepository rolRepository,
            UnidadRepository unidadRepository,
            UsuarioImportPersistenceService persistenceService,
            EmailService emailService) {
        this.usuarioRepository = usuarioRepository;
        this.docenteRepository = docenteRepository;
        this.adminUnidadRepository = adminUnidadRepository;
        this.rolRepository = rolRepository;
        this.unidadRepository = unidadRepository;
        this.persistenceService = persistenceService;
        this.emailService = emailService;
    }

    public UsuarioImportResultDTO importarUsuarios(
            MultipartFile file,
            String authUsername,
            boolean isAdminGlobal,
            boolean soloValidar) {

        validateUploadedFile(file);

        List<UsuarioImportErrorDTO> errors = new ArrayList<>();
        List<DocenteRow> docenteRows = new ArrayList<>();
        List<AdminUnidadRow> adminUnidadRows = new ArrayList<>();
        List<AdminGlobalRow> adminGlobalRows = new ArrayList<>();
        List<AuditorRow> auditorRows = new ArrayList<>();

        int totalRowsDetected = 0;
        boolean anyRecognizedSheetFound = false;

        // Preload Unidades catalog once (indexed by normalized name and by ID)
        Map<String, Unidad> unidadesByNormalizedName = new HashMap<>();
        Map<Integer, Unidad> unidadesById = new HashMap<>();
        for (Unidad u : unidadRepository.findAll()) {
            if (u.getUnidadId() != null) {
                unidadesById.put(u.getUnidadId(), u);
            }
            if (u.getUnidadNombre() != null && !u.getUnidadNombre().isBlank()) {
                unidadesByNormalizedName.put(UsuarioImportSchema.normalizeKey(u.getUnidadNombre()), u);
            }
        }

        try (InputStream is = file.getInputStream();
                Workbook workbook = WorkbookFactory.create(is)) {

            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            DataFormatter dataFormatter = new DataFormatter(Locale.ROOT);

            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                if (sheet == null || workbook.isSheetHidden(i) || workbook.isSheetVeryHidden(i)) {
                    continue;
                }

                RoleType roleType = resolveSheetRoleType(sheet.getSheetName());
                if (roleType == null) {
                    continue;
                }
                anyRecognizedSheetFound = true;

                int dataRowsInSheet = countNonEmptyDataRows(sheet, evaluator, dataFormatter);
                if (dataRowsInSheet == 0) {
                    continue;
                }

                if (!isAdminGlobal && roleType != RoleType.DOCENTE) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Como Administrador de Unidad solo tiene permisos para importar usuarios con rol Docente. "
                                    + "La hoja '" + sheet.getSheetName() + "' contiene registros no permitidos.");
                }

                totalRowsDetected += dataRowsInSheet;
                if (totalRowsDetected > MAX_TOTAL_ROWS) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "El archivo supera el límite máximo permitido de " + MAX_TOTAL_ROWS
                                    + " usuarios por importación.");
                }

                switch (roleType) {
                    case DOCENTE -> parseDocentesSheet(sheet, evaluator, dataFormatter, docenteRows, errors);
                    case ADMIN_UNIDAD -> parseAdminUnidadSheet(sheet, evaluator, dataFormatter,
                            unidadesByNormalizedName, unidadesById, adminUnidadRows, errors);
                    case ADMIN_GLOBAL ->
                        parseAdminGlobalSheet(sheet, evaluator, dataFormatter, adminGlobalRows, errors);
                    case AUDITOR -> parseAuditoresSheet(sheet, evaluator, dataFormatter, auditorRows, errors);
                }
            }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (IOException | IllegalArgumentException e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No se pudo leer el archivo Excel. Verifique que sea un archivo .xlsx o .xls válido.");
        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El archivo Excel está dañado o tiene un formato no soportado.");
        }

        if (!anyRecognizedSheetFound) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El archivo no contiene ninguna hoja reconocida de la plantilla (Docentes, Admin de Unidad, Admin Global, Auditores).");
        }

        if (totalRowsDetected == 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El archivo no contiene filas de usuarios para importar.");
        }

        // Cross-sheet intra-file uniqueness validation
        validateIntraFileUniqueness(docenteRows, adminUnidadRows, adminGlobalRows, auditorRows, errors);

        // Database uniqueness validation (batched)
        validateDatabaseUniqueness(docenteRows, adminUnidadRows, adminGlobalRows, auditorRows, errors);

        // Resolve required Rol entities from DB
        Rol docenteRol = resolveRequiredRole(docenteRows.isEmpty(), List.of("Docente", "DOCENTE"),
                UsuarioImportSchema.SHEET_DOCENTES, "Docente", errors);
        Rol adminUnidadRol = resolveRequiredRole(adminUnidadRows.isEmpty(),
                List.of("Administrador de Unidad", "ADMIN_UNIDAD", "Admin de unidad"),
                UsuarioImportSchema.SHEET_ADMIN_UNIDAD, "Administrador de Unidad", errors);
        Rol adminGlobalRol = resolveRequiredRole(adminGlobalRows.isEmpty(),
                List.of("Administrador Global", "ADMIN_GLOBAL"),
                UsuarioImportSchema.SHEET_ADMIN_GLOBAL, "Administrador Global", errors);
        Rol auditorRol = resolveRequiredRole(auditorRows.isEmpty(),
                List.of("Auditor", "AUDITOR"),
                UsuarioImportSchema.SHEET_AUDITORES, "Auditor", errors);

        if (!errors.isEmpty()) {
            return UsuarioImportResultDTO.builder()
                    .exitoso(false)
                    .soloValidacion(soloValidar)
                    .mensaje("Se encontraron " + errors.size()
                            + " errores de validación. No se importó ningún usuario.")
                    .totalProcesados(totalRowsDetected)
                    .totalCreados(0)
                    .creadosPorRol(new LinkedHashMap<>())
                    .errores(errors)
                    .advertencias(new ArrayList<>())
                    .build();
        }

        if (soloValidar) {
            Map<String, Integer> previewPorRol = new LinkedHashMap<>();
            if (!docenteRows.isEmpty()) {
                previewPorRol.put(RoleType.DOCENTE.getDisplayName(), docenteRows.size());
            }
            if (!adminUnidadRows.isEmpty()) {
                previewPorRol.put(RoleType.ADMIN_UNIDAD.getDisplayName(), adminUnidadRows.size());
            }
            if (!adminGlobalRows.isEmpty()) {
                previewPorRol.put(RoleType.ADMIN_GLOBAL.getDisplayName(), adminGlobalRows.size());
            }
            if (!auditorRows.isEmpty()) {
                previewPorRol.put(RoleType.AUDITOR.getDisplayName(), auditorRows.size());
            }
            return UsuarioImportResultDTO.builder()
                    .exitoso(true)
                    .soloValidacion(true)
                    .mensaje("Validación exitosa. " + totalRowsDetected
                            + " usuarios listos para importar (no se guardaron cambios).")
                    .totalProcesados(totalRowsDetected)
                    .totalCreados(0)
                    .creadosPorRol(previewPorRol)
                    .errores(List.of())
                    .advertencias(List.of())
                    .build();
        }

        // Resolve authenticated user and responsible unit (if AdminUnidad)
        Usuario responsable = (authUsername != null && !authUsername.isBlank())
                ? usuarioRepository.findByUsername(authUsername.trim()).orElse(null)
                : null;
        Unidad unidadResponsable = resolveUnidadResponsable(responsable);

        ImportPlan plan = new ImportPlan(
                docenteRows, adminUnidadRows, adminGlobalRows, auditorRows,
                docenteRol, adminUnidadRol, adminGlobalRol, auditorRol);

        // Atomic transactional commit
        PersistenceResult persistenceResult = persistenceService.persistAll(plan, responsable, unidadResponsable);

        // Dispatch async welcome emails ONLY AFTER transaction commits
        List<String> warnings = dispatchWelcomeEmails(persistenceResult.emailTasks());

        int totalCreados = persistenceResult.totalCreados();
        String msg = warnings.isEmpty()
                ? "Se importaron " + totalCreados + " usuarios exitosamente."
                : "Se importaron " + totalCreados
                        + " usuarios exitosamente, pero hubo advertencias al enviar algunos correos.";

        return UsuarioImportResultDTO.builder()
                .exitoso(true)
                .soloValidacion(false)
                .mensaje(msg)
                .totalProcesados(totalRowsDetected)
                .totalCreados(totalCreados)
                .creadosPorRol(persistenceResult.creadosPorRol())
                .errores(List.of())
                .advertencias(warnings)
                .build();
    }

    private void validateUploadedFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe adjuntar un archivo Excel (.xlsx o .xls).");
        }
        String filename = file.getOriginalFilename();
        if (filename != null && !filename.isBlank()) {
            String lower = filename.trim().toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Formato de archivo no soportado. Solo se permiten archivos .xlsx o .xls.");
            }
        }
    }

    private RoleType resolveSheetRoleType(String sheetName) {
        String normalized = UsuarioImportSchema.normalizeKey(sheetName);
        return switch (normalized) {
            case "docentes", "docente" -> RoleType.DOCENTE;
            case "admin de unidad", "administrador de unidad", "administradores de unidad", "admin unidad" ->
                RoleType.ADMIN_UNIDAD;
            case "admin global", "administrador global", "administradores globales" -> RoleType.ADMIN_GLOBAL;
            case "auditores", "auditor" -> RoleType.AUDITOR;
            default -> null;
        };
    }

    private int countNonEmptyDataRows(Sheet sheet, FormulaEvaluator evaluator, DataFormatter formatter) {
        int count = 0;
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (!isRowEmpty(row, evaluator, formatter)) {
                count++;
            }
        }
        return count;
    }

    private boolean isRowEmpty(Row row, FormulaEvaluator evaluator, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        short lastCell = row.getLastCellNum();
        if (lastCell <= 0) {
            return true;
        }
        for (int c = 0; c < lastCell; c++) {
            String val = readCellAsString(row.getCell(c), evaluator, formatter);
            if (val != null && !val.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Integer> mapHeaders(Sheet sheet, FormulaEvaluator evaluator, DataFormatter formatter) {
        Map<String, Integer> headerMap = new HashMap<>();
        Row headerRow = sheet.getRow(0);
        if (headerRow == null) {
            return headerMap;
        }
        for (int c = 0; c < headerRow.getLastCellNum(); c++) {
            String raw = readCellAsString(headerRow.getCell(c), evaluator, formatter);
            String key = UsuarioImportSchema.normalizeKey(raw);
            if (!key.isEmpty()) {
                headerMap.putIfAbsent(key, c);
            }
        }
        return headerMap;
    }

    private Integer findColumn(Map<String, Integer> headerMap, String... aliases) {
        for (String alias : aliases) {
            Integer idx = headerMap.get(UsuarioImportSchema.normalizeKey(alias));
            if (idx != null) {
                return idx;
            }
        }
        return null;
    }

    private void parseDocentesSheet(
            Sheet sheet,
            FormulaEvaluator evaluator,
            DataFormatter formatter,
            List<DocenteRow> outRows,
            List<UsuarioImportErrorDTO> errors) {

        String sheetName = sheet.getSheetName();
        Map<String, Integer> headers = mapHeaders(sheet, evaluator, formatter);

        Integer colUsername = findColumn(headers, "username", "usuario", "nombre de usuario");
        Integer colApellido = findColumn(headers, "apellido");
        Integer colNombre = findColumn(headers, "nombre");
        Integer colEmail = findColumn(headers, "email institucional", "correo institucional", "correo", "email");
        Integer colTipoDni = findColumn(headers, "tipo dni", "tipo documento");
        Integer colDni = findColumn(headers, "dni", "documento");
        Integer colCuil = findColumn(headers, "cuil", "cuit");
        Integer colLegajo = findColumn(headers, "legajo");
        Integer colFechaIngreso = findColumn(headers, "fecha ingreso", "fecha de ingreso");
        Integer colDomicilio = findColumn(headers, "domicilio", "direccion");
        Integer colAntigPrevia = findColumn(headers, "antiguedad previa", "antig previa", "antiguedad");
        Integer colEstado = findColumn(headers, "estado");
        Integer colTelefonos = findColumn(headers, "telefonos", "telefono");

        List<String> missingHeaders = new ArrayList<>();
        if (colUsername == null)
            missingHeaders.add("Username *");
        if (colApellido == null)
            missingHeaders.add("Apellido *");
        if (colNombre == null)
            missingHeaders.add("Nombre *");
        if (colEmail == null)
            missingHeaders.add("Email Institucional *");
        if (colDni == null)
            missingHeaders.add("DNI *");
        if (colCuil == null)
            missingHeaders.add("CUIL *");
        if (colFechaIngreso == null)
            missingHeaders.add("Fecha Ingreso *");

        if (!missingHeaders.isEmpty()) {
            addError(errors, sheetName, 1, "Encabezados", String.join(", ", missingHeaders),
                    "Faltan columnas obligatorias en la hoja: " + String.join(", ", missingHeaders));
            return;
        }
        if (colUsername == null || colApellido == null || colNombre == null || colEmail == null
                || colDni == null || colCuil == null || colFechaIngreso == null) {
            return;
        }

        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (isRowEmpty(row, evaluator, formatter)) {
                continue;
            }
            int excelRow = r + 1;
            int errorsBefore = errors.size();

            String username = validateUsername(sheetName, excelRow, readCell(row, colUsername, evaluator, formatter),
                    errors);
            String apellido = validateRequiredText(sheetName, excelRow, "Apellido",
                    readCell(row, colApellido, evaluator, formatter), 50, errors);
            String nombre = validateRequiredText(sheetName, excelRow, "Nombre",
                    readCell(row, colNombre, evaluator, formatter), 50, errors);
            String email = validateEmail(sheetName, excelRow, "Email Institucional",
                    readCell(row, colEmail, evaluator, formatter), errors);

            String tipoDniRaw = colTipoDni != null ? readCell(row, colTipoDni, evaluator, formatter) : null;
            String tipoDni = "DNI";
            if (tipoDniRaw != null && !tipoDniRaw.isBlank()) {
                try {
                    tipoDni = TipoDni.fromString(tipoDniRaw.trim()).name();
                } catch (IllegalArgumentException e) {
                    addError(errors, sheetName, excelRow, "Tipo DNI", tipoDniRaw,
                            "Tipo DNI inválido. Valores válidos: DNI, PASAPORTE, LC, LE, CI.");
                }
            }

            Long dni = parseDni(sheetName, excelRow, row.getCell(colDni), evaluator, formatter, errors);
            Long cuil = parseCuil(sheetName, excelRow, row.getCell(colCuil), evaluator, formatter, errors);
            Integer legajo = colLegajo != null
                    ? parseOptionalPositiveInt(sheetName, excelRow, "Legajo", row.getCell(colLegajo), evaluator,
                            formatter, errors)
                    : null;
            LocalDate fechaIngreso = parseRequiredDate(sheetName, excelRow, "Fecha Ingreso",
                    row.getCell(colFechaIngreso),
                    evaluator, formatter, errors);

            String domicilio = colDomicilio != null ? readCell(row, colDomicilio, evaluator, formatter) : null;
            if (domicilio != null && domicilio.length() > 100) {
                addError(errors, sheetName, excelRow, "Domicilio", domicilio,
                        "El domicilio no puede superar los 100 caracteres.");
            }
            if (domicilio != null && domicilio.isBlank()) {
                domicilio = null;
            }

            Integer antigPrevia = 0;
            if (colAntigPrevia != null) {
                Integer parsedAntig = parseOptionalNonNegativeInt(sheetName, excelRow, "Antigüedad Previa",
                        row.getCell(colAntigPrevia), evaluator, formatter, errors);
                if (parsedAntig != null) {
                    antigPrevia = parsedAntig;
                }
            }

            String estadoRaw = colEstado != null ? readCell(row, colEstado, evaluator, formatter) : null;
            String estado = "Inactivo";
            if (estadoRaw != null && !estadoRaw.isBlank()) {
                String matchedEstado = matchDocenteEstado(estadoRaw.trim());
                if (matchedEstado == null) {
                    addError(errors, sheetName, excelRow, "Estado", estadoRaw,
                            "Estado de docente inválido. Valores válidos: Activo, Inactivo, Licencia.");
                } else {
                    estado = matchedEstado;
                }
            }

            List<String> telefonos = colTelefonos != null
                    ? parseTelefonos(sheetName, excelRow, readCell(row, colTelefonos, evaluator, formatter), errors)
                    : List.of();

            if (errors.size() == errorsBefore) {
                outRows.add(new DocenteRow(
                        sheetName, excelRow, username, apellido, nombre, email,
                        tipoDni, dni, cuil, legajo, fechaIngreso, domicilio,
                        antigPrevia, estado, telefonos));
            }
        }
    }

    private void parseAdminUnidadSheet(
            Sheet sheet,
            FormulaEvaluator evaluator,
            DataFormatter formatter,
            Map<String, Unidad> unidadesByNormalizedName,
            Map<Integer, Unidad> unidadesById,
            List<AdminUnidadRow> outRows,
            List<UsuarioImportErrorDTO> errors) {

        String sheetName = sheet.getSheetName();
        Map<String, Integer> headers = mapHeaders(sheet, evaluator, formatter);

        Integer colUsername = findColumn(headers, "username", "usuario", "nombre de usuario");
        Integer colApellido = findColumn(headers, "apellido");
        Integer colNombre = findColumn(headers, "nombre");
        Integer colCorreo = findColumn(headers, "correo", "email", "correo electronico");
        Integer colCargo = findColumn(headers, "cargo", "cargo nombre");
        Integer colUnidad = findColumn(headers, "unidad", "unidad academica", "unidad id");
        Integer colTelefonos = findColumn(headers, "telefonos", "telefono");

        List<String> missingHeaders = new ArrayList<>();
        if (colUsername == null)
            missingHeaders.add("Username *");
        if (colApellido == null)
            missingHeaders.add("Apellido *");
        if (colNombre == null)
            missingHeaders.add("Nombre *");
        if (colCorreo == null)
            missingHeaders.add("Correo *");
        if (colCargo == null)
            missingHeaders.add("Cargo *");
        if (colUnidad == null)
            missingHeaders.add("Unidad *");

        if (!missingHeaders.isEmpty()) {
            addError(errors, sheetName, 1, "Encabezados", String.join(", ", missingHeaders),
                    "Faltan columnas obligatorias en la hoja: " + String.join(", ", missingHeaders));
            return;
        }
        if (colUsername == null || colApellido == null || colNombre == null
                || colCorreo == null || colCargo == null || colUnidad == null) {
            return;
        }

        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (isRowEmpty(row, evaluator, formatter)) {
                continue;
            }
            int excelRow = r + 1;
            int errorsBefore = errors.size();

            String username = validateUsername(sheetName, excelRow, readCell(row, colUsername, evaluator, formatter),
                    errors);
            String apellido = validateRequiredText(sheetName, excelRow, "Apellido",
                    readCell(row, colApellido, evaluator, formatter), 50, errors);
            String nombre = validateRequiredText(sheetName, excelRow, "Nombre",
                    readCell(row, colNombre, evaluator, formatter), 50, errors);
            String correo = validateEmail(sheetName, excelRow, "Correo", readCell(row, colCorreo, evaluator, formatter),
                    errors);

            String cargoRaw = readCell(row, colCargo, evaluator, formatter);
            CargoAdminUnidad cargo = null;
            if (cargoRaw == null || cargoRaw.isBlank()) {
                addError(errors, sheetName, excelRow, "Cargo", "", "El cargo es obligatorio.");
            } else {
                try {
                    cargo = CargoAdminUnidad.fromString(cargoRaw);
                } catch (IllegalArgumentException e) {
                    addError(errors, sheetName, excelRow, "Cargo", cargoRaw,
                            "Cargo de Administrador de Unidad inválido. Valores válidos: Director, Vice Director, Secretaría Administrativa.");
                }
            }

            String unidadRaw = readNumericSafeString(row.getCell(colUnidad), evaluator, formatter);
            Unidad unidad = null;
            if (unidadRaw == null || unidadRaw.isBlank()) {
                addError(errors, sheetName, excelRow, "Unidad", "", "La unidad es obligatoria.");
            } else {
                unidad = resolveUnidad(unidadRaw, unidadesByNormalizedName, unidadesById);
                if (unidad == null) {
                    addError(errors, sheetName, excelRow, "Unidad", unidadRaw,
                            "No se encontró una unidad académica con ese nombre o ID.");
                }
            }

            List<String> telefonos = colTelefonos != null
                    ? parseTelefonos(sheetName, excelRow, readCell(row, colTelefonos, evaluator, formatter), errors)
                    : List.of();

            if (errors.size() == errorsBefore) {
                outRows.add(new AdminUnidadRow(
                        sheetName, excelRow, username, apellido, nombre, correo, cargo, unidad, telefonos));
            }
        }
    }

    private void parseAdminGlobalSheet(
            Sheet sheet,
            FormulaEvaluator evaluator,
            DataFormatter formatter,
            List<AdminGlobalRow> outRows,
            List<UsuarioImportErrorDTO> errors) {

        String sheetName = sheet.getSheetName();
        Map<String, Integer> headers = mapHeaders(sheet, evaluator, formatter);

        Integer colUsername = findColumn(headers, "username", "usuario", "nombre de usuario");
        Integer colApellido = findColumn(headers, "apellido");
        Integer colNombre = findColumn(headers, "nombre");
        Integer colCorreo = findColumn(headers, "correo", "email", "correo electronico");
        Integer colCargo = findColumn(headers, "cargo", "cargo nombre");
        Integer colTelefonos = findColumn(headers, "telefonos", "telefono");

        List<String> missingHeaders = new ArrayList<>();
        if (colUsername == null)
            missingHeaders.add("Username *");
        if (colApellido == null)
            missingHeaders.add("Apellido *");
        if (colNombre == null)
            missingHeaders.add("Nombre *");
        if (colCorreo == null)
            missingHeaders.add("Correo *");
        if (colCargo == null)
            missingHeaders.add("Cargo *");

        if (!missingHeaders.isEmpty()) {
            addError(errors, sheetName, 1, "Encabezados", String.join(", ", missingHeaders),
                    "Faltan columnas obligatorias en la hoja: " + String.join(", ", missingHeaders));
            return;
        }

        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (isRowEmpty(row, evaluator, formatter)) {
                continue;
            }
            int excelRow = r + 1;
            int errorsBefore = errors.size();

            String username = validateUsername(sheetName, excelRow, readCell(row, colUsername, evaluator, formatter),
                    errors);
            String apellido = validateRequiredText(sheetName, excelRow, "Apellido",
                    readCell(row, colApellido, evaluator, formatter), 50, errors);
            String nombre = validateRequiredText(sheetName, excelRow, "Nombre",
                    readCell(row, colNombre, evaluator, formatter), 50, errors);
            String correo = validateEmail(sheetName, excelRow, "Correo", readCell(row, colCorreo, evaluator, formatter),
                    errors);

            String cargoRaw = readCell(row, colCargo, evaluator, formatter);
            CargoAdminGlobal cargo = null;
            if (cargoRaw == null || cargoRaw.isBlank()) {
                addError(errors, sheetName, excelRow, "Cargo", "", "El cargo es obligatorio.");
            } else {
                try {
                    cargo = CargoAdminGlobal.fromString(cargoRaw);
                } catch (IllegalArgumentException e) {
                    addError(errors, sheetName, excelRow, "Cargo", cargoRaw,
                            "Cargo de Administrador Global inválido. Valores válidos: Dirección de Personal, Despacho.");
                }
            }

            List<String> telefonos = colTelefonos != null
                    ? parseTelefonos(sheetName, excelRow, readCell(row, colTelefonos, evaluator, formatter), errors)
                    : List.of();

            if (errors.size() == errorsBefore) {
                outRows.add(new AdminGlobalRow(
                        sheetName, excelRow, username, apellido, nombre, correo, cargo, telefonos));
            }
        }
    }

    private void parseAuditoresSheet(
            Sheet sheet,
            FormulaEvaluator evaluator,
            DataFormatter formatter,
            List<AuditorRow> outRows,
            List<UsuarioImportErrorDTO> errors) {

        String sheetName = sheet.getSheetName();
        Map<String, Integer> headers = mapHeaders(sheet, evaluator, formatter);

        Integer colUsername = findColumn(headers, "username", "usuario", "nombre de usuario");
        Integer colApellido = findColumn(headers, "apellido");
        Integer colNombre = findColumn(headers, "nombre");
        Integer colCorreo = findColumn(headers, "correo", "email", "correo electronico");
        Integer colCargo = findColumn(headers, "cargo", "cargo nombre");
        Integer colTelefonos = findColumn(headers, "telefonos", "telefono");

        List<String> missingHeaders = new ArrayList<>();
        if (colUsername == null)
            missingHeaders.add("Username *");
        if (colApellido == null)
            missingHeaders.add("Apellido *");
        if (colNombre == null)
            missingHeaders.add("Nombre *");
        if (colCorreo == null)
            missingHeaders.add("Correo *");
        if (colCargo == null)
            missingHeaders.add("Cargo *");

        if (!missingHeaders.isEmpty()) {
            addError(errors, sheetName, 1, "Encabezados", String.join(", ", missingHeaders),
                    "Faltan columnas obligatorias en la hoja: " + String.join(", ", missingHeaders));
            return;
        }

        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (isRowEmpty(row, evaluator, formatter)) {
                continue;
            }
            int excelRow = r + 1;
            int errorsBefore = errors.size();

            String username = validateUsername(sheetName, excelRow, readCell(row, colUsername, evaluator, formatter),
                    errors);
            String apellido = validateRequiredText(sheetName, excelRow, "Apellido",
                    readCell(row, colApellido, evaluator, formatter), 50, errors);
            String nombre = validateRequiredText(sheetName, excelRow, "Nombre",
                    readCell(row, colNombre, evaluator, formatter), 50, errors);
            String correo = validateEmail(sheetName, excelRow, "Correo", readCell(row, colCorreo, evaluator, formatter),
                    errors);

            String cargoRaw = readCell(row, colCargo, evaluator, formatter);
            CargoAuditor cargo = null;
            if (cargoRaw == null || cargoRaw.isBlank()) {
                addError(errors, sheetName, excelRow, "Cargo", "", "El cargo es obligatorio.");
            } else {
                try {
                    cargo = CargoAuditor.fromString(cargoRaw);
                } catch (IllegalArgumentException e) {
                    addError(errors, sheetName, excelRow, "Cargo", cargoRaw,
                            "Cargo de Auditor inválido. Valores válidos: Decano, Vicedecano, Secretaría Académica.");
                }
            }

            List<String> telefonos = colTelefonos != null
                    ? parseTelefonos(sheetName, excelRow, readCell(row, colTelefonos, evaluator, formatter), errors)
                    : List.of();

            if (errors.size() == errorsBefore) {
                outRows.add(new AuditorRow(
                        sheetName, excelRow, username, apellido, nombre, correo, cargo, telefonos));
            }
        }
    }

    private void validateIntraFileUniqueness(
            List<DocenteRow> docenteRows,
            List<AdminUnidadRow> adminUnidadRows,
            List<AdminGlobalRow> adminGlobalRows,
            List<AuditorRow> auditorRows,
            List<UsuarioImportErrorDTO> errors) {

        Map<String, String> seenUsernames = new HashMap<>();
        Map<String, String> seenEmails = new HashMap<>();
        Map<Long, String> seenDnis = new HashMap<>();
        Map<Long, String> seenCuils = new HashMap<>();
        Map<Integer, String> seenLegajos = new HashMap<>();

        for (DocenteRow row : docenteRows) {
            checkDuplicate(seenUsernames, row.username().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Username", row.username(), "El nombre de usuario está duplicado dentro del archivo", errors);
            checkDuplicate(seenEmails, row.emailInstitucional().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Email Institucional", row.emailInstitucional(),
                    "El correo electrónico está duplicado dentro del archivo", errors);
            checkDuplicate(seenDnis, row.dni(), row.hoja(), row.fila(),
                    "DNI", String.valueOf(row.dni()), "El DNI está duplicado dentro del archivo", errors);
            checkDuplicate(seenCuils, row.cuil(), row.hoja(), row.fila(),
                    "CUIL", String.valueOf(row.cuil()), "El CUIL está duplicado dentro del archivo", errors);
            if (row.legajo() != null) {
                checkDuplicate(seenLegajos, row.legajo(), row.hoja(), row.fila(),
                        "Legajo", String.valueOf(row.legajo()), "El legajo está duplicado dentro del archivo", errors);
            }
        }

        for (AdminUnidadRow row : adminUnidadRows) {
            checkDuplicate(seenUsernames, row.username().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Username", row.username(), "El nombre de usuario está duplicado dentro del archivo", errors);
            checkDuplicate(seenEmails, row.correo().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Correo", row.correo(), "El correo electrónico está duplicado dentro del archivo", errors);
        }

        for (AdminGlobalRow row : adminGlobalRows) {
            checkDuplicate(seenUsernames, row.username().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Username", row.username(), "El nombre de usuario está duplicado dentro del archivo", errors);
            checkDuplicate(seenEmails, row.correo().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Correo", row.correo(), "El correo electrónico está duplicado dentro del archivo", errors);
        }

        for (AuditorRow row : auditorRows) {
            checkDuplicate(seenUsernames, row.username().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Username", row.username(), "El nombre de usuario está duplicado dentro del archivo", errors);
            checkDuplicate(seenEmails, row.correo().toLowerCase(Locale.ROOT), row.hoja(), row.fila(),
                    "Correo", row.correo(), "El correo electrónico está duplicado dentro del archivo", errors);
        }
    }

    private <T> void checkDuplicate(
            Map<T, String> seenMap,
            T key,
            String hoja,
            int fila,
            String campo,
            String displayValue,
            String baseMessage,
            List<UsuarioImportErrorDTO> errors) {
        String location = hoja + " (fila " + fila + ")";
        String existingLocation = seenMap.putIfAbsent(key, location);
        if (existingLocation != null) {
            addError(errors, hoja, fila, campo, displayValue,
                    baseMessage + " (ya aparece en " + existingLocation + ").");
        }
    }

    private void validateDatabaseUniqueness(
            List<DocenteRow> docenteRows,
            List<AdminUnidadRow> adminUnidadRows,
            List<AdminGlobalRow> adminGlobalRows,
            List<AuditorRow> auditorRows,
            List<UsuarioImportErrorDTO> errors) {

        Set<String> allUsernamesLower = new HashSet<>();
        Set<String> allEmailsLower = new HashSet<>();
        Set<Long> allDnis = new HashSet<>();
        Set<Long> allCuils = new HashSet<>();
        Set<Integer> allLegajos = new HashSet<>();

        for (DocenteRow r : docenteRows) {
            allUsernamesLower.add(r.username().toLowerCase(Locale.ROOT));
            allEmailsLower.add(r.emailInstitucional().toLowerCase(Locale.ROOT));
            allDnis.add(r.dni());
            allCuils.add(r.cuil());
            if (r.legajo() != null) {
                allLegajos.add(r.legajo());
            }
        }
        for (AdminUnidadRow r : adminUnidadRows) {
            allUsernamesLower.add(r.username().toLowerCase(Locale.ROOT));
            allEmailsLower.add(r.correo().toLowerCase(Locale.ROOT));
        }
        for (AdminGlobalRow r : adminGlobalRows) {
            allUsernamesLower.add(r.username().toLowerCase(Locale.ROOT));
            allEmailsLower.add(r.correo().toLowerCase(Locale.ROOT));
        }
        for (AuditorRow r : auditorRows) {
            allUsernamesLower.add(r.username().toLowerCase(Locale.ROOT));
            allEmailsLower.add(r.correo().toLowerCase(Locale.ROOT));
        }

        Set<String> existingUsernames = queryInBatches(allUsernamesLower,
                usuarioRepository::findExistingUsernamesLower);
        Set<String> existingEmails = new HashSet<>(
                queryInBatches(allEmailsLower, usuarioRepository::findExistingCorreosLower));
        existingEmails
                .addAll(queryInBatches(allEmailsLower, docenteRepository::findExistingEmailsInstitucionalesLower));
        Set<Long> existingDnis = queryInBatches(allDnis, docenteRepository::findExistingDnis);
        Set<Long> existingCuils = queryInBatches(allCuils, docenteRepository::findExistingCuils);
        Set<Integer> existingLegajos = queryInBatches(allLegajos, docenteRepository::findExistingLegajos);

        for (DocenteRow r : docenteRows) {
            if (existingUsernames.contains(r.username().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Username", r.username(),
                        "El nombre de usuario ya existe en el sistema.");
            }
            if (existingEmails.contains(r.emailInstitucional().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Email Institucional", r.emailInstitucional(),
                        "El correo electrónico ya se encuentra registrado en el sistema.");
            }
            if (existingDnis.contains(r.dni())) {
                addError(errors, r.hoja(), r.fila(), "DNI", String.valueOf(r.dni()),
                        "El DNI ya se encuentra registrado en el sistema.");
            }
            if (existingCuils.contains(r.cuil())) {
                addError(errors, r.hoja(), r.fila(), "CUIL", String.valueOf(r.cuil()),
                        "El CUIL ya se encuentra registrado en el sistema.");
            }
            if (r.legajo() != null && existingLegajos.contains(r.legajo())) {
                addError(errors, r.hoja(), r.fila(), "Legajo", String.valueOf(r.legajo()),
                        "El legajo ya se encuentra registrado en el sistema.");
            }
        }

        for (AdminUnidadRow r : adminUnidadRows) {
            if (existingUsernames.contains(r.username().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Username", r.username(),
                        "El nombre de usuario ya existe en el sistema.");
            }
            if (existingEmails.contains(r.correo().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Correo", r.correo(),
                        "El correo electrónico ya se encuentra registrado en el sistema.");
            }
        }

        for (AdminGlobalRow r : adminGlobalRows) {
            if (existingUsernames.contains(r.username().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Username", r.username(),
                        "El nombre de usuario ya existe en el sistema.");
            }
            if (existingEmails.contains(r.correo().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Correo", r.correo(),
                        "El correo electrónico ya se encuentra registrado en el sistema.");
            }
        }

        for (AuditorRow r : auditorRows) {
            if (existingUsernames.contains(r.username().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Username", r.username(),
                        "El nombre de usuario ya existe en el sistema.");
            }
            if (existingEmails.contains(r.correo().toLowerCase(Locale.ROOT))) {
                addError(errors, r.hoja(), r.fila(), "Correo", r.correo(),
                        "El correo electrónico ya se encuentra registrado en el sistema.");
            }
        }
    }

    private <T> Set<T> queryInBatches(Set<T> items, Function<Collection<T>, Set<T>> queryFn) {
        if (items == null || items.isEmpty()) {
            return Set.of();
        }
        List<T> list = new ArrayList<>(items);
        Set<T> result = new HashSet<>();
        for (int i = 0; i < list.size(); i += DB_QUERY_BATCH_SIZE) {
            List<T> batch = list.subList(i, Math.min(i + DB_QUERY_BATCH_SIZE, list.size()));
            Set<T> found = queryFn.apply(batch);
            if (found != null) {
                result.addAll(found);
            }
        }
        return result;
    }

    private Rol resolveRequiredRole(boolean skip, List<String> candidateNames, String sheetName, String displayName,
            List<UsuarioImportErrorDTO> errors) {
        if (skip) {
            return null;
        }
        for (String name : candidateNames) {
            Optional<Rol> found = rolRepository.findByNombre(name);
            if (found.isPresent()) {
                return found.get();
            }
        }
        addError(errors, sheetName, 1, "Rol", displayName,
                "Rol '" + displayName + "' no configurado en la base de datos.");
        return null;
    }

    private Unidad resolveUnidadResponsable(Usuario responsable) {
        if (responsable == null) {
            return null;
        }
        if (responsable instanceof AdminUnidad au) {
            return au.getUnidad();
        }
        if (responsable.getId() != null) {
            return adminUnidadRepository.findById(Objects.requireNonNull(responsable.getId()))
                    .map(au -> au != null ? au.getUnidad() : null)
                    .orElse(null);
        }
        return null;
    }

    private List<String> dispatchWelcomeEmails(List<WelcomeEmailTask> emailTasks) {
        List<String> warnings = new ArrayList<>();
        if (emailService == null || emailTasks == null) {
            return warnings;
        }
        for (WelcomeEmailTask task : emailTasks) {
            try {
                switch (task.roleType()) {
                    case DOCENTE -> emailService.sendWelcomeDocente(task.email(), task.provisionalPassword());
                    case ADMIN_UNIDAD -> emailService.sendWelcomeAdminUnidad(task.email(), task.provisionalPassword());
                    case ADMIN_GLOBAL -> emailService.sendWelcomeAdminGlobal(task.email(), task.provisionalPassword());
                    case AUDITOR -> emailService.sendWelcomeAuditor(task.email(), task.provisionalPassword());
                }
            } catch (Exception e) {
                warnings.add("No se pudo enviar el correo de bienvenida a " + task.email() + ".");
            }
        }
        return warnings;
    }

    // --- Field parsers and validators ---

    private String validateUsername(String sheetName, int rowNum, String raw, List<UsuarioImportErrorDTO> errors) {
        if (raw == null || raw.isBlank()) {
            addError(errors, sheetName, rowNum, "Username", "", "El nombre de usuario es obligatorio.");
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 50) {
            addError(errors, sheetName, rowNum, "Username", trimmed,
                    "El nombre de usuario no puede superar los 50 caracteres.");
            return null;
        }
        if (trimmed.chars().anyMatch(Character::isWhitespace)) {
            addError(errors, sheetName, rowNum, "Username", trimmed,
                    "El nombre de usuario no puede contener espacios.");
            return null;
        }
        return trimmed;
    }

    private String validateRequiredText(String sheetName, int rowNum, String fieldName, String raw, int maxLength,
            List<UsuarioImportErrorDTO> errors) {
        if (raw == null || raw.isBlank()) {
            addError(errors, sheetName, rowNum, fieldName, "", "El campo " + fieldName + " es obligatorio.");
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLength) {
            addError(errors, sheetName, rowNum, fieldName, trimmed,
                    "El campo " + fieldName + " no puede superar los " + maxLength + " caracteres.");
            return null;
        }
        return trimmed;
    }

    private String validateEmail(String sheetName, int rowNum, String fieldName, String raw,
            List<UsuarioImportErrorDTO> errors) {
        if (raw == null || raw.isBlank()) {
            addError(errors, sheetName, rowNum, fieldName, "", "El correo electrónico es obligatorio.");
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 50) {
            addError(errors, sheetName, rowNum, fieldName, trimmed,
                    "El correo electrónico no puede superar los 50 caracteres.");
            return null;
        }
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            addError(errors, sheetName, rowNum, fieldName, trimmed, "Formato de correo electrónico inválido.");
            return null;
        }
        return trimmed;
    }

    private Long parseDni(String sheetName, int rowNum, Cell cell, FormulaEvaluator evaluator, DataFormatter formatter,
            List<UsuarioImportErrorDTO> errors) {
        if (hasFractionalNumericValue(cell, evaluator)) {
            addError(errors, sheetName, rowNum, "DNI", readNumericSafeString(cell, evaluator, formatter),
                    "El DNI debe ser un número entero sin decimales.");
            return null;
        }
        String raw = readNumericSafeString(cell, evaluator, formatter);
        if (raw == null || raw.isBlank()) {
            addError(errors, sheetName, rowNum, "DNI", "", "El DNI es obligatorio.");
            return null;
        }
        String digits = raw.replace(".", "").replace(" ", "").trim();
        if (!digits.matches("^\\d{6,10}$")) {
            addError(errors, sheetName, rowNum, "DNI", raw,
                    "El DNI debe ser numérico y tener entre 6 y 10 dígitos.");
            return null;
        }
        try {
            long val = Long.parseLong(digits);
            if (val <= 0) {
                addError(errors, sheetName, rowNum, "DNI", raw, "El DNI debe ser un número positivo.");
                return null;
            }
            return val;
        } catch (NumberFormatException e) {
            addError(errors, sheetName, rowNum, "DNI", raw, "El DNI no es un número válido.");
            return null;
        }
    }

    private Long parseCuil(String sheetName, int rowNum, Cell cell, FormulaEvaluator evaluator, DataFormatter formatter,
            List<UsuarioImportErrorDTO> errors) {
        if (hasFractionalNumericValue(cell, evaluator)) {
            addError(errors, sheetName, rowNum, "CUIL", readNumericSafeString(cell, evaluator, formatter),
                    "El CUIL debe ser un número entero de 11 dígitos sin decimales.");
            return null;
        }
        String raw = readNumericSafeString(cell, evaluator, formatter);
        if (raw == null || raw.isBlank()) {
            addError(errors, sheetName, rowNum, "CUIL", "", "El CUIL es obligatorio.");
            return null;
        }
        String digits = raw.replace("-", "").replace(".", "").replace(" ", "").trim();
        if (!digits.matches("^\\d{11}$")) {
            addError(errors, sheetName, rowNum, "CUIL", raw,
                    "El CUIL debe contener exactamente 11 dígitos numéricos (ej. 20123456789 o 20-12345678-9).");
            return null;
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            addError(errors, sheetName, rowNum, "CUIL", raw, "El CUIL no es un número válido.");
            return null;
        }
    }

    private Integer parseOptionalPositiveInt(String sheetName, int rowNum, String fieldName, Cell cell,
            FormulaEvaluator evaluator, DataFormatter formatter, List<UsuarioImportErrorDTO> errors) {
        if (hasFractionalNumericValue(cell, evaluator)) {
            addError(errors, sheetName, rowNum, fieldName, readNumericSafeString(cell, evaluator, formatter),
                    "El campo " + fieldName + " debe ser un número entero positivo sin decimales.");
            return null;
        }
        String raw = readNumericSafeString(cell, evaluator, formatter);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = raw.replace(".", "").replace(" ", "").trim();
        if (!digits.matches("^\\d+$")) {
            addError(errors, sheetName, rowNum, fieldName, raw,
                    "El campo " + fieldName + " debe ser un número entero positivo.");
            return null;
        }
        try {
            int val = Integer.parseInt(digits);
            if (val <= 0) {
                addError(errors, sheetName, rowNum, fieldName, raw,
                        "El campo " + fieldName + " debe ser mayor que cero.");
                return null;
            }
            return val;
        } catch (NumberFormatException e) {
            addError(errors, sheetName, rowNum, fieldName, raw,
                    "El campo " + fieldName + " supera el rango numérico permitido.");
            return null;
        }
    }

    private boolean hasFractionalNumericValue(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return false;
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA && evaluator != null) {
            type = evaluator.evaluateFormulaCell(cell);
        }
        if (type == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            double v = cell.getNumericCellValue();
            return Double.isFinite(v) && v != Math.floor(v);
        }
        return false;
    }

    private Integer parseOptionalNonNegativeInt(String sheetName, int rowNum, String fieldName, Cell cell,
            FormulaEvaluator evaluator, DataFormatter formatter, List<UsuarioImportErrorDTO> errors) {
        String raw = readNumericSafeString(cell, evaluator, formatter);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String clean = raw.trim();
        if (!clean.matches("^\\d+$")) {
            addError(errors, sheetName, rowNum, fieldName, raw,
                    "El campo " + fieldName + " debe ser un número entero mayor o igual a 0.");
            return null;
        }
        try {
            return Integer.parseInt(clean);
        } catch (NumberFormatException e) {
            addError(errors, sheetName, rowNum, fieldName, raw,
                    "El campo " + fieldName + " supera el rango numérico permitido.");
            return null;
        }
    }

    private LocalDate parseRequiredDate(String sheetName, int rowNum, String fieldName, Cell cell,
            FormulaEvaluator evaluator, DataFormatter formatter, List<UsuarioImportErrorDTO> errors) {
        if (cell == null) {
            addError(errors, sheetName, rowNum, fieldName, "", "La fecha de ingreso es obligatoria.");
            return null;
        }

        CellType effectiveType = cell.getCellType();
        if (effectiveType == CellType.FORMULA && evaluator != null) {
            effectiveType = evaluator.evaluateFormulaCell(cell);
        }

        if (effectiveType == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            java.util.Date date = cell.getDateCellValue();
            if (date != null) {
                return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            }
        }

        String raw = readCellAsString(cell, evaluator, formatter);
        if (raw == null || raw.isBlank()) {
            addError(errors, sheetName, rowNum, fieldName, "", "La fecha de ingreso es obligatoria.");
            return null;
        }

        String trimmed = raw.trim();
        for (DateTimeFormatter dtf : SUPPORTED_DATE_FORMATS) {
            try {
                return LocalDate.parse(trimmed, dtf);
            } catch (DateTimeParseException ignored) {
            }
        }

        addError(errors, sheetName, rowNum, fieldName, trimmed,
                "Formato de fecha inválido. Use DD/MM/AAAA o AAAA-MM-DD.");
        return null;
    }

    private String matchDocenteEstado(String raw) {
        for (String estado : UsuarioImportSchema.ESTADOS_DOCENTE) {
            if (estado.equalsIgnoreCase(raw)) {
                return estado;
            }
        }
        return null;
    }

    private Unidad resolveUnidad(String raw, Map<String, Unidad> byNormalizedName, Map<Integer, Unidad> byId) {
        String trimmed = raw.trim();
        if (trimmed.matches("^\\d+$")) {
            try {
                Unidad foundById = byId.get(Integer.parseInt(trimmed));
                if (foundById != null) {
                    return foundById;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return byNormalizedName.get(UsuarioImportSchema.normalizeKey(trimmed));
    }

    private List<String> parseTelefonos(String sheetName, int rowNum, String raw, List<UsuarioImportErrorDTO> errors) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        String[] parts = raw.split("[,;]");
        for (String part : parts) {
            String tel = part.trim();
            if (tel.isEmpty()) {
                continue;
            }
            if (tel.length() > 20) {
                addError(errors, sheetName, rowNum, "Teléfonos", tel,
                        "Cada teléfono no puede superar los 20 caracteres.");
            } else {
                cleaned.add(tel);
            }
        }
        return new ArrayList<>(cleaned);
    }

    private String readCell(Row row, Integer colIndex, FormulaEvaluator evaluator, DataFormatter formatter) {
        if (row == null || colIndex == null) {
            return null;
        }
        return readCellAsString(row.getCell(colIndex), evaluator, formatter);
    }

    private String readCellAsString(Cell cell, FormulaEvaluator evaluator, DataFormatter formatter) {
        if (cell == null) {
            return null;
        }
        String value = evaluator != null
                ? formatter.formatCellValue(cell, evaluator)
                : formatter.formatCellValue(cell);
        return value != null ? value.trim() : null;
    }

    private String readNumericSafeString(Cell cell, FormulaEvaluator evaluator, DataFormatter formatter) {
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA && evaluator != null) {
            type = evaluator.evaluateFormulaCell(cell);
        }
        if (type == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            BigDecimal bd = BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros();
            return bd.toPlainString();
        }
        return readCellAsString(cell, evaluator, formatter);
    }

    private void addError(List<UsuarioImportErrorDTO> errors, String hoja, int fila, String campo, String valor,
            String mensaje) {
        errors.add(UsuarioImportErrorDTO.builder()
                .hoja(hoja)
                .fila(fila)
                .campo(campo)
                .valor(valor != null ? valor : "")
                .mensaje(mensaje)
                .build());
    }
}
