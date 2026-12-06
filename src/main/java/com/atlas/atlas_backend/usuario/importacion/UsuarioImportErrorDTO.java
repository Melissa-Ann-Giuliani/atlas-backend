package com.atlas.atlas_backend.usuario.importacion;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsuarioImportErrorDTO {
    private String hoja;
    private Integer fila;
    private String campo;
    private String valor;
    private String mensaje;
}
