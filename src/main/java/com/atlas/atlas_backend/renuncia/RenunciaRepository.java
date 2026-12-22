package com.atlas.atlas_backend.renuncia;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RenunciaRepository extends JpaRepository<Renuncia, Integer>, JpaSpecificationExecutor<Renuncia> {

    boolean existsByDesignacionDesignacionId(Integer designacionId);

    @EntityGraph(attributePaths = {"motivo", "designacion"})
    Optional<Renuncia> findWithDetailsById(Integer id);

    @EntityGraph(attributePaths = {"motivo", "designacion"})
    List<Renuncia> findByEstadoIgnoreCaseAndFechaEfectivaLessThanEqual(String estado, LocalDate fecha);

    @EntityGraph(attributePaths = {"motivo", "designacion"})
    @Query("""
        SELECT r
        FROM Renuncia r
        JOIN r.motivo m
        JOIN r.designacion des
        WHERE (:docenteId IS NULL OR des.usuarioId = :docenteId)
          AND (:motivoId IS NULL OR m.id = :motivoId)
          AND (:estado IS NULL OR UPPER(r.estado) = :estado)
          AND (CAST(:fechaDesde AS date) IS NULL OR r.fechaEfectiva >= :fechaDesde)
          AND (CAST(:fechaHasta AS date) IS NULL OR r.fechaEfectiva <= :fechaHasta)
          AND (:unidadId IS NULL
               OR EXISTS (
                   SELECT 1 FROM Cargo c
                   WHERE c.designacion.designacionId = des.designacionId
                     AND c.unidad.unidadId = :unidadId
               )
               OR EXISTS (
                   SELECT 1 FROM Tramite t
                   WHERE t.tipoTramite = com.atlas.atlas_backend.tramite.TipoTramite.RENUNCIA
                     AND t.entidadReferenciaId = r.id
                     AND t.unidad.unidadId = :unidadId
               ))
        ORDER BY r.fecha DESC, r.id DESC
    """)
    Page<Renuncia> findFiltered(
            @Param("docenteId") Integer docenteId,
            @Param("motivoId") Integer motivoId,
            @Param("unidadId") Integer unidadId,
            @Param("estado") String estado,
            @Param("fechaDesde") LocalDate fechaDesde,
            @Param("fechaHasta") LocalDate fechaHasta,
            Pageable pageable);
}
