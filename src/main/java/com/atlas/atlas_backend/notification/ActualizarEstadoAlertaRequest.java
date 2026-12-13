package com.atlas.atlas_backend.notification;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActualizarEstadoAlertaRequest {

    @NotNull(message = "Debe indicar un estado válido (RESUELTA o DESCARTADA)")
    private EstadoAlertaCorreccion estado;
}
