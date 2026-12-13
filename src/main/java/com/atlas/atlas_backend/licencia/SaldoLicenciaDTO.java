package com.atlas.atlas_backend.licencia;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SaldoLicenciaDTO {
    private LocalDate periodoInicio;
    private LocalDate periodoFin;
    private String periodoEtiqueta;
    private Integer diasAsignadosTotales;
    private Integer diasUtilizadosTotales;
    private Integer diasRestantesTotales;
    private List<SaldoPorMotivoDTO> saldosPorMotivo;
}
