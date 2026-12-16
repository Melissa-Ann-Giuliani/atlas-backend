package com.atlas.atlas_backend.notification;

public enum CampoDocente {
    NOMBRE("Nombre"),
    APELLIDO("Apellido"),
    TIPO_DNI("Tipo de DNI"),
    DNI("DNI"),
    CUIL("CUIL"),
    LEGAJO("Legajo"),
    EMAIL_INSTITUCIONAL("Email Institucional"),
    CORREO("Correo Personal"),
    FECHA_INGRESO("Fecha de Ingreso"),
    DOMICILIO("Domicilio"),
    ANTIG_PREVIA("Antigüedad Previa"),
    TELEFONOS("Teléfonos"),
    ESTADO("Estado"),
    DESIGNACION("Designación"),
    CARGO("Cargo"),
    FUNCION("Función"),
    LICENCIA("Licencia"),
    DOCUMENTACION("Documentación Adjunta");

    private final String etiqueta;

    CampoDocente(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
