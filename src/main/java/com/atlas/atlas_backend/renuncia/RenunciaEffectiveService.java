package com.atlas.atlas_backend.renuncia;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class RenunciaEffectiveService {

    private static final Logger log = LoggerFactory.getLogger(RenunciaEffectiveService.class);

    private final RenunciaRepository renunciaRepository;
    private final RenunciaService renunciaService;

    @Value("${atlas.renuncias.sync-on-startup:true}")
    private boolean syncOnStartup;

    public RenunciaEffectiveService(
            RenunciaRepository renunciaRepository,
            RenunciaService renunciaService) {
        this.renunciaRepository = renunciaRepository;
        this.renunciaService = renunciaService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void onApplicationReady() {
        if (!syncOnStartup) {
            return;
        }
        int processed = procesarRenunciasEfectivas(LocalDate.now());
        if (processed > 0) {
            log.info("Startup renuncia sync transitioned {} scheduled renuncia(s) to EFECTIVA", processed);
        }
    }

    @Scheduled(cron = "${atlas.renuncias.effective-cron:0 10 0 * * *}")
    @Transactional
    public int procesarRenunciasEfectivas() {
        return procesarRenunciasEfectivas(LocalDate.now());
    }

    @Transactional
    public int procesarRenunciasEfectivas(LocalDate today) {
        if (today == null) {
            return 0;
        }
        List<Renuncia> pendientes = renunciaRepository
                .findByEstadoIgnoreCaseAndFechaEfectivaLessThanEqual(Renuncia.ESTADO_RESUELTA, today);
        if (pendientes == null || pendientes.isEmpty()) {
            return 0;
        }

        int processed = 0;
        for (Renuncia renuncia : pendientes) {
            if (renuncia == null) {
                continue;
            }
            renuncia.setEstado(Renuncia.ESTADO_EFECTIVA);
            renunciaRepository.save(renuncia);
            renunciaService.aplicarEfectosRenuncia(renuncia);
            processed++;
        }
        return processed;
    }
}
