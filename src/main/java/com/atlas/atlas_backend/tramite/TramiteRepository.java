package com.atlas.atlas_backend.tramite;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TramiteRepository extends JpaRepository<Tramite, Integer>, JpaSpecificationExecutor<Tramite> {

    List<Tramite> findByTipoTramiteAndEntidadReferenciaId(TipoTramite tipoTramite, Integer entidadReferenciaId);
}
