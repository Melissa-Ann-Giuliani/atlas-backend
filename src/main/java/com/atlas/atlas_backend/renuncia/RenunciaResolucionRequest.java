package com.atlas.atlas_backend.renuncia;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class RenunciaResolucionRequest {

    @NotBlank(message = "El número de resolución es obligatorio.")
    @Size(max = 20, message = "El número de resolución no puede superar los 20 caracteres.")
    private String nroResolucion;

    private LocalDate fechaEfectiva;
}
