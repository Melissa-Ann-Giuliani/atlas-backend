package com.atlas.atlas_backend.usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    Optional<Usuario> findByUsername(String username);

    Optional<Usuario> findByUsernameAndCorreo(String username, String correo);

    boolean existsByCorreo(String correo);

    boolean existsByCorreoAndIdNot(String correo, Integer id);

    @org.springframework.data.jpa.repository.Query("SELECT LOWER(u.username) FROM Usuario u WHERE LOWER(u.username) IN :usernames")
    java.util.Set<String> findExistingUsernamesLower(
            @org.springframework.data.repository.query.Param("usernames") java.util.Collection<String> usernames);

    @org.springframework.data.jpa.repository.Query("SELECT LOWER(u.correo) FROM Usuario u WHERE u.correo IS NOT NULL AND LOWER(u.correo) IN :correos")
    java.util.Set<String> findExistingCorreosLower(
            @org.springframework.data.repository.query.Param("correos") java.util.Collection<String> correos);

    @org.springframework.data.jpa.repository.Query("""
        SELECT u FROM Usuario u
        JOIN u.rol r
        WHERE (:rol IS NULL OR UPPER(r.nombre) = UPPER(:rol)
               OR (:rol = 'ADMIN_GLOBAL' AND (UPPER(r.nombre) = 'ADMIN_GLOBAL' OR UPPER(r.nombre) = 'ADMINISTRADOR GLOBAL' OR UPPER(r.nombre) = 'ADMINISTRADOR_GLOBAL'))
               OR (:rol = 'ADMIN_UNIDAD' AND (UPPER(r.nombre) = 'ADMIN_UNIDAD' OR UPPER(r.nombre) = 'ADMINISTRADOR DE UNIDAD' OR UPPER(r.nombre) = 'ADMINISTRADOR_DE_UNIDAD'))
               OR (:rol = 'AUDITOR' AND (UPPER(r.nombre) = 'AUDITOR'))
               OR (:rol = 'DOCENTE' AND (UPPER(r.nombre) = 'DOCENTE' OR EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id))))
          AND (CAST(:search AS string) IS NULL OR (
               LOWER(u.nombre) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
               OR LOWER(u.apellido) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
               OR LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
               OR LOWER(u.correo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
          ))
    """)
    org.springframework.data.domain.Page<Usuario> searchUsuarios(
            @org.springframework.data.repository.query.Param("search") String search,
            @org.springframework.data.repository.query.Param("rol") String rol,
            org.springframework.data.domain.Pageable pageable
    );

    @org.springframework.data.jpa.repository.Query(
        value = """
            SELECT u FROM Usuario u
            JOIN u.rol r
            WHERE (CAST(:rol AS string) IS NULL OR UPPER(r.nombre) = UPPER(CAST(:rol AS string))
                   OR (CAST(:rol AS string) = 'ADMIN_GLOBAL' AND (UPPER(r.nombre) = 'ADMIN_GLOBAL' OR UPPER(r.nombre) = 'ADMINISTRADOR GLOBAL' OR UPPER(r.nombre) = 'ADMINISTRADOR_GLOBAL'))
                   OR (CAST(:rol AS string) = 'ADMIN_UNIDAD' AND (UPPER(r.nombre) = 'ADMIN_UNIDAD' OR UPPER(r.nombre) = 'ADMINISTRADOR DE UNIDAD' OR UPPER(r.nombre) = 'ADMINISTRADOR_DE_UNIDAD' OR UPPER(r.nombre) = 'ADMIN DE UNIDAD' OR UPPER(r.nombre) = 'ADMIN_DE_UNIDAD'))
                   OR (CAST(:rol AS string) = 'AUDITOR' AND UPPER(r.nombre) = 'AUDITOR')
                   OR (CAST(:rol AS string) = 'DOCENTE' AND (UPPER(r.nombre) = 'DOCENTE' OR EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id))))
              AND (CAST(:search AS string) IS NULL OR (
                   LOWER(u.nombre) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(u.apellido) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(CONCAT(u.apellido, ', ', u.nombre)) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(u.correo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
              ))
              AND (CAST(:unidadId AS integer) IS NULL
                   OR EXISTS (
                       SELECT 1 FROM AdminUnidad au
                       WHERE au.id = u.id AND au.unidad.unidadId = CAST(:unidadId AS integer)
                   )
                   OR EXISTS (
                       SELECT 1 FROM Docente doc, com.atlas.atlas_backend.designacion.Designacion des, com.atlas.atlas_backend.cargo.Cargo c
                       WHERE doc.id = u.id
                         AND des.usuarioId = doc.id
                         AND c.designacion = des
                         AND c.unidad.unidadId = CAST(:unidadId AS integer)
                   ))
              AND (CAST(:estado AS string) IS NULL
                   OR (CAST(:estado AS string) = 'Dado de baja' AND u.activo = false)
                   OR (CAST(:estado AS string) = 'De licencia' AND u.activo = true AND (
                       EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id AND LOWER(doc.estado) = 'licencia')
                       OR EXISTS (
                           SELECT 1 FROM Docente doc, com.atlas.atlas_backend.designacion.Designacion des, com.atlas.atlas_backend.licencia.Licencia l
                           WHERE doc.id = u.id
                             AND des.usuarioId = doc.id
                             AND l.designacion = des
                             AND LOWER(des.designacionEstadoActual) = 'licencia'
                             AND :today >= l.fechaInicio
                             AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR :today <= COALESCE(l.fechaFin, l.fechaFinEstim))
                       )
                   ))
                   OR (CAST(:estado AS string) = 'Activo' AND u.activo = true AND NOT (
                       EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id AND LOWER(doc.estado) = 'licencia')
                       OR EXISTS (
                           SELECT 1 FROM Docente doc, com.atlas.atlas_backend.designacion.Designacion des, com.atlas.atlas_backend.licencia.Licencia l
                           WHERE doc.id = u.id
                             AND des.usuarioId = doc.id
                             AND l.designacion = des
                             AND LOWER(des.designacionEstadoActual) = 'licencia'
                             AND :today >= l.fechaInicio
                             AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR :today <= COALESCE(l.fechaFin, l.fechaFinEstim))
                       )
                   )))
            ORDER BY u.fechaCreacion DESC NULLS LAST, u.id DESC
        """,
        countQuery = """
            SELECT COUNT(u) FROM Usuario u
            JOIN u.rol r
            WHERE (CAST(:rol AS string) IS NULL OR UPPER(r.nombre) = UPPER(CAST(:rol AS string))
                   OR (CAST(:rol AS string) = 'ADMIN_GLOBAL' AND (UPPER(r.nombre) = 'ADMIN_GLOBAL' OR UPPER(r.nombre) = 'ADMINISTRADOR GLOBAL' OR UPPER(r.nombre) = 'ADMINISTRADOR_GLOBAL'))
                   OR (CAST(:rol AS string) = 'ADMIN_UNIDAD' AND (UPPER(r.nombre) = 'ADMIN_UNIDAD' OR UPPER(r.nombre) = 'ADMINISTRADOR DE UNIDAD' OR UPPER(r.nombre) = 'ADMINISTRADOR_DE_UNIDAD' OR UPPER(r.nombre) = 'ADMIN DE UNIDAD' OR UPPER(r.nombre) = 'ADMIN_DE_UNIDAD'))
                   OR (CAST(:rol AS string) = 'AUDITOR' AND UPPER(r.nombre) = 'AUDITOR')
                   OR (CAST(:rol AS string) = 'DOCENTE' AND (UPPER(r.nombre) = 'DOCENTE' OR EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id))))
              AND (CAST(:search AS string) IS NULL OR (
                   LOWER(u.nombre) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(u.apellido) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(CONCAT(u.apellido, ', ', u.nombre)) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(u.username) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(u.correo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
              ))
              AND (CAST(:unidadId AS integer) IS NULL
                   OR EXISTS (
                       SELECT 1 FROM AdminUnidad au
                       WHERE au.id = u.id AND au.unidad.unidadId = CAST(:unidadId AS integer)
                   )
                   OR EXISTS (
                       SELECT 1 FROM Docente doc, com.atlas.atlas_backend.designacion.Designacion des, com.atlas.atlas_backend.cargo.Cargo c
                       WHERE doc.id = u.id
                         AND des.usuarioId = doc.id
                         AND c.designacion = des
                         AND c.unidad.unidadId = CAST(:unidadId AS integer)
                   ))
              AND (CAST(:estado AS string) IS NULL
                   OR (CAST(:estado AS string) = 'Dado de baja' AND u.activo = false)
                   OR (CAST(:estado AS string) = 'De licencia' AND u.activo = true AND (
                       EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id AND LOWER(doc.estado) = 'licencia')
                       OR EXISTS (
                           SELECT 1 FROM Docente doc, com.atlas.atlas_backend.designacion.Designacion des, com.atlas.atlas_backend.licencia.Licencia l
                           WHERE doc.id = u.id
                             AND des.usuarioId = doc.id
                             AND l.designacion = des
                             AND LOWER(des.designacionEstadoActual) = 'licencia'
                             AND :today >= l.fechaInicio
                             AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR :today <= COALESCE(l.fechaFin, l.fechaFinEstim))
                       )
                   ))
                   OR (CAST(:estado AS string) = 'Activo' AND u.activo = true AND NOT (
                       EXISTS (SELECT 1 FROM Docente doc WHERE doc.id = u.id AND LOWER(doc.estado) = 'licencia')
                       OR EXISTS (
                           SELECT 1 FROM Docente doc, com.atlas.atlas_backend.designacion.Designacion des, com.atlas.atlas_backend.licencia.Licencia l
                           WHERE doc.id = u.id
                             AND des.usuarioId = doc.id
                             AND l.designacion = des
                             AND LOWER(des.designacionEstadoActual) = 'licencia'
                             AND :today >= l.fechaInicio
                             AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR :today <= COALESCE(l.fechaFin, l.fechaFinEstim))
                       )
                   )))
        """
    )
    org.springframework.data.domain.Page<Usuario> findHistorialUsuarios(
            @org.springframework.data.repository.query.Param("search") String search,
            @org.springframework.data.repository.query.Param("rol") String rol,
            @org.springframework.data.repository.query.Param("estado") String estado,
            @org.springframework.data.repository.query.Param("unidadId") Integer unidadId,
            @org.springframework.data.repository.query.Param("today") java.time.LocalDate today,
            org.springframework.data.domain.Pageable pageable
    );
}

