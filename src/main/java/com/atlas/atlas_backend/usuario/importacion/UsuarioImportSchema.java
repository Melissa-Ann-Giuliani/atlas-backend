package com.atlas.atlas_backend.usuario.importacion;

import java.text.Normalizer;
import java.util.List;

public final class UsuarioImportSchema {

    private UsuarioImportSchema() {
    }

    public static final String SHEET_INSTRUCCIONES = "Instrucciones";
    public static final String SHEET_CATALOGOS = "_Catalogos";
    public static final String SHEET_DOCENTES = "Docentes";
    public static final String SHEET_ADMIN_UNIDAD = "Admin de Unidad";
    public static final String SHEET_ADMIN_GLOBAL = "Admin Global";
    public static final String SHEET_AUDITORES = "Auditores";

    public static final List<String> ESTADOS_DOCENTE = List.of("Inactivo", "Activo", "Licencia");

    public static final List<String> DOCENTE_HEADERS = List.of(
            "Username *",
            "Apellido *",
            "Nombre *",
            "Email Institucional *",
            "Tipo DNI",
            "DNI *",
            "CUIL *",
            "Legajo",
            "Fecha Ingreso *",
            "Domicilio",
            "Antigüedad Previa",
            "Estado",
            "Teléfonos");

    public static final List<String> ADMIN_UNIDAD_HEADERS = List.of(
            "Username *",
            "Apellido *",
            "Nombre *",
            "Correo *",
            "Cargo *",
            "Unidad *",
            "Teléfonos");

    public static final List<String> ADMIN_GLOBAL_HEADERS = List.of(
            "Username *",
            "Apellido *",
            "Nombre *",
            "Correo *",
            "Cargo *",
            "Teléfonos");

    public static final List<String> AUDITOR_HEADERS = List.of(
            "Username *",
            "Apellido *",
            "Nombre *",
            "Correo *",
            "Cargo *",
            "Teléfonos");

    public static String normalizeKey(String value) {
        if (value == null) {
            return "";
        }
        String withoutAsterisk = value.replace("*", " ");
        String normalized = Normalizer.normalize(withoutAsterisk, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return normalized.toLowerCase()
                .replaceAll("[_\\-]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
