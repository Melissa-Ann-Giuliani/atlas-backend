package com.atlas.atlas_backend.licencia;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class GestionLicenciaResponseDTO {
    private Integer id;
    private String estado;
    private String nroResolucion;
    private String aprobadoPorNombre;
    private LocalDateTime fechaEmision;
    private boolean estadoAplicadoInmediatamente;
    private LicenciaDetailDTO detalle;
    private String mensaje;
}
