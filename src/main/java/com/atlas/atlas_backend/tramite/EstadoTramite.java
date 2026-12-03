package com.atlas.atlas_backend.tramite;

public enum EstadoTramite {
    REGISTRADO("Registrado"),
    VIGENTE("Vigente"),
    FINALIZADO("Finalizado"),
    ANULADO("Anulado");

    private final String label;

    EstadoTramite(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
