package com.atlas.atlas_backend.usuario;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "usuarios")
@Inheritance(strategy = InheritanceType.JOINED)
@Getter
@Setter
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "usuario_id")
    private Integer id;

    @Column(name = "usuario_username", nullable = false, length = 50)
    private String username;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Column(name = "usuario_contrasenia", nullable = false, length = 255)
    private String contrasenia;

    @Column(name = "usuario_correo", length = 50)
    private String correo;

    @Column(name = "usuario_apellido", nullable = false, length = 50)
    private String apellido;

    @Column(name = "usuario_nombre", nullable = false, length = 50)
    private String nombre;

    @Column(name = "usuario_activo", nullable = false)
    private Boolean activo;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "rol_id", nullable = false)
    private Rol rol;

    @Column(name = "usuario_debe_cambiar_contrasenia", nullable = false, columnDefinition = "boolean default false")
    private Boolean debeCambiarContrasenia = false;

    @Column(name = "usuario_fecha_reset")
    private java.time.LocalDateTime fechaReset;

    @Column(name = "usuario_token_version", nullable = false, columnDefinition = "integer default 0")
    private Integer tokenVersion = 0;

    @Column(name = "usuario_fecha_creacion")
    private java.time.LocalDate fechaCreacion;

    @Column(name = "usuario_ultimo_acceso")
    private java.time.LocalDateTime ultimoAcceso;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "telefonos_usuarios", joinColumns = @JoinColumn(name = "usuario_id"))
    @Column(name = "usuario_telefono", length = 20)
    private java.util.List<String> telefonosUsuario = new java.util.ArrayList<>();

    @PrePersist
    protected void onCreate() {
        if (this.fechaCreacion == null) {
            this.fechaCreacion = java.time.LocalDate.now();
        }
    }

    public void incrementTokenVersion() {
        this.tokenVersion = (this.tokenVersion == null ? 0 : this.tokenVersion) + 1;
    }
}
