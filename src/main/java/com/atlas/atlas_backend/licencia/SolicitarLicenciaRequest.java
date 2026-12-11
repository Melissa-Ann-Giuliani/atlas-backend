package com.atlas.atlas_backend.licencia;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class SolicitarLicenciaRequest {

    @NotNull(message = "La designación es obligatoria.")
    private Integer designacionId;

    @NotNull(message = "El motivo de licencia es obligatorio.")
    private Integer motivoId;

    @NotNull(message = "La fecha de inicio es obligatoria.")
    private LocalDate fechaInicio;

    @NotNull(message = "La cantidad de días es obligatoria.")
    @Min(value = 1, message = "La cantidad de días debe ser al menos 1.")
    private Integer cantidadDias;

    @Size(max = 500, message = "Las observaciones no pueden superar los 500 caracteres.")
    private String observaciones;
}
