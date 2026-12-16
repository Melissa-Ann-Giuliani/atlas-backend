package com.atlas.atlas_backend.licencia;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class LicenciaSaldoService {

    private static final String ESTADO_APROBADA = "APROBADA";

    @Autowired
    private MotivoLicenciaRepository motivoLicenciaRepository;

    @Autowired
    private LicenciaRepository licenciaRepository;

    /**
     * Resolves the current academic cycle [April 1 .. March 31 of next year] for the given reference date.
     */
    public LocalDate[] resolverCicloLectivo(LocalDate referenceDate) {
        LocalDate date = (referenceDate != null) ? referenceDate : LocalDate.now();
        int year = date.getYear();
        if (date.getMonthValue() >= 4) {
            return new LocalDate[]{
                    LocalDate.of(year, 4, 1),
                    LocalDate.of(year + 1, 3, 31)
            };
        }
        return new LocalDate[]{
                LocalDate.of(year - 1, 4, 1),
                LocalDate.of(year, 3, 31)
        };
    }

    /**
     * Computes inclusive days of a single leave falling within [periodoInicio, periodoFin].
     * Only leaves with estado == APROBADA (case-insensitive) deduct days.
     */
    public int calcularDiasEnPeriodo(Licencia licencia, LocalDate periodoInicio, LocalDate periodoFin) {
        if (licencia == null || periodoInicio == null || periodoFin == null) {
            return 0;
        }
        if (licencia.getEstado() == null || !ESTADO_APROBADA.equalsIgnoreCase(licencia.getEstado().trim())) {
            return 0;
        }

        LocalDate licStart = licencia.getFechaInicio();
        if (licStart == null) {
            return 0;
        }

        LocalDate licEnd = LicenciaExpirationService.resolveEffectiveEndDate(licencia);
        Integer cantidadDias = licencia.getCantidadDias();
        if (licEnd == null && cantidadDias != null && cantidadDias > 0) {
            licEnd = licStart.plusDays(cantidadDias - 1L);
        } else if (licEnd != null && cantidadDias != null && cantidadDias > 0
                && ChronoUnit.DAYS.between(licStart, licEnd) == cantidadDias) {
            // solicitarLicencia and seed data store fechaFinEstim = fechaInicio.plusDays(cantidadDias)
            // (half-open interval); convert to inclusive end date so a 25-day leave counts as 25 days, not 26.
            licEnd = licEnd.minusDays(1L);
        }
        if (licEnd == null || licEnd.isBefore(licStart)) {
            return 0;
        }

        if (licEnd.isBefore(periodoInicio) || licStart.isAfter(periodoFin)) {
            return 0;
        }

        LocalDate overlapStart = licStart.isBefore(periodoInicio) ? periodoInicio : licStart;
        LocalDate overlapEnd = licEnd.isAfter(periodoFin) ? periodoFin : licEnd;
        return (int) ChronoUnit.DAYS.between(overlapStart, overlapEnd) + 1;
    }

    /**
     * Computes the teacher's leave balance for the academic cycle containing referenceDate
     * using an already-loaded list of the teacher's leaves.
     */
    @Transactional(readOnly = true)
    public SaldoLicenciaDTO calcularSaldoDocente(List<Licencia> licencias, LocalDate referenceDate) {
        List<MotivoLicencia> motivos = loadOrderedMotivos();
        return buildSaldo(licencias, motivos, referenceDate);
    }

    /**
     * Computes the leave balance for a single teacher by ID, loading only their APROBADA leaves.
     */
    @Transactional(readOnly = true)
    public SaldoLicenciaDTO calcularSaldoDocenteById(Integer docenteId, LocalDate referenceDate) {
        List<MotivoLicencia> motivos = loadOrderedMotivos();
        List<Licencia> approved = (docenteId != null)
                ? licenciaRepository.findApprovedByDocenteIds(List.of(docenteId))
                : Collections.emptyList();
        return buildSaldo(approved, motivos, referenceDate);
    }

    /**
     * Batch-computes leave balances for multiple teachers using a single query for approved leaves
     * and a single query for leave reasons (no N+1 queries).
     */
    @Transactional(readOnly = true)
    public Map<Integer, SaldoLicenciaDTO> calcularSaldosPorDocentes(
            Collection<Integer> docenteIds,
            LocalDate referenceDate) {
        if (docenteIds == null || docenteIds.isEmpty()) {
            return Collections.emptyMap();
        }

        Set<Integer> distinctIds = new LinkedHashSet<>();
        for (Integer id : docenteIds) {
            if (id != null) {
                distinctIds.add(id);
            }
        }
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<MotivoLicencia> motivos = loadOrderedMotivos();
        List<Licencia> approved = licenciaRepository.findApprovedByDocenteIds(distinctIds);

        Map<Integer, List<Licencia>> licenciasByDocente = new HashMap<>();
        if (approved != null) {
            for (Licencia l : approved) {
                if (l != null && l.getDesignacion() != null && l.getDesignacion().getUsuarioId() != null) {
                    licenciasByDocente
                            .computeIfAbsent(l.getDesignacion().getUsuarioId(), k -> new ArrayList<>())
                            .add(l);
                }
            }
        }

        Map<Integer, SaldoLicenciaDTO> result = new LinkedHashMap<>();
        for (Integer docenteId : distinctIds) {
            List<Licencia> docLicencias = licenciasByDocente.getOrDefault(docenteId, Collections.emptyList());
            result.put(docenteId, buildSaldo(docLicencias, motivos, referenceDate));
        }
        return result;
    }

    /**
     * Extracts remaining days for a specific motivoId from a computed SaldoLicenciaDTO.
     */
    public Integer resolveDiasRestantesMotivo(SaldoLicenciaDTO saldo, Integer motivoId) {
        if (saldo == null || motivoId == null || saldo.getSaldosPorMotivo() == null) {
            return null;
        }
        for (SaldoPorMotivoDTO item : saldo.getSaldosPorMotivo()) {
            if (item != null && Objects.equals(item.getMotivoId(), motivoId)) {
                return item.getDiasRestantes();
            }
        }
        return null;
    }

    /**
     * Computes the remaining calendar days until an active/approved license ends relative to referenceDate.
     * Consistent with elapsed-days progress: on day k of an N-day leave, remaining = N - k (floor at 0).
     * Returns null for non-approved/non-finalized states (PENDIENTE, RECHAZADA) or when end date cannot be resolved.
     */
    public Integer calcularDiasRestantesLicencia(Licencia licencia, LocalDate referenceDate) {
        if (licencia == null) {
            return null;
        }
        String estado = licencia.getEstado() != null ? licencia.getEstado().trim() : null;
        if (estado != null && ("PENDIENTE".equalsIgnoreCase(estado) || "RECHAZADA".equalsIgnoreCase(estado))) {
            return null;
        }
        if (estado != null && "FINALIZADA".equalsIgnoreCase(estado)) {
            return 0;
        }
        LocalDate effectiveEnd = LicenciaExpirationService.resolveEffectiveEndDate(licencia);
        return calcularDiasRestantesLicencia(
                licencia.getFechaInicio(), effectiveEnd, licencia.getCantidadDias(), referenceDate);
    }

    /**
     * Computes the remaining calendar days until a license ends from its start, effective end, and duration.
     */
    public Integer calcularDiasRestantesLicencia(
            LocalDate fechaInicio,
            LocalDate fechaFinEfectiva,
            Integer cantidadDias,
            LocalDate referenceDate) {
        LocalDate today = (referenceDate != null) ? referenceDate : LocalDate.now();
        LocalDate inclusiveEnd = resolveInclusiveEndDate(fechaInicio, fechaFinEfectiva, cantidadDias);
        if (inclusiveEnd == null) {
            return null;
        }
        if (today.isAfter(inclusiveEnd)) {
            return 0;
        }
        if (fechaInicio != null && today.isBefore(fechaInicio)) {
            return (int) ChronoUnit.DAYS.between(fechaInicio, inclusiveEnd) + 1;
        }
        return (int) Math.max(0L, ChronoUnit.DAYS.between(today, inclusiveEnd));
    }

    private LocalDate resolveInclusiveEndDate(
            LocalDate licStart,
            LocalDate fechaFinEfectiva,
            Integer cantidadDias) {
        LocalDate licEnd = fechaFinEfectiva;
        if (licEnd == null && licStart != null && cantidadDias != null && cantidadDias > 0) {
            licEnd = licStart.plusDays(cantidadDias - 1L);
        } else if (licEnd != null && licStart != null && cantidadDias != null && cantidadDias > 0
                && ChronoUnit.DAYS.between(licStart, licEnd) == cantidadDias) {
            licEnd = licEnd.minusDays(1L);
        }
        if (licEnd == null || (licStart != null && licEnd.isBefore(licStart))) {
            return null;
        }
        return licEnd;
    }

    private List<MotivoLicencia> loadOrderedMotivos() {
        List<MotivoLicencia> motivos = motivoLicenciaRepository.findAll();
        if (motivos == null || motivos.isEmpty()) {
            return Collections.emptyList();
        }
        List<MotivoLicencia> sorted = new ArrayList<>(motivos);
        sorted.sort(Comparator.comparing(
                m -> m != null ? m.getId() : null,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return sorted;
    }

    private SaldoLicenciaDTO buildSaldo(
            List<Licencia> licencias,
            List<MotivoLicencia> motivos,
            LocalDate referenceDate) {
        LocalDate[] ciclo = resolverCicloLectivo(referenceDate);
        LocalDate periodoInicio = ciclo[0];
        LocalDate periodoFin = ciclo[1];
        String periodoEtiqueta = periodoInicio.getYear() + "/" + periodoFin.getYear();

        Map<Integer, Integer> usedByMotivo = new HashMap<>();
        if (licencias != null) {
            for (Licencia l : licencias) {
                if (l == null || l.getMotivo() == null || l.getMotivo().getId() == null) {
                    continue;
                }
                int diasEnPeriodo = calcularDiasEnPeriodo(l, periodoInicio, periodoFin);
                if (diasEnPeriodo > 0) {
                    Integer motivoId = l.getMotivo().getId();
                    Integer prev = usedByMotivo.get(motivoId);
                    usedByMotivo.put(motivoId, (prev != null ? prev : 0) + diasEnPeriodo);
                }
            }
        }

        List<SaldoPorMotivoDTO> saldosPorMotivo = new ArrayList<>();
        int diasAsignadosTotales = 0;
        int diasUtilizadosTotales = 0;
        int diasRestantesTotales = 0;

        for (MotivoLicencia motivo : motivos) {
            if (motivo == null) {
                continue;
            }
            int diasCorresp = motivo.getDiasCorresp() != null ? motivo.getDiasCorresp() : 0;
            int diasUtilizados = motivo.getId() != null ? usedByMotivo.getOrDefault(motivo.getId(), 0) : 0;
            int diasRestantes = Math.max(0, diasCorresp - diasUtilizados);

            saldosPorMotivo.add(new SaldoPorMotivoDTO(
                    motivo.getId(),
                    motivo.getNombre(),
                    diasCorresp,
                    diasUtilizados,
                    diasRestantes
            ));

            diasAsignadosTotales += diasCorresp;
            diasUtilizadosTotales += diasUtilizados;
            diasRestantesTotales += diasRestantes;
        }

        return new SaldoLicenciaDTO(
                periodoInicio,
                periodoFin,
                periodoEtiqueta,
                diasAsignadosTotales,
                diasUtilizadosTotales,
                diasRestantesTotales,
                saldosPorMotivo
        );
    }
}
