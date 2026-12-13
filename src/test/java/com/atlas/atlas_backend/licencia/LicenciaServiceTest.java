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

    @Mock
    private LicenciaSaldoService licenciaSaldoService;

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
        adminGlobalUser.setNombre("Ana");
        adminGlobalUser.setApellido("Lopez");
        adminGlobalUser.setRol(rolGlobal);

        Rol rolUnidad = new Rol();
        rolUnidad.setNombre("Administrador de Unidad");

        adminUnidadUser = new Usuario();
        adminUnidadUser.setId(2);
        adminUnidadUser.setUsername("admin_unidad");
        adminUnidadUser.setNombre("Carlos");
        adminUnidadUser.setApellido("Ruiz");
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
        docente.setLegajo(12345);
        docente.setNombre("Pablo");
        docente.setApellido("Gutierrez");
        docente.setDni(40111222L);
        docente.setCuil(20401112224L);
        docente.setEmailInstitucional("pablo.gutierrez@atlas.edu");
        docente.setEstado("Activo");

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

    // --- RF-13: getSolicitudesLicencia, getLicenciaDetails (RF-13), aprobarLicencia, rechazarLicencia ---

    @Test
    void getSolicitudesLicencia_GlobalAdmin_DefaultsToPendienteAndSupportsTodas() throws Exception {
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));

        LicenciaSolicitudListDTO dto = mock(LicenciaSolicitudListDTO.class);
        Page<LicenciaSolicitudListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of(dto)));
        when(licenciaRepository.findSolicitudesLicencia(isNull(), eq("PENDIENTE"), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(page);
        when(licenciaRepository.findSolicitudesLicencia(isNull(), isNull(), isNull(), eq(2), isNull(), isNull(), any()))
                .thenReturn(page);

        Pageable pageable = PageRequest.of(0, 10);
        Page<LicenciaSolicitudListDTO> resDefault = licenciaService.getSolicitudesLicencia(
                "admin_global", null, null, null, null, null, null, pageable);
        assertEquals(1, resDefault.getTotalElements());
        verify(licenciaRepository).findSolicitudesLicencia(isNull(), eq("PENDIENTE"), isNull(), isNull(), isNull(), isNull(), eq(pageable));

        Page<LicenciaSolicitudListDTO> resTodas = licenciaService.getSolicitudesLicencia(
                "admin_global", "TODAS", "", 2, null, null, null, pageable);
        assertEquals(1, resTodas.getTotalElements());
        verify(licenciaRepository).findSolicitudesLicencia(isNull(), isNull(), isNull(), eq(2), isNull(), isNull(), eq(pageable));
    }

    @Test
    void getSolicitudesLicencia_UnitAdmin_IgnoresRequestedUnidadIdAndForcesOwnUnit() throws Exception {
        when(usuarioRepository.findByUsername("admin_unidad")).thenReturn(Optional.of(adminUnidadUser));
        when(adminUnidadRepository.findById(2)).thenReturn(Optional.of(adminUnidad));

        Page<LicenciaSolicitudListDTO> page = new PageImpl<>(Objects.requireNonNull(List.of()));
        when(licenciaRepository.findSolicitudesLicencia(eq(10), eq("PENDIENTE"), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(page);

        Pageable pageable = PageRequest.of(0, 10);
        licenciaService.getSolicitudesLicencia("admin_unidad", "PENDIENTE", null, null, null, null, 20, pageable);

        verify(licenciaRepository).findSolicitudesLicencia(eq(10), eq("PENDIENTE"), isNull(), isNull(), isNull(), isNull(), eq(pageable));
    }

    @Test
    void getLicenciaDetails_PendingRequestIncludesLegajoObservacionesAndRealEstado() throws Exception {
        licencia.setEstado("PENDIENTE");
        licencia.setNroResolucion(null);
        licencia.setObservaciones("Adjunto certificado médico");
        licencia.setMotivoRechazo(null);

        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 1)).thenReturn(List.of());

        LicenciaDetailDTO detail = licenciaService.getLicenciaDetails(1, "admin_global");

        assertEquals(12345, detail.getDocenteLegajo());
        assertEquals("Adjunto certificado médico", detail.getObservaciones());
        assertNull(detail.getMotivoRechazo());
        assertEquals("PENDIENTE", detail.getEstado());
    }

    @Test
    void getLicenciaDetails_DocenteOwner_Succeeds_AndForeignDocente_ThrowsAccessDenied() throws Exception {
        Rol rolDocente = new Rol();
        rolDocente.setNombre("Docente");

        Usuario ownerDocente = new Usuario();
        ownerDocente.setId(50);
        ownerDocente.setUsername("pgutierrez");
        ownerDocente.setRol(rolDocente);

        Usuario otherDocente = new Usuario();
        otherDocente.setId(99);
        otherDocente.setUsername("otro_docente");
        otherDocente.setRol(rolDocente);

        licencia.setEstado("APROBADA");
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 1)).thenReturn(List.of());

        when(usuarioRepository.findByUsername("pgutierrez")).thenReturn(Optional.of(ownerDocente));
        LicenciaDetailDTO ownDetail = licenciaService.getLicenciaDetails(1, "pgutierrez");
        assertEquals("APROBADA", ownDetail.getEstado());
        assertEquals(12345, ownDetail.getDocenteLegajo());

        when(usuarioRepository.findByUsername("otro_docente")).thenReturn(Optional.of(otherDocente));
        assertThrows(AccessDeniedException.class, () ->
                licenciaService.getLicenciaDetails(1, "otro_docente"));
    }

    @Test
    void aprobarLicencia_ImmediateStartWithManualResolucion_UpdatesStatusesTramiteAndNotifies() {
        designacion.setDesignacionEstadoActual("Activo");
        cargo.setEstado("Asignado");
        docente.setEstado("Activo");

        Licencia pendiente = new Licencia();
        pendiente.setId(10);
        pendiente.setEstado("PENDIENTE");
        pendiente.setFechaInicio(LocalDate.now());
        pendiente.setFechaFinEstim(LocalDate.now().plusDays(10));
        pendiente.setCantidadDias(10);
        pendiente.setObservaciones("Reposo");
        pendiente.setMotivo(motivo);
        pendiente.setDesignacion(designacion);

        AprobarLicenciaRequest req = new AprobarLicenciaRequest();
        req.setNroResolucion("RES-LIC-2026/01");

        when(licenciaRepository.findById(10)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(motivoLicenciaRepository.existsById(1)).thenReturn(true);
        when(licenciaRepository.existsOverlappingApprovedByDesignacion(
                eq(100), eq(10), eq(pendiente.getFechaInicio()), eq(pendiente.getFechaFinEstim())))
                .thenReturn(false);
        when(licenciaRepository.save(any(Licencia.class))).thenAnswer(inv -> inv.getArgument(0));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 10)).thenReturn(List.of());

        GestionLicenciaResponseDTO res = licenciaService.aprobarLicencia(10, "admin_global", req);

        assertEquals(10, res.getId());
        assertEquals("APROBADA", res.getEstado());
        assertEquals("RES-LIC-2026/01", res.getNroResolucion());
        assertEquals("Lopez, Ana", res.getAprobadoPorNombre());
        assertNotNull(res.getFechaEmision());
        assertTrue(res.isEstadoAplicadoInmediatamente());
        assertNotNull(res.getDetalle());
        assertEquals(12345, res.getDetalle().getDocenteLegajo());
        assertEquals("APROBADA", res.getDetalle().getEstado());

        assertEquals("Licencia", designacion.getDesignacionEstadoActual());
        assertEquals("Licencia", cargo.getEstado());
        assertEquals("Licencia", docente.getEstado());
        verify(designacionRepository).save(designacion);
        verify(cargoRepository).save(cargo);
        verify(docenteRepository).save(docente);

        verify(tramiteService).actualizarEstado(TipoTramite.SOLICITUD_LICENCIA, 10, EstadoTramite.FINALIZADO);
        verify(tramiteService).registrarTramite(
                eq(TipoTramite.LICENCIA),
                eq(EstadoTramite.VIGENTE),
                eq(docente),
                eq(unidadMatematica),
                eq(adminGlobalUser),
                eq(10),
                eq("RES-LIC-2026/01"),
                anyString());

        verify(emailService).sendLicenciaAprobadaNotification(
                eq("pablo.gutierrez@atlas.edu"),
                eq("Gutierrez, Pablo"),
                eq("RES-LIC-2026/01"),
                eq("Maternidad / Paternidad"),
                eq(pendiente.getFechaInicio()),
                eq(pendiente.getFechaFinEstim()),
                eq(true));
    }

    @Test
    void aprobarLicencia_FutureStartWithoutResolucion_AutoGeneratesCodeAndDefersStatusChange() {
        designacion.setDesignacionEstadoActual("Activo");
        cargo.setEstado("Asignado");
        docente.setEstado("Activo");

        Licencia pendiente = new Licencia();
        pendiente.setId(11);
        pendiente.setEstado("PENDIENTE");
        pendiente.setFechaInicio(LocalDate.now().plusDays(5));
        pendiente.setFechaFinEstim(LocalDate.now().plusDays(15));
        pendiente.setCantidadDias(10);
        pendiente.setMotivo(motivo);
        pendiente.setDesignacion(designacion);

        when(licenciaRepository.findById(11)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_unidad")).thenReturn(Optional.of(adminUnidadUser));
        when(adminUnidadRepository.findById(2)).thenReturn(Optional.of(adminUnidad));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(motivoLicenciaRepository.existsById(1)).thenReturn(true);
        when(licenciaRepository.existsOverlappingApprovedByDesignacion(eq(100), eq(11), any(), any()))
                .thenReturn(false);
        when(licenciaRepository.save(any(Licencia.class))).thenAnswer(inv -> inv.getArgument(0));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 11)).thenReturn(List.of());

        GestionLicenciaResponseDTO res = licenciaService.aprobarLicencia(11, "admin_unidad", null);

        String expectedCode = "LIC-11/" + LocalDate.now().getYear();
        assertEquals("APROBADA", res.getEstado());
        assertEquals(expectedCode, res.getNroResolucion());
        assertFalse(res.isEstadoAplicadoInmediatamente());
        assertEquals("Activo", designacion.getDesignacionEstadoActual());
        assertEquals("Asignado", cargo.getEstado());
        assertEquals("Activo", docente.getEstado());
        verify(designacionRepository, never()).save(any());
        verify(cargoRepository, never()).save(any());
        verify(docenteRepository, never()).save(any());
    }

    @Test
    void aprobarLicencia_OverlappingSameDesignacion_ThrowsConflict() {
        designacion.setDesignacionEstadoActual("Activo");
        Licencia pendiente = new Licencia();
        pendiente.setId(13);
        pendiente.setEstado("PENDIENTE");
        pendiente.setFechaInicio(LocalDate.now().plusDays(2));
        pendiente.setFechaFinEstim(LocalDate.now().plusDays(12));
        pendiente.setCantidadDias(10);
        pendiente.setMotivo(motivo);
        pendiente.setDesignacion(designacion);

        when(licenciaRepository.findById(13)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(motivoLicenciaRepository.existsById(1)).thenReturn(true);
        when(licenciaRepository.existsOverlappingApprovedByDesignacion(eq(100), eq(13), any(), any()))
                .thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                licenciaService.aprobarLicencia(13, "admin_global", null));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(licenciaRepository, never()).save(any());
        verify(emailService, never()).sendLicenciaAprobadaNotification(any(), any(), any(), any(), any(), any(), anyBoolean());
    }

    @Test
    void aprobarLicencia_NotPending_ThrowsConflict() {
        licencia.setEstado("APROBADA");
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                licenciaService.aprobarLicencia(1, "admin_global", null));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void aprobarLicencia_InactiveDesignacion_ThrowsBadRequest() {
        designacion.setDesignacionEstadoActual("Inactivo");
        Licencia pendiente = new Licencia();
        pendiente.setId(15);
        pendiente.setEstado("PENDIENTE");
        pendiente.setFechaInicio(LocalDate.now());
        pendiente.setFechaFinEstim(LocalDate.now().plusDays(5));
        pendiente.setCantidadDias(5);
        pendiente.setMotivo(motivo);
        pendiente.setDesignacion(designacion);

        when(licenciaRepository.findById(15)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));

        assertThrows(IllegalArgumentException.class, () ->
                licenciaService.aprobarLicencia(15, "admin_global", null));
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void aprobarLicencia_UnitAdminForeignUnit_ThrowsAccessDenied() {
        Cargo foreignCargo = new Cargo();
        foreignCargo.setId(300);
        foreignCargo.setUnidad(unidadHistoria);
        foreignCargo.setDesignacion(designacion);

        Licencia pendiente = new Licencia();
        pendiente.setId(16);
        pendiente.setEstado("PENDIENTE");
        pendiente.setDesignacion(designacion);

        when(licenciaRepository.findById(16)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_unidad")).thenReturn(Optional.of(adminUnidadUser));
        when(adminUnidadRepository.findById(2)).thenReturn(Optional.of(adminUnidad));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(foreignCargo));

        assertThrows(AccessDeniedException.class, () ->
                licenciaService.aprobarLicencia(16, "admin_unidad", null));
        verify(licenciaRepository, never()).save(any());
    }

    @Test
    void rechazarLicencia_WithOptionalMotivo_PreservesObservacionesAndStatusesAndNotifies() {
        designacion.setDesignacionEstadoActual("Activo");
        cargo.setEstado("Asignado");
        docente.setEstado("Activo");

        Licencia pendiente = new Licencia();
        pendiente.setId(12);
        pendiente.setEstado("PENDIENTE");
        pendiente.setFechaInicio(LocalDate.now().plusDays(1));
        pendiente.setFechaFinEstim(LocalDate.now().plusDays(6));
        pendiente.setCantidadDias(5);
        pendiente.setObservaciones("Comentario original del docente");
        pendiente.setMotivo(motivo);
        pendiente.setDesignacion(designacion);

        RechazarLicenciaRequest req = new RechazarLicenciaRequest();
        req.setMotivoRechazo("Falta certificado médico firmado");

        when(licenciaRepository.findById(12)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(licenciaRepository.save(any(Licencia.class))).thenAnswer(inv -> inv.getArgument(0));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 12)).thenReturn(List.of());

        GestionLicenciaResponseDTO res = licenciaService.rechazarLicencia(12, "admin_global", req);

        assertEquals(12, res.getId());
        assertEquals("RECHAZADA", res.getEstado());
        assertFalse(res.isEstadoAplicadoInmediatamente());
        assertEquals("Comentario original del docente", pendiente.getObservaciones());
        assertEquals("Falta certificado médico firmado", pendiente.getMotivoRechazo());
        assertEquals("Activo", designacion.getDesignacionEstadoActual());
        assertEquals("Asignado", cargo.getEstado());
        assertEquals("Activo", docente.getEstado());

        verify(designacionRepository, never()).save(any());
        verify(cargoRepository, never()).save(any());
        verify(docenteRepository, never()).save(any());
        verify(tramiteService).actualizarEstado(TipoTramite.SOLICITUD_LICENCIA, 12, EstadoTramite.ANULADO);
        verify(emailService).sendLicenciaRechazadaNotification(
                eq("pablo.gutierrez@atlas.edu"),
                eq("Gutierrez, Pablo"),
                eq("Maternidad / Paternidad"),
                eq(pendiente.getFechaInicio()),
                eq(pendiente.getFechaFinEstim()),
                eq("Falta certificado médico firmado"));
    }

    @Test
    void rechazarLicencia_WithoutMotivo_SucceedsWithNullMotivoRechazo() {
        Licencia pendiente = new Licencia();
        pendiente.setId(14);
        pendiente.setEstado("PENDIENTE");
        pendiente.setFechaInicio(LocalDate.now().plusDays(1));
        pendiente.setFechaFinEstim(LocalDate.now().plusDays(4));
        pendiente.setCantidadDias(3);
        pendiente.setMotivo(motivo);
        pendiente.setDesignacion(designacion);

        when(licenciaRepository.findById(14)).thenReturn(Optional.of(pendiente));
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(licenciaRepository.save(any(Licencia.class))).thenAnswer(inv -> inv.getArgument(0));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 14)).thenReturn(List.of());

        GestionLicenciaResponseDTO res = licenciaService.rechazarLicencia(14, "admin_global", null);

        assertEquals("RECHAZADA", res.getEstado());
        assertNull(pendiente.getMotivoRechazo());
        verify(emailService).sendLicenciaRechazadaNotification(
                eq("pablo.gutierrez@atlas.edu"),
                eq("Gutierrez, Pablo"),
                eq("Maternidad / Paternidad"),
                eq(pendiente.getFechaInicio()),
                eq(pendiente.getFechaFinEstim()),
                isNull());
    }

    // --- RF-14: diasRestantes in getActiveLicencias & getLicenciaDetails ---

    @Test
    void getActiveLicencias_BatchComputesDiasRestantesPerRow() throws Exception {
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobalUser));

        LicenciaListDTO row1 = mock(LicenciaListDTO.class);
        when(row1.getId()).thenReturn(1);
        when(row1.getDocenteId()).thenReturn(50);
        when(row1.getMotivoId()).thenReturn(2);
        when(row1.getDocenteNombreCompleto()).thenReturn("Gutierrez, Pablo");

        LicenciaListDTO row2 = mock(LicenciaListDTO.class);
        when(row2.getId()).thenReturn(2);
        when(row2.getDocenteId()).thenReturn(60);
        when(row2.getMotivoId()).thenReturn(1);
        when(row2.getDocenteNombreCompleto()).thenReturn("Lopez, Maria");

        Page<LicenciaListDTO> pageResult = new PageImpl<>(List.of(row1, row2));
        when(licenciaRepository.findActiveLicencias(isNull(), any(), any(), any(), any(), any()))
                .thenReturn(pageResult);

        SaldoLicenciaDTO saldo50 = new SaldoLicenciaDTO(
                LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), "2026/2027",
                141, 10, 131,
                List.of(new SaldoPorMotivoDTO(2, "Enfermedad", 30, 10, 20)));
        SaldoLicenciaDTO saldo60 = new SaldoLicenciaDTO(
                LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), "2026/2027",
                141, 120, 51,
                List.of(new SaldoPorMotivoDTO(1, "Maternidad", 90, 120, 0)));

        when(licenciaSaldoService.calcularSaldosPorDocentes(anyCollection(), any(LocalDate.class)))
                .thenReturn(java.util.Map.of(50, saldo50, 60, saldo60));
        when(licenciaSaldoService.resolveDiasRestantesMotivo(saldo50, 2)).thenReturn(20);
        when(licenciaSaldoService.resolveDiasRestantesMotivo(saldo60, 1)).thenReturn(0);

        Page<LicenciaListDTO> result = licenciaService.getActiveLicencias(
                "admin_global", null, null, null, null, null, PageRequest.of(0, 10));

        assertEquals(2, result.getContent().size());
        assertEquals(1, result.getContent().get(0).getId());
        assertEquals(20, result.getContent().get(0).getDiasRestantes());
        assertEquals("Gutierrez, Pablo", result.getContent().get(0).getDocenteNombreCompleto());
        assertEquals(2, result.getContent().get(1).getId());
        assertEquals(0, result.getContent().get(1).getDiasRestantes());
        assertEquals("Lopez, Maria", result.getContent().get(1).getDocenteNombreCompleto());
        verify(licenciaSaldoService, times(1)).calcularSaldosPorDocentes(anyCollection(), any(LocalDate.class));
    }

    @Test
    void getLicenciaDetails_PopulatesDiasRestantesPeriodoAndSaldoDocente() throws Exception {
        Rol rolAuditor = new Rol();
        rolAuditor.setNombre("Auditor");
        Usuario auditor = new Usuario();
        auditor.setId(3);
        auditor.setUsername("auditor_user");
        auditor.setRol(rolAuditor);

        SaldoLicenciaDTO saldoDocente = new SaldoLicenciaDTO(
                LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), "2026/2027",
                141, 10, 131,
                List.of(new SaldoPorMotivoDTO(1, "Maternidad / Paternidad", 90, 10, 80)));

        when(usuarioRepository.findByUsername("auditor_user")).thenReturn(Optional.of(auditor));
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 1)).thenReturn(List.of());
        when(licenciaSaldoService.calcularSaldoDocenteById(eq(50), any(LocalDate.class))).thenReturn(saldoDocente);
        when(licenciaSaldoService.resolveDiasRestantesMotivo(saldoDocente, 1)).thenReturn(80);

        LicenciaDetailDTO detail = licenciaService.getLicenciaDetails(1, "auditor_user");

        assertNotNull(detail);
        assertEquals(80, detail.getDiasRestantesPeriodo());
        assertNotNull(detail.getSaldoLicenciaDocente());
        assertEquals("2026/2027", detail.getSaldoLicenciaDocente().getPeriodoEtiqueta());
        assertEquals(50, detail.getDocenteId());
        assertEquals(12345, detail.getDocenteLegajo());
        assertEquals("Gutierrez, Pablo", detail.getDocenteNombreCompleto());
    }

    @Test
    void getLicenciaDetails_UnitAdminInOwnUnit_ReturnsSaldoDocente() throws Exception {
        SaldoLicenciaDTO saldoDocente = new SaldoLicenciaDTO(
                LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), "2026/2027",
                141, 90, 51,
                List.of(new SaldoPorMotivoDTO(1, "Maternidad / Paternidad", 90, 90, 0)));

        when(usuarioRepository.findByUsername("admin_unidad")).thenReturn(Optional.of(adminUnidadUser));
        when(adminUnidadRepository.findById(2)).thenReturn(Optional.of(adminUnidad));
        when(licenciaRepository.findById(1)).thenReturn(Optional.of(licencia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(docenteRepository.findById(50)).thenReturn(Optional.of(docente));
        when(archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", 1)).thenReturn(List.of());
        when(licenciaSaldoService.calcularSaldoDocenteById(eq(50), any(LocalDate.class))).thenReturn(saldoDocente);
        when(licenciaSaldoService.resolveDiasRestantesMotivo(saldoDocente, 1)).thenReturn(0);

        LicenciaDetailDTO detail = licenciaService.getLicenciaDetails(1, "admin_unidad");

        assertNotNull(detail);
        assertEquals(0, detail.getDiasRestantesPeriodo());
        assertNotNull(detail.getSaldoLicenciaDocente());
    }
}
