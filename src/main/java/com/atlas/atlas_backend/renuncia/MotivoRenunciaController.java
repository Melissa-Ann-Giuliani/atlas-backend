package com.atlas.atlas_backend.renuncia;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/motivos-renuncia")
public class MotivoRenunciaController {

    private final MotivoRenunciaService motivoRenunciaService;

    public MotivoRenunciaController(MotivoRenunciaService motivoRenunciaService) {
        this.motivoRenunciaService = motivoRenunciaService;
    }

    @GetMapping
    public List<MotivoRenuncia> listarMotivos() {
        return motivoRenunciaService.findAll();
    }
}
