package com.atlas.atlas_backend.licencia;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RechazarLicenciaRequest {

    @Size(max = 500, message = "El motivo de rechazo no puede superar los 500 caracteres.")
    private String motivoRechazo;
}
