package com.atlas.atlas_backend.usuario.importacion;

import org.springframework.http.MediaType;

public enum ImportTemplateFormat {
    XLSX("xlsx", MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")),
    XLS("xls", MediaType.parseMediaType("application/vnd.ms-excel"));

    private final String extension;
    private final MediaType mediaType;

    ImportTemplateFormat(String extension, MediaType mediaType) {
        this.extension = extension;
        this.mediaType = mediaType;
    }

    public String getExtension() {
        return extension;
    }

    public MediaType getMediaType() {
        return mediaType;
    }

    public static ImportTemplateFormat fromString(String value) {
        if (value == null || value.isBlank()) {
            return XLSX;
        }
        String normalized = value.trim().toLowerCase();
        return switch (normalized) {
            case "xlsx" -> XLSX;
            case "xls" -> XLS;
            default -> throw new IllegalArgumentException(
                    "Formato de plantilla inválido: '" + value + "'. Formatos soportados: xlsx, xls.");
        };
    }
}
