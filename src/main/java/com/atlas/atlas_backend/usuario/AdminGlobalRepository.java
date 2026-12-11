package com.atlas.atlas_backend.usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AdminGlobalRepository extends JpaRepository<AdminGlobal, Integer> {

    @Query("SELECT ag.id, ag.cargoNombre FROM AdminGlobal ag WHERE ag.id IN :ids")
    List<Object[]> findCargoNombresByIds(@Param("ids") List<Integer> ids);

    List<AdminGlobal> findByActivoTrue();
}
