package com.atlas.atlas_backend.usuario;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UsuarioHistorialDTO {
    private Integer id;
    private String apellido;
    private String nombre;
    private String apellidoYNombre;
    private String estado;
    private LocalDate fechaCreacion;
    private String rol;
    private String cargo;
    private LocalDateTime ultimoAcceso;
    private String unidad;
}
