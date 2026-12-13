package com.atlas.atlas_backend.licencia;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface LicenciaRepository extends JpaRepository<Licencia, Integer> {
    @EntityGraph(attributePaths = "designacion")
    List<Licencia> findByDesignacionDesignacionIdIn(List<Integer> designacionIds);

    @Query("""
        SELECT CASE WHEN COUNT(l) > 0 THEN true ELSE false END
        FROM Licencia l
        JOIN l.designacion des
        WHERE des.usuarioId = :docenteId
          AND (
              UPPER(l.estado) = 'PENDIENTE'
              OR (
                  (UPPER(l.estado) = 'APROBADA' OR LOWER(des.designacionEstadoActual) = 'licencia')
                  AND (l.estado IS NULL OR UPPER(l.estado) NOT IN ('RECHAZADA', 'FINALIZADA'))
                  AND CURRENT_DATE >= l.fechaInicio
                  AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR CURRENT_DATE <= COALESCE(l.fechaFin, l.fechaFinEstim))
              )
          )
    """)
    boolean existsActiveOrPendingByDocenteId(@Param("docenteId") Integer docenteId);

    @Query("""
        SELECT l.id AS id,
               l.nroResolucion AS nroResolucion,
               m.id AS motivoId,
               m.nombre AS motivoNombre,
               CONCAT(doc.apellido, ', ', doc.nombre) AS docenteNombreCompleto,
               l.fechaInicio AS fechaInicio,
               COALESCE(l.fechaFin, l.fechaFinEstim) AS fechaFin,
               l.cantidadDias AS diasUsados,
               'Activa' AS estado,
               doc.id AS docenteId
        FROM Licencia l
        JOIN l.motivo m
        JOIN l.designacion des
        JOIN Docente doc ON doc.id = des.usuarioId
        WHERE LOWER(des.designacionEstadoActual) = 'licencia'
          AND (l.estado IS NULL OR UPPER(l.estado) = 'APROBADA')
          AND LOWER(doc.estado) IN ('activo', 'licencia')
          AND CURRENT_DATE >= l.fechaInicio
          AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR CURRENT_DATE <= COALESCE(l.fechaFin, l.fechaFinEstim))
          AND (:motivoId IS NULL OR m.id = :motivoId)
          AND (:fechaDesde IS NULL OR l.fechaInicio >= :fechaDesde)
          AND (:fechaHasta IS NULL OR COALESCE(l.fechaFin, l.fechaFinEstim) <= :fechaHasta)
          AND (:searchTerm IS NULL OR :searchTerm = ''
               OR LOWER(l.nroResolucion) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(doc.nombre) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(doc.apellido) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(CONCAT(doc.apellido, ', ', doc.nombre)) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(m.nombre) LIKE LOWER(CONCAT('%', :searchTerm, '%')))
          AND EXISTS (
              SELECT 1 FROM Cargo c
              WHERE c.designacion.designacionId = des.designacionId
                AND (:unidadId IS NULL OR c.unidad.unidadId = :unidadId)
          )
    """)
    Page<LicenciaListDTO> findActiveLicencias(
            @Param("unidadId") Integer unidadId,
            @Param("searchTerm") String searchTerm,
            @Param("motivoId") Integer motivoId,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta,
            Pageable pageable);

    @Query("""
        SELECT l.id AS id,
               l.nroResolucion AS nroResolucion,
               doc.id AS docenteId,
               doc.legajo AS docenteLegajo,
               CONCAT(doc.apellido, ', ', doc.nombre) AS docenteNombreCompleto,
               (SELECT MIN(c2.unidad.unidadNombre) FROM Cargo c2 WHERE c2.designacion.designacionId = des.designacionId) AS unidadNombre,
               m.id AS motivoId,
               m.nombre AS motivoNombre,
               l.fechaInicio AS fechaInicio,
               l.fechaFinEstim AS fechaFinEstim,
               l.fechaFin AS fechaFin,
               l.cantidadDias AS cantidadDias,
               l.estado AS estado,
               CASE WHEN EXISTS (
                   SELECT 1 FROM Archivo a
                   WHERE a.tipoTramite = 'LICENCIA'
                     AND a.tramiteId = l.id
               ) THEN true ELSE false END AS tieneAdjuntos
        FROM Licencia l
        JOIN l.motivo m
        JOIN l.designacion des
        JOIN Docente doc ON doc.id = des.usuarioId
        WHERE (:estado IS NULL OR UPPER(l.estado) = UPPER(:estado))
          AND (:motivoId IS NULL OR m.id = :motivoId)
          AND (:fechaDesde IS NULL OR l.fechaInicio >= :fechaDesde)
          AND (:fechaHasta IS NULL OR COALESCE(l.fechaFin, l.fechaFinEstim) <= :fechaHasta)
          AND (:searchTerm IS NULL OR :searchTerm = ''
               OR LOWER(COALESCE(l.nroResolucion, '')) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(doc.nombre) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(doc.apellido) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR LOWER(CONCAT(doc.apellido, ', ', doc.nombre)) LIKE LOWER(CONCAT('%', :searchTerm, '%'))
               OR CAST(doc.legajo AS string) LIKE CONCAT('%', :searchTerm, '%')
               OR LOWER(m.nombre) LIKE LOWER(CONCAT('%', :searchTerm, '%')))
          AND (:unidadId IS NULL OR EXISTS (
              SELECT 1 FROM Cargo c
              WHERE c.designacion.designacionId = des.designacionId
                AND c.unidad.unidadId = :unidadId
          ))
        ORDER BY l.id DESC
    """)
    Page<LicenciaSolicitudListDTO> findSolicitudesLicencia(
            @Param("unidadId") Integer unidadId,
            @Param("estado") String estado,
            @Param("searchTerm") String searchTerm,
            @Param("motivoId") Integer motivoId,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta,
            Pageable pageable);

    @Query("""
        SELECT CASE WHEN COUNT(l) > 0 THEN true ELSE false END
        FROM Licencia l
        WHERE l.designacion.designacionId = :designacionId
          AND l.id <> :excludeLicenciaId
          AND UPPER(l.estado) = 'APROBADA'
          AND l.fechaInicio <= :fechaFin
          AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR COALESCE(l.fechaFin, l.fechaFinEstim) >= :fechaInicio)
    """)
    boolean existsOverlappingApprovedByDesignacion(
            @Param("designacionId") Integer designacionId,
            @Param("excludeLicenciaId") Integer excludeLicenciaId,
            @Param("fechaInicio") LocalDate fechaInicio,
            @Param("fechaFin") LocalDate fechaFin);

    @EntityGraph(attributePaths = "designacion")
    @Query("""
        SELECT l
        FROM Licencia l
        JOIN l.designacion des
        WHERE UPPER(l.estado) = 'APROBADA'
          AND LOWER(des.designacionEstadoActual) = 'activo'
          AND l.fechaInicio <= :today
          AND (COALESCE(l.fechaFin, l.fechaFinEstim) IS NULL OR COALESCE(l.fechaFin, l.fechaFinEstim) >= :today)
    """)
    List<Licencia> findScheduledApprovedToActivate(@Param("today") LocalDate today);

    @Query("""
        SELECT l
        FROM Licencia l
        JOIN FETCH l.designacion des
        JOIN FETCH l.motivo m
        WHERE des.usuarioId IN :docenteIds
          AND UPPER(l.estado) = 'APROBADA'
    """)
    List<Licencia> findApprovedByDocenteIds(@Param("docenteIds") Collection<Integer> docenteIds);
}
