package com.atlas.atlas_backend.renuncia;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class RenunciaCreateRequest {

    @NotNull(message = "El docente es obligatorio.")
    private Integer docenteId;

    @NotNull(message = "La designación es obligatoria.")
    private Integer designacionId;

    @NotNull(message = "El motivo de renuncia es obligatorio.")
    private Integer motivoId;

    @NotNull(message = "La fecha efectiva de renuncia es obligatoria.")
    private LocalDate fechaEfectiva;

    @NotBlank(message = "El número de parte o resolución es obligatorio.")
    @Size(max = 20, message = "El número de parte o resolución no puede superar los 20 caracteres.")
    private String nroResolucion;

    private Boolean esParteNovedades = false;

    @Size(max = 500, message = "Las observaciones no pueden superar los 500 caracteres.")
    private String observaciones;
}
