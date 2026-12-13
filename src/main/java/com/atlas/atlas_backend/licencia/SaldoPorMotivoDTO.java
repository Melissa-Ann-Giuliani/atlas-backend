package com.atlas.atlas_backend.licencia;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaldoPorMotivoDTO {
    private Integer motivoId;
    private String motivoNombre;
    private Integer diasCorrespondientes;
    private Integer diasUtilizados;
    private Integer diasRestantes;
}
