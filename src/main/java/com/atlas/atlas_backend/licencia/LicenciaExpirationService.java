package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.TramiteService;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class LicenciaExpirationService {

    private static final Logger log = LoggerFactory.getLogger(LicenciaExpirationService.class);

    @Autowired
    private DesignacionRepository designacionRepository;

    @Autowired
    private LicenciaRepository licenciaRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private CargoRepository cargoRepository;

    @Autowired(required = false)
    private TramiteService tramiteService;

    @Value("${atlas.licencias.sync-on-startup:true}")
    private boolean syncOnStartup;

    /**
     * Unified definition of an active Licencia on the given reference date:
     * - Associated designacion is currently in estado 'Licencia' (case-insensitive)
     * - fechaInicio <= today
     * - COALESCE(fechaFin, fechaFinEstim) is null OR today <= COALESCE(fechaFin, fechaFinEstim)
     */
    public static boolean isLicenciaActiva(Licencia licencia, LocalDate today) {
        if (licencia == null || today == null) {
            return false;
        }
        if (licencia.getEstado() != null
                && (licencia.getEstado().equalsIgnoreCase("PENDIENTE")
                || licencia.getEstado().equalsIgnoreCase("RECHAZADA")
                || licencia.getEstado().equalsIgnoreCase("FINALIZADA"))) {
            return false;
        }
        Designacion des = licencia.getDesignacion();
        if (des == null || des.getDesignacionEstadoActual() == null
                || !des.getDesignacionEstadoActual().equalsIgnoreCase("Licencia")) {
            return false;
        }
        if (licencia.getFechaInicio() == null || today.isBefore(licencia.getFechaInicio())) {
            return false;
        }
        LocalDate effectiveEnd = resolveEffectiveEndDate(licencia);
        return effectiveEnd == null || !today.isAfter(effectiveEnd);
    }

    public static boolean isLicenciaVencida(Licencia licencia, LocalDate today) {
        if (licencia == null || today == null) {
            return false;
        }
        if (licencia.getEstado() != null
                && (licencia.getEstado().equalsIgnoreCase("PENDIENTE")
                || licencia.getEstado().equalsIgnoreCase("RECHAZADA"))) {
            return false;
        }
        LocalDate effectiveEnd = resolveEffectiveEndDate(licencia);
        return effectiveEnd != null && effectiveEnd.isBefore(today);
    }

    public static LocalDate resolveEffectiveEndDate(Licencia licencia) {
        if (licencia == null) {
            return null;
        }
        return licencia.getFechaFin() != null ? licencia.getFechaFin() : licencia.getFechaFinEstim();
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void onApplicationReady() {
        if (!syncOnStartup) {
            return;
        }
        LocalDate today = LocalDate.now();
        int expired = sincronizarLicenciasVencidas(today);
        if (expired > 0) {
            log.info("Startup licencia sync transitioned {} expired designacion(es)/docente(s) back to Activo", expired);
        }
        int activated = activarLicenciasProgramadas(today);
        if (activated > 0) {
            log.info("Startup licencia sync activated {} scheduled approved licencia(s)", activated);
        }
    }

    @Scheduled(cron = "${atlas.licencias.expiration-cron:0 5 0 * * *}")
    @Transactional
    public int sincronizarLicenciasVencidas() {
        LocalDate today = LocalDate.now();
        int expired = sincronizarLicenciasVencidas(today);
        int activated = activarLicenciasProgramadas(today);
        return expired + activated;
    }

    @Transactional
    public int activarLicenciasProgramadas(LocalDate today) {
        if (today == null) {
            return 0;
        }
        List<Licencia> programadas = licenciaRepository.findScheduledApprovedToActivate(today);
        if (programadas == null || programadas.isEmpty()) {
            return 0;
        }

        int activatedCount = 0;
        Set<Integer> processedDesigIds = new HashSet<>();

        for (Licencia licencia : programadas) {
            Designacion des = licencia != null ? licencia.getDesignacion() : null;
            if (des == null || des.getDesignacionId() == null) {
                continue;
            }
            if (!processedDesigIds.add(des.getDesignacionId())) {
                continue;
            }
            if (des.getDesignacionEstadoActual() == null
                    || !des.getDesignacionEstadoActual().equalsIgnoreCase("Activo")) {
                continue;
            }

            des.setDesignacionEstadoActual("Licencia");
            designacionRepository.save(des);

            List<Cargo> cargos = cargoRepository.findByDesignacionDesignacionIdIn(List.of(des.getDesignacionId()));
            for (Cargo cargo : cargos) {
                if (cargo.getEstado() != null && cargo.getEstado().equalsIgnoreCase("Asignado")) {
                    cargo.setEstado("Licencia");
                    cargoRepository.save(cargo);
                }
            }

            Integer usuarioId = des.getUsuarioId();
            if (usuarioId != null) {
                Docente docente = docenteRepository.findById(usuarioId).orElse(null);
                if (docente != null && docente.getEstado() != null
                        && docente.getEstado().equalsIgnoreCase("Activo")) {
                    docente.setEstado("Licencia");
                    docenteRepository.save(docente);
                }
            }

            activatedCount++;
        }

        return activatedCount;
    }

    @Transactional
    public int sincronizarLicenciasVencidas(LocalDate today) {
        int transitionedCount = 0;

        List<Designacion> designacionesEnLicencia = designacionRepository
                .findByDesignacionEstadoActualIgnoreCase("Licencia");
        List<Integer> desigIds = designacionesEnLicencia.stream()
                .filter(d -> d != null && d.getDesignacionId() != null)
                .map(d -> d.getDesignacionId())
                .toList();

        Map<Integer, List<Licencia>> licenciasPorDesig = new HashMap<>();
        if (!desigIds.isEmpty()) {
            for (Licencia l : licenciaRepository.findByDesignacionDesignacionIdIn(desigIds)) {
                if (l.getDesignacion() != null && l.getDesignacion().getDesignacionId() != null) {
                    licenciasPorDesig
                            .computeIfAbsent(l.getDesignacion().getDesignacionId(), k -> new java.util.ArrayList<>())
                            .add(l);
                }
            }
        }

        Set<Integer> affectedDocenteIds = new HashSet<>();
        List<Integer> expiredDesigIds = new java.util.ArrayList<>();

        for (Designacion des : designacionesEnLicencia) {
            List<Licencia> licencias = licenciasPorDesig.getOrDefault(des.getDesignacionId(), List.of());
            boolean hasActive = licencias.stream().anyMatch(l -> isLicenciaActiva(l, today));
            boolean hasExpired = licencias.stream().anyMatch(l -> isLicenciaVencida(l, today));

            if (!hasActive && hasExpired) {
                des.setDesignacionEstadoActual("Activo");
                designacionRepository.save(des);
                expiredDesigIds.add(des.getDesignacionId());
                if (des.getUsuarioId() != null) {
                    affectedDocenteIds.add(des.getUsuarioId());
                }
                for (Licencia l : licencias) {
                    if (isLicenciaVencida(l, today)) {
                        if (l.getEstado() == null || l.getEstado().equalsIgnoreCase("APROBADA")) {
                            l.setEstado("FINALIZADA");
                            licenciaRepository.save(l);
                        }
                        if (tramiteService != null && l.getId() != null) {
                            tramiteService.actualizarEstado(
                                    TipoTramite.LICENCIA, l.getId(), EstadoTramite.FINALIZADO);
                        }
                    }
                }
                transitionedCount++;
            }
        }

        if (!expiredDesigIds.isEmpty()) {
            List<Cargo> cargos = cargoRepository.findByDesignacionDesignacionIdIn(expiredDesigIds);
            for (Cargo cargo : cargos) {
                if (cargo.getEstado() != null && cargo.getEstado().equalsIgnoreCase("Licencia")) {
                    cargo.setEstado("Asignado");
                    cargoRepository.save(cargo);
                }
            }
        }

        // Reconcile all docentes currently marked 'Licencia' (including those whose designacion was already updated)
        List<Docente> docentesEnLicencia = docenteRepository.findByEstadoIgnoreCase("Licencia");
        Set<Integer> docentesToCheck = docentesEnLicencia.stream()
                .filter(d -> d != null && d.getId() != null)
                .map(d -> d.getId())
                .collect(Collectors.toCollection(HashSet::new));
        docentesToCheck.addAll(affectedDocenteIds);

        for (Integer docenteId : docentesToCheck) {
            if (docenteId == null) {
                continue;
            }
            Docente docente = docenteRepository.findById(docenteId).orElse(null);
            if (docente == null || docente.getEstado() == null
                    || !docente.getEstado().equalsIgnoreCase("Licencia")) {
                continue;
            }

            List<Designacion> docDesigs = designacionRepository.findByUsuarioId(docenteId);
            List<Integer> docDesigIds = docDesigs.stream()
                    .filter(d -> d != null && d.getDesignacionId() != null)
                    .map(d -> d.getDesignacionId())
                    .toList();

            List<Licencia> allDocLicencias = docDesigIds.isEmpty()
                    ? List.of()
                    : licenciaRepository.findByDesignacionDesignacionIdIn(docDesigIds);

            boolean hasAnyActiveLicencia = allDocLicencias.stream().anyMatch(l -> isLicenciaActiva(l, today));
            boolean hasAnyExpiredLicencia = allDocLicencias.stream().anyMatch(l -> isLicenciaVencida(l, today));

            if (!hasAnyActiveLicencia && hasAnyExpiredLicencia) {
                docente.setEstado("Activo");
                docenteRepository.save(docente);
                transitionedCount++;
            }
        }

        return transitionedCount;
    }
}
