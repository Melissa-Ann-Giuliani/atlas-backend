package com.atlas.atlas_backend.renuncia;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class MotivoRenunciaService {
    private final MotivoRenunciaRepository repository;

    public MotivoRenunciaService(MotivoRenunciaRepository repository) {
        this.repository = repository;
    }

    public List<MotivoRenuncia> findAll() {
        return repository.findAll(Sort.by(Sort.Direction.ASC, "id"));
    }
}
