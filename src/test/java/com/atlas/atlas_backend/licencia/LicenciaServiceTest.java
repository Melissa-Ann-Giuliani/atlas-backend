package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.archivo.Archivo;
import com.atlas.atlas_backend.archivo.ArchivoRepository;
import com.atlas.atlas_backend.archivo.ArchivoService;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.categoria.Categoria;
import com.atlas.atlas_backend.dedicacion.Dedicacion;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.notification.EmailService;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.TramiteService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("null")
public class LicenciaServiceTest {

    @Mock
    private LicenciaRepository licenciaRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private AdminUnidadRepository adminUnidadRepository;

    @Mock
    private AdminGlobalRepository adminGlobalRepository;

    @Mock
    private DocenteRepository docenteRepository;

    @Mock
    private DesignacionRepository designacionRepository;

    @Mock
    private MotivoLicenciaRepository motivoLicenciaRepository;

    @Mock
    private CargoRepository cargoRepository;

    @Mock
    private ArchivoRepository archivoRepository;

    @Mock
    private ArchivoService archivoService;

    @Mock
    private TramiteService tramiteService;

    @Mock
    private EmailService emailService;

    @InjectMocks
    private LicenciaService licenciaService;

    private Usuario adminGlobalUser;
    private Usuario adminUnidadUser;
    private AdminUnidad adminUnidad;
    private Unidad unidadMatematica;
    private Unidad unidadHistoria;
    private Licencia licencia;
    private Designacion designacion;
    private MotivoLicencia motivo;
    private Docente docente;
    private Cargo cargo;

    @BeforeEach
    void setUp() {
        Rol rolGlobal = new Rol();
        rolGlobal.setNombre("Administrador Global");

        adminGlobalUser = new Usuario();
        adminGlobalUser.setId(1);
        adminGlobalUser.setUsername("admin_global");
        adminGlobalUser.setRol(rolGlobal);

        Rol rolUnidad = new Rol();
        rolUnidad.setNombre("Administrador de Unidad");

        adminUnidadUser = new Usuario();
        adminUnidadUser.setId(2);
        adminUnidadUser.setUsername("admin_unidad");
        adminUnidadUser.setRol(rolUnidad);

        unidadMatematica = new Unidad();
        unidadMatematica.setUnidadId(10);
        unidadMatematica.setUnidadNombre("Departamento de Matemática");

        unidadHistoria = new Unidad();
        unidadHistoria.setUnidadId(20);
        unidadHistoria.setUnidadNombre("Departamento de Historia");

        adminUnidad = new AdminUnidad();
        adminUnidad.setId(2);
        adminUnidad.setUnidad(unidadMatematica);

        motivo = new MotivoLicencia();
        motivo.setId(1);
        motivo.setNombre("Maternidad / Paternidad");
        motivo.setDiasCorresp(90);

        designacion = new Designacion();
        designacion.setDesignacionId(100);
        designacion.setDesignacionNumeroResolucion("4500");
        designacion.setDesignacionFechaInicio(LocalDate.of(2026, 1, 1));
        designacion.setDesignacionFechaFin(LocalDate.of(2026, 12, 31));
        designacion.setDesignacionEstadoActual("Licencia");
        designacion.setUsuarioId(50);

        licencia = new Licencia();
        licencia.setId(1);
        licencia.setNroResolucion("RES-2026-100");
        licencia.setFechaInicio(LocalDate.of(2026, 5, 1));
        licencia.setFechaFin(LocalDate.of(2026, 7, 31));
        licencia.setCantidadDias(91);
        licencia.setMotivo(motivo);
        licencia.setDesignacion(designacion);

        docente = new Docente();
        docente.setId(50);
        docente.setNombre("Pablo");
        docente.setApellido("Gutierrez");
        docente.setDni(40111222L);
        docente.setCuil(20401112224L);
        docente.setEmailInstitucional("pablo.gutierrez@atlas.edu");

        Categoria cat = new Categoria();
        cat.setCategoriaNombre("Profesor Adjunto");

        Dedicacion ded = new Dedicacion();
        ded.setDedicacionNombre("Exclusiva");

        cargo = new Cargo();
        cargo.setId(200);
        cargo.setCodigo(7001L);
        cargo.setUnidad(unidadMatematica);
        cargo.setDesignacion(designacion);
        cargo.setCategoria(cat);
        cargo.setDedicacion(ded);
        cargo.setEstado("Licencia");
    }

    @Test
    void getActiveLicencias_GlobalAdmin_CanQueryAcrossAllUnits() throws Exception {
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));

        LicenciaListDTO dto = mock(LicenciaListDTO.class);

        Page<LicenciaListDTO> pageResult = new PageImpl<>(Objects.requireNonNull(List.of(dto)));
        when(licenciaRepository.findActiveLicencias(eq(null), any(), any(), any(), any(), any()))
                .thenReturn(pageResult);

        Pageable pageable = PageRequest.of(0, 10);
        Page<LicenciaListDTO> result = licenciaService.getActiveLicencias(
                "admin_global", null, null, null, null, null, pageable);

        assertNotNull(result);
        assertEquals(1, result.getTotalElements());
        verify(licenciaRepository).findActiveLicencias(isNull(), isNull(), isNull(), isNull(), isNull(), eq(pageable));
    }

    @Test
    void getActiveLicencias_UnitAdmin_RestrictedToOwnUnit() throws Exception {
        when(usuarioRepository.findByUsername("admin_unidad")).thenReturn(Optional.of(adminUnidadUser));
        when(adminUnidadRepository.findById(2)).thenReturn(Optional.of(adminUnidad));

        Page<LicenciaListDTO> pageResult = new PageImpl<>(Objects.requireNonNull(List.of()));
        when(licenciaRepository.findActiveLicencias(eq(10), any(), any(), any(), any(), any()))
                .thenReturn(pageResult);

        Pageable pageable = PageRequest.of(0, 10);
        Page<LicenciaListDTO> result = licenciaService.getActiveLicencias(
                "admin_unidad", "Gutierrez", 1, null, null, null, pageable);

        assertNotNull(result);
        verify(licenciaRepository).findActiveLicencias(eq(10), eq("Gutierrez"), eq(1), isNull(), isNull(), eq(pageable));
    }

    @Test
    void getLicenciaDetails_Success() throws Exception {
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));

        Archivo archivo = new Archivo();
        archivo.setArchivoId(10);
        archivo.setNombreOriginal("resolucion.pdf");
        archivo.setNombreEncriptado("enc_10.pdf");
        archivo.setFechaSubida(LocalDateTime.now());
        archivo.setTamano(1024L);
        archivo.setTipoContenido("application/pdf");

        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 1)).thenReturn(List.of(archivo));

        LicenciaDetailDTO detail = licenciaService.getLicenciaDetails(1, "admin_global");

        assertNotNull(detail);
        assertEquals(1, detail.getId());
        assertEquals("RES-2026-100", detail.getNroResolucion());
        assertEquals("Maternidad / Paternidad", detail.getMotivoNombre());
        assertEquals("Gutierrez, Pablo", detail.getDocenteNombreCompleto());
        assertEquals(40111222L, detail.getDocenteDni());
        assertEquals("Departamento de Matemática", detail.getUnidadNombre());
        assertEquals(1, detail.getCargosDetalle().size());
        assertEquals(1, detail.getDocumentacionAdjunta().size());
        assertEquals("resolucion.pdf", detail.getDocumentacionAdjunta().get(0).getNombreOriginal());
        assertEquals(50, detail.getDocenteId());
        assertEquals(200, detail.getCargoId());
        assertEquals(7001L, detail.getCargoCodigo());
    }

    @Test
    void getLicenciaDetails_UnitAdmin_ThrowsAccessDeniedForOtherUnit() throws Exception {
        when(usuarioRepository.findByUsername("admin_unidad")).thenReturn(Optional.of(adminUnidadUser));
        when(adminUnidadRepository.findById(2)).thenReturn(Optional.of(adminUnidad));
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));

        // The cargo is in Historia (unit 20), but user is in Matemática (unit 10)
        Cargo foreignCargo = new Cargo();
        foreignCargo.setId(300);
        foreignCargo.setUnidad(unidadHistoria);
        foreignCargo.setDesignacion(designacion);

        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(foreignCargo));

        assertThrows(AccessDeniedException.class, () ->
                licenciaService.getLicenciaDetails(1, "admin_unidad"));
    }

    @Test
    void getLicenciaDetails_NotFound_ThrowsNoSuchElementException() {
        when(licenciaRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () ->
                licenciaService.getLicenciaDetails(999, "admin_global"));
    }

    // --- RF-12: solicitarLicencia ---

    @Test
    void solicitarLicencia_WithoutAttachments_PersistsPendingAndNotifiesAdminUnidad() throws Exception {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion activeDesignacion = new Designacion();
        activeDesignacion.setDesignacionId(101);
        activeDesignacion.setUsuarioId(50);
        activeDesignacion.setDesignacionEstadoActual("Activo");

        MotivoLicencia motivo = new MotivoLicencia();
        motivo.setId(2);
        motivo.setNombre("Enfermedad");
        motivo.setDiasCorresp(30);

        Cargo cargoMat = new Cargo();
        cargoMat.setId(201);
        cargoMat.setUnidad(unidadMatematica);
        cargoMat.setDesignacion(activeDesignacion);

        adminUnidad.setCorreo("admin.mat@uni.edu");
        adminUnidad.setActivo(true);

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(2);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(5);
        req.setObservaciones("Reposo médico indicado.");

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(activeDesignacion));
        when(licenciaRepository.existsActiveOrPendingByDocenteId(50)).thenReturn(false);
        when(motivoLicenciaRepository.findById(2)).thenReturn(Optional.of(motivo));
        when(licenciaRepository.save(any(Licencia.class))).thenAnswer(inv -> {
            Licencia l = inv.getArgument(0);
            l.setId(77);
            return l;
        });
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(101))).thenReturn(List.of(cargoMat));
        when(adminUnidadRepository.findByUnidadUnidadIdAndActivoTrue(10)).thenReturn(List.of(adminUnidad));

        SolicitarLicenciaResponseDTO res = licenciaService.solicitarLicencia("pgutierrez", req, null);

        assertNotNull(res);
        assertEquals(77, res.getId());
        assertEquals("PENDIENTE", res.getEstado());
        assertEquals(101, res.getDesignacionId());
        assertEquals("Enfermedad", res.getMotivoNombre());
        assertEquals(LocalDate.of(2026, 7, 1), res.getFechaInicio());
        assertEquals(LocalDate.of(2026, 7, 6), res.getFechaFinEstim());
        assertEquals(5, res.getCantidadDias());
        assertEquals("Reposo médico indicado.", res.getObservaciones());
        assertTrue(res.getArchivos().isEmpty());
        assertEquals(LicenciaService.MENSAJE_SOLICITUD_ENVIADA, res.getMensaje());

        ArgumentCaptor<Licencia> licCaptor = ArgumentCaptor.forClass(Licencia.class);
        verify(licenciaRepository).save(licCaptor.capture());
        assertNull(licCaptor.getValue().getNroResolucion());
        assertNull(licCaptor.getValue().getFechaFin());
        assertEquals("PENDIENTE", licCaptor.getValue().getEstado());
        assertEquals("Activo", activeDesignacion.getDesignacionEstadoActual());

        verify(tramiteService).registrarTramite(
                eq(TipoTramite.SOLICITUD_LICENCIA),
                eq(EstadoTramite.PENDIENTE),
                eq(docente),
                eq(unidadMatematica),
                eq(docenteUser),
                eq(77),
                isNull(),
                anyString());

        verify(emailService).sendSolicitudLicenciaNotification(
                eq("admin.mat@uni.edu"),
                eq("Gutierrez, Pablo"),
                eq("Enfermedad"),
                eq(LocalDate.of(2026, 7, 1)),
                eq(LocalDate.of(2026, 7, 6)),
                eq(5),
                eq("Departamento de Matemática"));
        verify(adminGlobalRepository, never()).findByActivoTrue();
    }

    @Test
    void solicitarLicencia_NoAdminUnidad_FallsBackToAdminGlobalAndSavesAttachments() throws Exception {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion activeDesignacion = new Designacion();
        activeDesignacion.setDesignacionId(101);
        activeDesignacion.setUsuarioId(50);
        activeDesignacion.setDesignacionEstadoActual("Activo");

        MotivoLicencia motivo = new MotivoLicencia();
        motivo.setId(3);
        motivo.setNombre("Estudio");
        motivo.setDiasCorresp(15);

        AdminGlobal adminGlobal = new AdminGlobal();
        adminGlobal.setId(1);
        adminGlobal.setCorreo("global@uni.edu");
        adminGlobal.setActivo(true);

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(3);
        req.setFechaInicio(LocalDate.of(2026, 8, 10));
        req.setCantidadDias(1);

        MockMultipartFile pdf1 = new MockMultipartFile("archivos", "cert1.pdf", "application/pdf", "pdf1".getBytes());
        MockMultipartFile pdf2 = new MockMultipartFile("archivos", "cert2.pdf", "application/pdf", "pdf2".getBytes());

        Archivo saved1 = new Archivo();
        saved1.setArchivoId(11);
        saved1.setNombreOriginal("cert1.pdf");
        saved1.setNombreEncriptado("uuid1.pdf");
        saved1.setTipoContenido("application/pdf");
        saved1.setTamano(4L);

        Archivo saved2 = new Archivo();
        saved2.setArchivoId(12);
        saved2.setNombreOriginal("cert2.pdf");
        saved2.setNombreEncriptado("uuid2.pdf");
        saved2.setTipoContenido("application/pdf");
        saved2.setTamano(4L);

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(activeDesignacion));
        when(licenciaRepository.existsActiveOrPendingByDocenteId(50)).thenReturn(false);
        when(motivoLicenciaRepository.findById(3)).thenReturn(Optional.of(motivo));
        when(licenciaRepository.save(any(Licencia.class))).thenAnswer(inv -> {
            Licencia l = inv.getArgument(0);
            l.setId(88);
            return l;
        });
        when(archivoService.guardarArchivo(eq(pdf1), eq("LICENCIA"), eq(88))).thenReturn(saved1);
        when(archivoService.guardarArchivo(eq(pdf2), eq("LICENCIA"), eq(88))).thenReturn(saved2);
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(101))).thenReturn(List.of());
        when(adminGlobalRepository.findByActivoTrue()).thenReturn(List.of(adminGlobal));

        SolicitarLicenciaResponseDTO res = licenciaService.solicitarLicencia("pgutierrez", req, List.of(pdf1, pdf2));

        assertEquals(88, res.getId());
        assertEquals(LocalDate.of(2026, 8, 11), res.getFechaFinEstim());
        assertEquals(2, res.getArchivos().size());
        assertEquals("cert1.pdf", res.getArchivos().get(0).getNombreOriginal());
        assertEquals("cert2.pdf", res.getArchivos().get(1).getNombreOriginal());

        verify(emailService).sendSolicitudLicenciaNotification(
                eq("global@uni.edu"),
                eq("Gutierrez, Pablo"),
                eq("Estudio"),
                eq(LocalDate.of(2026, 8, 10)),
                eq(LocalDate.of(2026, 8, 11)),
                eq(1),
                isNull());
    }

    @Test
    void solicitarLicencia_AlreadyHasActiveOrPending_ThrowsConflict() {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion activeDesignacion = new Designacion();
        activeDesignacion.setDesignacionId(101);
        activeDesignacion.setUsuarioId(50);
        activeDesignacion.setDesignacionEstadoActual("Activo");

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(2);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(5);

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(activeDesignacion));
        when(licenciaRepository.existsActiveOrPendingByDocenteId(50)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                licenciaService.solicitarLicencia("pgutierrez", req, null));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void solicitarLicencia_ForeignDesignacion_ThrowsAccessDenied() {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion foreignDesignacion = new Designacion();
        foreignDesignacion.setDesignacionId(202);
        foreignDesignacion.setUsuarioId(999);
        foreignDesignacion.setDesignacionEstadoActual("Activo");

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(202);
        req.setMotivoId(2);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(5);

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(202)).thenReturn(Optional.of(foreignDesignacion));

        assertThrows(AccessDeniedException.class, () ->
                licenciaService.solicitarLicencia("pgutierrez", req, null));
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void solicitarLicencia_InactiveDesignacion_ThrowsIllegalArgument() {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion inactiveDesignacion = new Designacion();
        inactiveDesignacion.setDesignacionId(101);
        inactiveDesignacion.setUsuarioId(50);
        inactiveDesignacion.setDesignacionEstadoActual("Inactivo");

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(2);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(5);

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(inactiveDesignacion));

        assertThrows(IllegalArgumentException.class, () ->
                licenciaService.solicitarLicencia("pgutierrez", req, null));
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void solicitarLicencia_DaysExceedMotivoMax_ThrowsIllegalArgument() {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion activeDesignacion = new Designacion();
        activeDesignacion.setDesignacionId(101);
        activeDesignacion.setUsuarioId(50);
        activeDesignacion.setDesignacionEstadoActual("Activo");

        MotivoLicencia motivo = new MotivoLicencia();
        motivo.setId(3);
        motivo.setNombre("Estudio");
        motivo.setDiasCorresp(15);

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(3);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(20);

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(activeDesignacion));
        when(licenciaRepository.existsActiveOrPendingByDocenteId(50)).thenReturn(false);
        when(motivoLicenciaRepository.findById(3)).thenReturn(Optional.of(motivo));

        assertThrows(IllegalArgumentException.class, () ->
                licenciaService.solicitarLicencia("pgutierrez", req, null));
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void solicitarLicencia_UnknownMotivo_ThrowsNoSuchElement() {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion activeDesignacion = new Designacion();
        activeDesignacion.setDesignacionId(101);
        activeDesignacion.setUsuarioId(50);
        activeDesignacion.setDesignacionEstadoActual("Activo");

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(999);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(5);

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(activeDesignacion));
        when(licenciaRepository.existsActiveOrPendingByDocenteId(50)).thenReturn(false);
        when(motivoLicenciaRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () ->
                licenciaService.solicitarLicencia("pgutierrez", req, null));
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void solicitarLicencia_InvalidAttachmentType_ThrowsIllegalArgument() {
        Usuario docenteUser = new Usuario();
        docenteUser.setId(50);
        docenteUser.setUsername("pgutierrez");

        Designacion activeDesignacion = new Designacion();
        activeDesignacion.setDesignacionId(101);
        activeDesignacion.setUsuarioId(50);
        activeDesignacion.setDesignacionEstadoActual("Activo");

        MotivoLicencia motivo = new MotivoLicencia();
        motivo.setId(3);
        motivo.setNombre("Estudio");
        motivo.setDiasCorresp(15);

        SolicitarLicenciaRequest req = new SolicitarLicenciaRequest();
        req.setDesignacionId(101);
        req.setMotivoId(3);
        req.setFechaInicio(LocalDate.of(2026, 7, 1));
        req.setCantidadDias(5);

        MockMultipartFile exeFile = new MockMultipartFile(
                "archivos", "malware.exe", "application/x-msdownload", "bad".getBytes());

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(docenteUser));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(101)).thenReturn(Optional.of(activeDesignacion));
        when(licenciaRepository.existsActiveOrPendingByDocenteId(50)).thenReturn(false);
        when(motivoLicenciaRepository.findById(3)).thenReturn(Optional.of(motivo));

        assertThrows(IllegalArgumentException.class, () ->
                licenciaService.solicitarLicencia("pgutierrez", req, List.of(exeFile)));
        verify(licenciaRepository, never()).save(any());
    }
}
