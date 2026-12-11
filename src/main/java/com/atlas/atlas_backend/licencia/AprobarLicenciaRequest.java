package com.atlas.atlas_backend.licencia;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AprobarLicenciaRequest {

    @Size(max = 20, message = "El número de resolución no puede superar los 20 caracteres.")
    private String nroResolucion;
}
