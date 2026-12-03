package com.atlas.atlas_backend.tramite;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TramiteResponseDTO {

    private Integer id;
    private String tipoTramite;
    private LocalDateTime fechaHora;
    private String estado;
    private UsuarioResumenDTO usuarioResponsable;
    private Integer docenteId;
    private String docenteNombreCompleto;
    private Integer unidadId;
    private String nroResolucion;
    private String descripcion;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsuarioResumenDTO {
        private Integer id;
        private String username;
        private String nombre;
        private String apellido;
    }
}
