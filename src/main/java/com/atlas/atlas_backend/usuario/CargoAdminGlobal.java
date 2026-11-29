package com.atlas.atlas_backend.usuario;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum CargoAdminGlobal {
    DIRECCION_DE_PERSONAL("Dirección de Personal"),
    DESPACHO("Despacho");

    private final String label;

    CargoAdminGlobal(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @JsonValue
    public String toJson() {
        return name();
    }

    @JsonCreator
    public static CargoAdminGlobal fromString(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.trim();
        for (CargoAdminGlobal c : values()) {
            if (c.name().equalsIgnoreCase(clean) || c.label.equalsIgnoreCase(clean)) {
                return c;
            }
        }
        String normalized = clean.toUpperCase()
                .replace("Ó", "O")
                .replace(" ", "_");
        for (CargoAdminGlobal c : values()) {
            if (c.name().equalsIgnoreCase(normalized)) {
                return c;
            }
        }
        throw new IllegalArgumentException("Cargo de Administrador Global inválido: " + value);
    }
}
