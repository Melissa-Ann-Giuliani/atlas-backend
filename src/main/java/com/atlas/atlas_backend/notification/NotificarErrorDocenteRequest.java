package com.atlas.atlas_backend.notification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificarErrorDocenteRequest {

    @NotNull(message = "Debe seleccionar un campo válido existente del docente")
    private CampoDocente campo;

    @Size(max = 500, message = "La descripción no puede superar los 500 caracteres")
    private String descripcion;

    private Integer referenciaId;
}
