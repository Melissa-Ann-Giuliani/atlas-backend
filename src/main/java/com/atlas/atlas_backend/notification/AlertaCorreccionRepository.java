package com.atlas.atlas_backend.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface AlertaCorreccionRepository
        extends JpaRepository<AlertaCorreccion, Integer>, JpaSpecificationExecutor<AlertaCorreccion> {

    boolean existsByDocenteIdAndCampoAndEstado(
            Integer docenteId,
            CampoDocente campo,
            EstadoAlertaCorreccion estado);
}
