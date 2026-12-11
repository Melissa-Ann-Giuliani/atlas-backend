package com.atlas.atlas_backend.usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AdminUnidadRepository extends JpaRepository<AdminUnidad, Integer> {

    @Query("SELECT au.unidad.unidadId FROM AdminUnidad au WHERE au.id = :usuarioId")
    Optional<Integer> findUnidadIdByUsuarioId(@Param("usuarioId") Integer usuarioId);

    @Query("SELECT au.id, au.cargoNombre, u.unidadNombre FROM AdminUnidad au LEFT JOIN au.unidad u WHERE au.id IN :ids")
    List<Object[]> findHistorialInfoByIds(@Param("ids") List<Integer> ids);

    List<AdminUnidad> findByUnidadUnidadIdAndActivoTrue(Integer unidadId);
}
