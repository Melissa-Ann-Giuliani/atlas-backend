package com.atlas.atlas_backend.renuncia;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class RenunciaDetailDTO {

    // Renuncia info
    private Integer renunciaId;
    private String nroResolucion;
    private String estado;
    private LocalDate fecha;
    private LocalDate fechaEfectiva;
    private String observaciones;

    // Motivo info
    private Integer motivoId;
    private String motivoNombre;

    // Docente info
    private Integer docenteId;
    private Integer docenteLegajo;
    private String docenteNombreCompleto;
    private Long docenteDni;
    private Long docenteCuil;
    private String docenteEmail;

    // Designacion & position info
    private Integer designacionId;
    private String designacionNroResolucion;
    private LocalDate designacionFechaInicio;
    private LocalDate designacionFechaFin;
    private String designacionEstado;
    private Integer unidadId;
    private String unidadNombre;
    private List<CargoVinculadoDTO> cargosDetalle;

    // Issuance metadata
    private String registradoPorNombre;
    private LocalDateTime fechaEmision;

    // Attached files
    private List<ArchivoAdjuntoDTO> documentacionAdjunta;

    @Data
    public static class CargoVinculadoDTO {
        private Integer id;
        private Long codigo;
        private String categoria;
        private String dedicacion;
        private String caracter;
        private String estado;
        private String unidadNombre;
    }

    @Data
    public static class ArchivoAdjuntoDTO {
        private Integer id;
        private String nombreOriginal;
        private String nombreEncriptado;
        private LocalDateTime fechaSubida;
        private Long tamano;
        private String tipoContenido;
    }
}
