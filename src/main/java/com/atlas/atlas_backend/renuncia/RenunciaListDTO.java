package com.atlas.atlas_backend.renuncia;

import lombok.Data;

import java.time.LocalDate;

@Data
public class RenunciaListDTO {
    private Integer renunciaId;
    private String nroResolucion;
    private String estado;
    private LocalDate fecha;
    private LocalDate fechaEfectiva;
    private Integer motivoId;
    private String motivoNombre;
    private Integer docenteId;
    private Integer docenteLegajo;
    private String docenteNombreCompleto;
    private Integer designacionId;
    private Integer unidadId;
    private String unidadNombre;
}
