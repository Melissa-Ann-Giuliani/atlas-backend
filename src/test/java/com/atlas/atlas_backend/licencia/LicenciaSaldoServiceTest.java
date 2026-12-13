package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.designacion.Designacion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class LicenciaSaldoServiceTest {

    @Mock
    private MotivoLicenciaRepository motivoLicenciaRepository;

    @Mock
    private LicenciaRepository licenciaRepository;

    @InjectMocks
    private LicenciaSaldoService licenciaSaldoService;

    private MotivoLicencia maternidad;
    private MotivoLicencia enfermedad;
    private MotivoLicencia estudio;
    private MotivoLicencia razonesParticulares;
    private List<MotivoLicencia> allMotivos;

    @BeforeEach
    void setUp() {
        maternidad = new MotivoLicencia();
        maternidad.setId(1);
        maternidad.setNombre("Maternidad");
        maternidad.setDiasCorresp(90);

        enfermedad = new MotivoLicencia();
        enfermedad.setId(2);
        enfermedad.setNombre("Enfermedad");
        enfermedad.setDiasCorresp(30);

        estudio = new MotivoLicencia();
        estudio.setId(3);
        estudio.setNombre("Estudio");
        estudio.setDiasCorresp(15);

        razonesParticulares = new MotivoLicencia();
        razonesParticulares.setId(4);
        razonesParticulares.setNombre("Razones Particulares");
        razonesParticulares.setDiasCorresp(6);

        allMotivos = List.of(maternidad, enfermedad, estudio, razonesParticulares);
    }

    private Licencia buildLicencia(Integer id, Integer docenteId, MotivoLicencia motivo,
                                   LocalDate inicio, LocalDate fin, LocalDate finEstim,
                                   Integer cantidadDias, String estado) {
        Designacion des = new Designacion();
        des.setDesignacionId(id * 10);
        des.setUsuarioId(docenteId);

        Licencia l = new Licencia();
        l.setId(id);
        l.setDesignacion(des);
        l.setMotivo(motivo);
        l.setFechaInicio(inicio);
        l.setFechaFin(fin);
        l.setFechaFinEstim(finEstim);
        l.setCantidadDias(cantidadDias);
        l.setEstado(estado);
        return l;
    }

    private SaldoPorMotivoDTO findMotivo(SaldoLicenciaDTO saldo, Integer motivoId) {
        return saldo.getSaldosPorMotivo().stream()
                .filter(m -> motivoId.equals(m.getMotivoId()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void calcularSaldoDocente_ReferenceInSecondHalfOfCycle_DeductsApprovedLeave() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        Licencia licEnfermedad = buildLicencia(
                1, 10, enfermedad,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 10), null, 10, "APROBADA");

        SaldoLicenciaDTO saldo = licenciaSaldoService.calcularSaldoDocente(
                List.of(licEnfermedad), LocalDate.of(2026, 6, 15));

        assertEquals(LocalDate.of(2026, 4, 1), saldo.getPeriodoInicio());
        assertEquals(LocalDate.of(2027, 3, 31), saldo.getPeriodoFin());
        assertEquals("2026/2027", saldo.getPeriodoEtiqueta());

        SaldoPorMotivoDTO enf = findMotivo(saldo, 2);
        assertEquals(30, enf.getDiasCorrespondientes());
        assertEquals(10, enf.getDiasUtilizados());
        assertEquals(20, enf.getDiasRestantes());

        assertEquals(0, findMotivo(saldo, 1).getDiasUtilizados());
        assertEquals(90, findMotivo(saldo, 1).getDiasRestantes());
        assertEquals(0, findMotivo(saldo, 3).getDiasUtilizados());
        assertEquals(15, findMotivo(saldo, 3).getDiasRestantes());
        assertEquals(0, findMotivo(saldo, 4).getDiasUtilizados());
        assertEquals(6, findMotivo(saldo, 4).getDiasRestantes());

        assertEquals(141, saldo.getDiasAsignadosTotales());
        assertEquals(10, saldo.getDiasUtilizadosTotales());
        assertEquals(131, saldo.getDiasRestantesTotales());
    }

    @Test
    void calcularSaldoDocente_NonApprovedStatesDoNotDeduct() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        Licencia pendiente = buildLicencia(
                1, 10, estudio,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 5), null, 5, "PENDIENTE");
        Licencia rechazada = buildLicencia(
                2, 10, estudio,
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 4), null, 4, "RECHAZADA");
        Licencia finalizada = buildLicencia(
                3, 10, estudio,
                LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 6), null, 6, "FINALIZADA");

        SaldoLicenciaDTO saldo = licenciaSaldoService.calcularSaldoDocente(
                List.of(pendiente, rechazada, finalizada), LocalDate.of(2026, 8, 1));

        SaldoPorMotivoDTO est = findMotivo(saldo, 3);
        assertEquals(0, est.getDiasUtilizados());
        assertEquals(15, est.getDiasRestantes());
        assertEquals(0, saldo.getDiasUtilizadosTotales());
    }

    @Test
    void calcularSaldoDocente_JanToMarCycleAndCrossPeriodProrating() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        // 2026-03-25..2026-04-05 -> 2026-04-01..2026-04-05 = 5 days inside 2026/2027
        Licencia crossesStart = buildLicencia(
                1, 10, enfermedad,
                LocalDate.of(2026, 3, 25), LocalDate.of(2026, 4, 5), null, 12, "APROBADA");
        // 2027-03-29..2027-04-03 -> 2027-03-29..2027-03-31 = 3 days inside 2026/2027
        Licencia crossesEnd = buildLicencia(
                2, 10, enfermedad,
                LocalDate.of(2027, 3, 29), LocalDate.of(2027, 4, 3), null, 6, "APROBADA");
        // Wholly outside cycle
        Licencia outside = buildLicencia(
                3, 10, enfermedad,
                LocalDate.of(2025, 6, 1), LocalDate.of(2025, 6, 10), null, 10, "APROBADA");

        SaldoLicenciaDTO saldo = licenciaSaldoService.calcularSaldoDocente(
                List.of(crossesStart, crossesEnd, outside), LocalDate.of(2027, 2, 10));

        assertEquals(LocalDate.of(2026, 4, 1), saldo.getPeriodoInicio());
        assertEquals(LocalDate.of(2027, 3, 31), saldo.getPeriodoFin());
        assertEquals("2026/2027", saldo.getPeriodoEtiqueta());

        SaldoPorMotivoDTO enf = findMotivo(saldo, 2);
        assertEquals(8, enf.getDiasUtilizados());
        assertEquals(22, enf.getDiasRestantes());
    }

    @Test
    void calcularSaldoDocente_ExceedingQuotaFloorsRemainingAtZero() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        // 183 inclusive days: 2026-05-01 to 2026-10-30
        Licencia longMaternity = buildLicencia(
                1, 10, maternidad,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 10, 30), null, 183, "APROBADA");

        SaldoLicenciaDTO saldo = licenciaSaldoService.calcularSaldoDocente(
                List.of(longMaternity), LocalDate.of(2026, 6, 15));

        SaldoPorMotivoDTO mat = findMotivo(saldo, 1);
        assertEquals(90, mat.getDiasCorrespondientes());
        assertEquals(183, mat.getDiasUtilizados());
        assertEquals(0, mat.getDiasRestantes());
        // Remaining totals sum per-motivo remaining: 0 + 30 + 15 + 6 = 51
        assertEquals(51, saldo.getDiasRestantesTotales());
    }

    @Test
    void calcularSaldoDocente_NoLeavesReturnsFullQuotas() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        SaldoLicenciaDTO saldo = licenciaSaldoService.calcularSaldoDocente(
                List.of(), LocalDate.of(2026, 6, 15));

        assertEquals(4, saldo.getSaldosPorMotivo().size());
        assertEquals(141, saldo.getDiasAsignadosTotales());
        assertEquals(0, saldo.getDiasUtilizadosTotales());
        assertEquals(141, saldo.getDiasRestantesTotales());
    }

    @Test
    void calcularDiasEnPeriodo_FallbackWhenEndDatesNullUsesCantidadDias() {
        Licencia lic = buildLicencia(
                1, 10, enfermedad,
                LocalDate.of(2026, 5, 1), null, null, 7, "APROBADA");

        int dias = licenciaSaldoService.calcularDiasEnPeriodo(
                lic, LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31));

        assertEquals(7, dias);
    }

    @Test
    void calcularSaldoDocente_HalfOpenFechaFinEstimMatchesCantidadDiasWithoutOffByOne() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        // Matches solicitarLicencia convention: fechaFinEstim = fechaInicio.plusDays(cantidadDias)
        // 2026-12-12 + 25 days = 2027-01-06 -> must count 25 days, leaving 5 remaining for Enfermedad (30)
        Licencia lic5 = buildLicencia(
                5, 10, enfermedad,
                LocalDate.of(2026, 12, 12), null, LocalDate.of(2027, 1, 6), 25, "APROBADA");

        SaldoLicenciaDTO saldo = licenciaSaldoService.calcularSaldoDocente(
                List.of(lic5), LocalDate.of(2026, 12, 13));

        SaldoPorMotivoDTO enf = findMotivo(saldo, 2);
        assertEquals(30, enf.getDiasCorrespondientes());
        assertEquals(25, enf.getDiasUtilizados());
        assertEquals(5, enf.getDiasRestantes());
    }

    @Test
    void calcularDiasRestantesLicencia_ActiveScheduledExpiredAndPendingStates() {
        LocalDate today = LocalDate.of(2026, 12, 13);

        // LIC-5/2026: 12/12/2026 -> 06/01/2027 (25 days): 2 elapsed + 23 remaining
        Licencia active25 = buildLicencia(
                5, 10, enfermedad,
                LocalDate.of(2026, 12, 12), null, LocalDate.of(2027, 1, 6), 25, "APROBADA");
        assertEquals(23, licenciaSaldoService.calcularDiasRestantesLicencia(active25, today));

        // LIC-MAT-103/2026: 07/12/2026 -> 06/01/2027 (30 days): 7 elapsed + 23 remaining
        Licencia active30 = buildLicencia(
                4, 11, estudio,
                LocalDate.of(2026, 12, 7), null, LocalDate.of(2027, 1, 6), 30, "APROBADA");
        assertEquals(23, licenciaSaldoService.calcularDiasRestantesLicencia(active30, today));

        // Future scheduled approved leave: all 5 days remain
        Licencia future = buildLicencia(
                6, 10, estudio,
                LocalDate.of(2026, 12, 20), null, LocalDate.of(2026, 12, 25), 5, "APROBADA");
        assertEquals(5, licenciaSaldoService.calcularDiasRestantesLicencia(future, today));

        // Expired approved leave: 0 remaining
        Licencia expired = buildLicencia(
                7, 10, estudio,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10), null, 10, "APROBADA");
        assertEquals(0, licenciaSaldoService.calcularDiasRestantesLicencia(expired, today));

        // Finalized leave: 0 remaining
        Licencia finalized = buildLicencia(
                8, 10, estudio,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 20), null, 20, "FINALIZADA");
        assertEquals(0, licenciaSaldoService.calcularDiasRestantesLicencia(finalized, today));

        // Pending / Rejected leaves: null
        Licencia pending = buildLicencia(
                9, 10, estudio,
                LocalDate.of(2026, 12, 20), null, LocalDate.of(2026, 12, 25), 5, "PENDIENTE");
        assertNull(licenciaSaldoService.calcularDiasRestantesLicencia(pending, today));
    }

    @Test
    void calcularSaldosPorDocentes_BatchFetchesOnceWithoutNPlusOne() {
        when(motivoLicenciaRepository.findAll()).thenReturn(allMotivos);

        Licencia doc10Lic = buildLicencia(
                1, 10, enfermedad,
                LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 10), null, 10, "APROBADA");
        Licencia doc20Lic = buildLicencia(
                2, 20, estudio,
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 5), null, 5, "APROBADA");

        when(licenciaRepository.findApprovedByDocenteIds(anyCollection()))
                .thenReturn(List.of(doc10Lic, doc20Lic));

        Map<Integer, SaldoLicenciaDTO> saldos = licenciaSaldoService.calcularSaldosPorDocentes(
                List.of(10, 20, 10), LocalDate.of(2026, 6, 15));

        assertEquals(2, saldos.size());
        assertEquals(20, licenciaSaldoService.resolveDiasRestantesMotivo(saldos.get(10), 2));
        assertEquals(10, licenciaSaldoService.resolveDiasRestantesMotivo(saldos.get(20), 3));
        assertEquals(30, licenciaSaldoService.resolveDiasRestantesMotivo(saldos.get(20), 2));

        verify(motivoLicenciaRepository, times(1)).findAll();
        verify(licenciaRepository, times(1)).findApprovedByDocenteIds(anyCollection());
    }
}
