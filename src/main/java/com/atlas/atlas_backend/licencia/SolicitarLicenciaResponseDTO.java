package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.archivo.ArchivoAdjuntoDTO;
import lombok.Data;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
public class SolicitarLicenciaResponseDTO {
    private Integer id;
    private String estado;
    private Integer designacionId;
    private String motivoNombre;
    private LocalDate fechaInicio;
    private LocalDate fechaFinEstim;
    private Integer cantidadDias;
    private String observaciones;
    private List<ArchivoAdjuntoDTO> archivos = new ArrayList<>();
    private String mensaje;
}
