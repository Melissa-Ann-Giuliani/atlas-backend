package com.atlas.atlas_backend.usuario.importacion;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsuarioImportResultDTO {
    private boolean exitoso;
    private boolean soloValidacion;
    private String mensaje;
    private int totalProcesados;
    private int totalCreados;
    @Builder.Default
    private Map<String, Integer> creadosPorRol = new LinkedHashMap<>();
    @Builder.Default
    private List<UsuarioImportErrorDTO> errores = new ArrayList<>();
    @Builder.Default
    private List<String> advertencias = new ArrayList<>();
}
