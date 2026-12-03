package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.Usuario;
import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "tramites")
public class Tramite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "tramite_id")
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tramite_tipo", nullable = false, length = 40)
    private TipoTramite tipoTramite;

    @Column(name = "tramite_fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    @Enumerated(EnumType.STRING)
    @Column(name = "tramite_estado", nullable = false, length = 30)
    private EstadoTramite estado = EstadoTramite.REGISTRADO;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "docente_id", nullable = false)
    private Docente docente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidad_id")
    private Unidad unidad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_responsable_id", nullable = false)
    private Usuario usuarioResponsable;

    @Column(name = "entidad_referencia_id")
    private Integer entidadReferenciaId;

    @Column(name = "tramite_nro_resolucion", length = 30)
    private String nroResolucion;

    @Column(name = "tramite_descripcion", length = 255)
    private String descripcion;
}
