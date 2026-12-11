package com.atlas.atlas_backend.tramite;

public enum TipoTramite {
    DESIGNACION("Designación"),
    REDESIGNACION("Redesignación"),
    LICENCIA("Licencia"),
    SOLICITUD_LICENCIA("Solicitud de Licencia"),
    SUBROGACION("Subrogación"),
    RENUNCIA("Renuncia"),
    MODIFICACION_DATOS("Modificación de Datos"),
    ALTA_DOCENTE("Alta de Docente"),
    BAJA_DOCENTE("Baja de Docente"),
    ASIGNACION_FUNCIONES("Asignación de Funciones");

    private final String label;

    TipoTramite(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
