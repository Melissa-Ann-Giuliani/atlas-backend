package com.atlas.atlas_backend.licencia;

import java.time.LocalDate;

public interface LicenciaListDTO {
    Integer getId();
    String getNroResolucion();
    Integer getMotivoId();
    String getMotivoNombre();
    String getDocenteNombreCompleto();
    LocalDate getFechaInicio();
    LocalDate getFechaFin();
    Integer getDiasUsados();
    default Integer getDiasRestantes() {
        return null;
    }
    String getEstado();
    Integer getDocenteId();
}
