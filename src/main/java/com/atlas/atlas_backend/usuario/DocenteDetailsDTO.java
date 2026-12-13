package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.archivo.ArchivoAdjuntoDTO;
import com.atlas.atlas_backend.licencia.SaldoLicenciaDTO;
import lombok.Data;
import java.time.LocalDate;
import java.util.List;

@Data
public class DocenteDetailsDTO {
    private Integer legajo;
    private PersonalData datosPersonales;
    private List<DesignacionData> designacionesYCargos;
    private List<ActividadData> actividadesActuales;
    private List<LicenciaData> licenciasActuales;
    private SaldoLicenciaDTO saldoLicencia;
    private List<ArchivoAdjuntoDTO> documentacionAdjunta;

    @Data
    public static class PersonalData {
        private Integer usuarioId;
        private Integer legajo;
        private String username;
        private String correo;
        private String tipoDni;
        private Long dni;
        private Long cuil;
        private String domicilio;
        private Integer antigPrevia;
        private LocalDate fechaIngreso;
        private String emailInstitucional;
        private List<String> telefonos;
        private String nombre;
        private String apellido;
        private String estado;
        private String unidadNombre;
        private String tipoUnidadNombre;
    }

    @Data
    public static class DesignacionData {
        private Integer designacionId;
        private Integer legajo;
        private String nroResolucion;
        private LocalDate fechaInicio;
        private LocalDate fechaFin;
        private Integer cargoId;
        private Long nroCargo;
        private LocalDate fechaCreacion;
        private Integer horasOcupadas;
        private String categoria;
        private String dedicacion;
        private String caracter;
        private String estado;
        private String origen;
    }

    @Data
    public static class ActividadData {
        private Integer funcionId;
        private String funcionNombre;
        private Integer funcionHoras;
        private Integer cargoId;
        private Integer materiaId;
        private String materiaNombre;
        private Integer plan;
    }

    @Data
    public static class LicenciaData {
        private Integer id;
        private Integer designacionId;
        private String nroResolucion;
        private LocalDate fechaInicio;
        private LocalDate fechaFin;
        private String motivo;
        private Integer cantidadDias;
        private String estado;
        private String observaciones;
        private String motivoRechazo;
    }
}
