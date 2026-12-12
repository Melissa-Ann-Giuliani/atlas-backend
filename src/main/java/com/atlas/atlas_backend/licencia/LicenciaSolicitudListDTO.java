package com.atlas.atlas_backend.licencia;

import java.time.LocalDate;

public interface LicenciaSolicitudListDTO {
    Integer getId();
    String getNroResolucion();
    Integer getDocenteId();
    Integer getDocenteLegajo();
    String getDocenteNombreCompleto();
    String getUnidadNombre();
    Integer getMotivoId();
    String getMotivoNombre();
    LocalDate getFechaInicio();
    LocalDate getFechaFinEstim();
    LocalDate getFechaFin();
    Integer getCantidadDias();
    String getEstado();
    Boolean getTieneAdjuntos();
}
