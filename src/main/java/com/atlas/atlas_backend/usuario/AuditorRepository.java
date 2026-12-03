package com.atlas.atlas_backend.usuario;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditorRepository extends JpaRepository<Auditor, Integer> {

    @Query("SELECT aud.id, aud.cargoNombre FROM Auditor aud WHERE aud.id IN :ids")
    List<Object[]> findCargoNombresByIds(@Param("ids") List<Integer> ids);
}
