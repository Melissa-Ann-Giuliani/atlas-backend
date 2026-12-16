package com.atlas.atlas_backend.notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertaCorreccionResponseDTO {

    private Integer id;
    private Integer docenteId;
    private String docenteNombreCompleto;
    private String campo;
    private String campoEtiqueta;
    private Integer referenciaId;
    private String valorActual;
    private String descripcion;
    private String estado;
    private LocalDateTime fechaCreacion;
    private UsuarioResumenDTO reportadoPor;
    private UsuarioResumenDTO resueltoPor;
    private LocalDateTime fechaResolucion;
    private Integer destinatariosNotificados;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsuarioResumenDTO {
        private Integer id;
        private String username;
        private String nombre;
        private String apellido;
        private String rol;
    }
}
