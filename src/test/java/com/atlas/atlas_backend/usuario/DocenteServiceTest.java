package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.notification.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import org.springframework.lang.NonNull;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class DocenteServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private DocenteRepository docenteRepository;

    @Mock
    private RolRepository rolRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailService emailService;

    @Mock
    private com.atlas.atlas_backend.archivo.ArchivoRepository archivoRepository;

    @Mock
    private AdminUnidadRepository adminUnidadRepository;

    @Mock
    private com.atlas.atlas_backend.designacion.DesignacionRepository designacionRepository;

    @Mock
    private com.atlas.atlas_backend.cargo.CargoRepository cargoRepository;

    @Mock
    private com.atlas.atlas_backend.licencia.LicenciaRepository licenciaRepository;

    @Mock
    private com.atlas.atlas_backend.licencia.LicenciaSaldoService licenciaSaldoService;

    @Mock
    private com.atlas.atlas_backend.funcion.FuncionRepository funcionRepository;

    @Mock
    private com.atlas.atlas_backend.cambio.CambioService cambioService;

    @Mock
    private com.atlas.atlas_backend.categoria.CategoriaRepository categoriaRepository;

    @Mock
    private com.atlas.atlas_backend.dedicacion.DedicacionRepository dedicacionRepository;

    @Mock
    private com.atlas.atlas_backend.caracter.CaracterRepository caracterRepository;

    @Mock
    private com.atlas.atlas_backend.origen.OrigenRepository origenRepository;

    @Mock
    private com.atlas.atlas_backend.materia.MateriaRepository materiaRepository;

    @InjectMocks
    private DocenteService docenteService;

    @NonNull
    private static Docente anyDocente() {
        Docente d = any(Docente.class);
        return d != null ? d : new Docente();
    }

    private DocenteRequest request;

    @BeforeEach
    public void setup() {
        request = new DocenteRequest();
        request.setUsername("docente_test");
        request.setNombre("Docente");
        request.setApellido("Test");
        request.setDni(12345678L);
        request.setCuil(20123456780L);
        request.setEmailInstitucional("docente@test.com");
        request.setFechaIngreso(LocalDate.of(2020, 1, 1));
        request.setTipoDni("DNI");
        request.setAntigPrevia(5);
        request.setLegajo(12345);
    }

    @Test
    public void testRegistrarDocente_DuplicateLegajoThrowsException() {
        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.existsByCorreo(anyString())).thenReturn(false);
        when(docenteRepository.existsByEmailInstitucional(anyString())).thenReturn(false);
        when(docenteRepository.existsByDni(anyLong())).thenReturn(false);
        when(docenteRepository.existsByCuil(anyLong())).thenReturn(false);
        when(docenteRepository.existsByLegajo(12345)).thenReturn(true);

        Exception ex = assertThrows(Exception.class, () -> docenteService.registrarDocente(request, new StringBuilder()));
        assertEquals("Legajo ya existe", ex.getMessage());
        verify(docenteRepository, never()).save(anyDocente());
    }

    @Test
    public void testRegistrarDocente_Success() throws Exception {
        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.existsByCorreo(anyString())).thenReturn(false);
        when(docenteRepository.existsByEmailInstitucional(anyString())).thenReturn(false);
        when(docenteRepository.existsByDni(anyLong())).thenReturn(false);
        when(docenteRepository.existsByCuil(anyLong())).thenReturn(false);

        Rol rol = new Rol();
        rol.setNombre("Docente");
        when(rolRepository.findByNombre("Docente")).thenReturn(Optional.of(rol));

        when(passwordEncoder.encode(anyString())).thenReturn("hashed_password");

        Docente savedUser = new Docente();
        savedUser.setUsername("docente_test");
        savedUser.setEmailInstitucional("docente@test.com");
        savedUser.setTipoDni("DNI");
        savedUser.setAntigPrevia(5);
        when(docenteRepository.save(anyDocente())).thenReturn(savedUser);

        StringBuilder warningMessage = new StringBuilder();
        Docente result = docenteService.registrarDocente(request, warningMessage);

        assertNotNull(result);
        assertEquals("docente_test", result.getUsername());
        assertEquals("DNI", result.getTipoDni());
        assertEquals(5, result.getAntigPrevia());
        verify(emailService, times(1)).sendWelcomeDocente(any(), anyString());
        assertEquals(0, warningMessage.length());
    }

    @Test
    public void testRegistrarDocente_EmptySeniorityDefaultsToZero() throws Exception {
        request.setAntigPrevia(null);

        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.existsByCorreo(anyString())).thenReturn(false);
        when(docenteRepository.existsByEmailInstitucional(anyString())).thenReturn(false);
        when(docenteRepository.existsByDni(anyLong())).thenReturn(false);
        when(docenteRepository.existsByCuil(anyLong())).thenReturn(false);

        Rol rol = new Rol();
        rol.setNombre("Docente");
        when(rolRepository.findByNombre("Docente")).thenReturn(Optional.of(rol));

        when(passwordEncoder.encode(anyString())).thenReturn("hashed_password");

        when(docenteRepository.save(anyDocente())).thenAnswer(invocation -> {
            return invocation.getArgument(0);
        });

        StringBuilder warningMessage = new StringBuilder();
        Docente result = docenteService.registrarDocente(request, warningMessage);

        assertNotNull(result);
        assertEquals(0, result.getAntigPrevia());
    }

    @Test
    public void testRegistrarDocente_WithEstado() throws Exception {
        request.setEstado("Inactivo");

        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.existsByCorreo(anyString())).thenReturn(false);
        when(docenteRepository.existsByEmailInstitucional(anyString())).thenReturn(false);
        when(docenteRepository.existsByDni(anyLong())).thenReturn(false);
        when(docenteRepository.existsByCuil(anyLong())).thenReturn(false);

        Rol rol = new Rol();
        rol.setNombre("Docente");
        when(rolRepository.findByNombre("Docente")).thenReturn(Optional.of(rol));

        when(passwordEncoder.encode(anyString())).thenReturn("hashed_password");

        when(docenteRepository.save(anyDocente())).thenAnswer(invocation -> {
            return invocation.getArgument(0);
        });

        StringBuilder warningMessage = new StringBuilder();
        Docente result = docenteService.registrarDocente(request, warningMessage);

        assertNotNull(result);
        assertEquals("Inactivo", result.getEstado());
    }

    @Test
    public void testRegistrarDocente_UsernameExistsThrowsException() {
        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.of(new Usuario()));

        Exception exception = assertThrows(Exception.class, () -> {
            docenteService.registrarDocente(request, new StringBuilder());
        });

        assertEquals("Username ya existe", exception.getMessage());
        verify(docenteRepository, never()).save(anyDocente());
    }

    @Test
    public void testRegistrarDocente_EmailFailureReturnsWarning() throws Exception {
        when(usuarioRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(usuarioRepository.existsByCorreo(anyString())).thenReturn(false);
        when(docenteRepository.existsByEmailInstitucional(anyString())).thenReturn(false);
        when(docenteRepository.existsByDni(anyLong())).thenReturn(false);
        when(docenteRepository.existsByCuil(anyLong())).thenReturn(false);

        Rol rol = new Rol();
        rol.setNombre("Docente");
        when(rolRepository.findByNombre("Docente")).thenReturn(Optional.of(rol));

        when(passwordEncoder.encode(anyString())).thenReturn("hashed_password");

        Docente savedUser = new Docente();
        savedUser.setUsername("docente_test");
        when(docenteRepository.save(anyDocente())).thenReturn(savedUser);

        doThrow(new RuntimeException("SMTP Error")).when(emailService).sendWelcomeDocente(any(), anyString());

        StringBuilder warningMessage = new StringBuilder();
        Docente result = docenteService.registrarDocente(request, warningMessage);

        assertNotNull(result);
        assertTrue(warningMessage.toString().contains("falló el envío del correo"));
    }

    @Test
    public void testModificarPerfilDocente_SuccessGlobalAdmin() throws Exception {
        Usuario adminGlobal = new Usuario();
        adminGlobal.setUsername("admin_global");
        Rol rol = new Rol();
        rol.setNombre("ADMIN_GLOBAL");
        adminGlobal.setRol(rol);
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));

        Docente docente = new Docente();
        docente.setId(10);
        docente.setDni(12345678L);
        docente.setCuil(20123456780L);
        docente.setNombre("Carlos");
        docente.setApellido("Lopez");
        docente.setEmailInstitucional("carlos@facultad.edu");
        docente.setFechaIngreso(LocalDate.of(2018, 5, 10));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));

        DocenteProfileUpdateRequest updateReq = new DocenteProfileUpdateRequest();
        updateReq.setNombre("Carlos Alberto");
        updateReq.setApellido("Lopez Perez");
        updateReq.setEmailInstitucional("carlos.lopez@facultad.edu");
        updateReq.setFechaIngreso(LocalDate.of(2018, 5, 10));
        updateReq.setDni(12345678L);
        updateReq.setCuil(20123456780L);
        updateReq.setDomicilio("Calle Falsa 123");
        updateReq.setAntigPrevia(6);

        when(docenteRepository.existsByEmailInstitucionalAndIdNot(eq("carlos.lopez@facultad.edu"), eq(10))).thenReturn(false);
        when(usuarioRepository.existsByCorreoAndIdNot(eq("carlos.lopez@facultad.edu"), eq(10))).thenReturn(false);
        when(designacionRepository.findByUsuarioId(10)).thenReturn(java.util.List.of());

        DocenteDetailsDTO dto = docenteService.modificarPerfilDocente(10, updateReq, "admin_global");

        assertNotNull(dto);
        assertEquals("Carlos Alberto", docente.getNombre());
        assertEquals("Lopez Perez", docente.getApellido());
        assertEquals("carlos.lopez@facultad.edu", docente.getEmailInstitucional());
        verify(cambioService, atLeastOnce()).registrarCambio(
                eq("docentes"), anyString(), any(), any(),
                eq(com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION), eq(adminGlobal), eq(docente), isNull());
        verify(docenteRepository, times(1)).save(docente);
    }

    @Test
    public void testModificarPerfilDocente_DniChangeThrowsBadRequest() {
        Usuario adminGlobal = new Usuario();
        adminGlobal.setUsername("admin_global");
        Rol rol = new Rol();
        rol.setNombre("ADMIN_GLOBAL");
        adminGlobal.setRol(rol);
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));

        Docente docente = new Docente();
        docente.setId(10);
        docente.setDni(12345678L);
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));

        DocenteProfileUpdateRequest updateReq = new DocenteProfileUpdateRequest();
        updateReq.setDni(99999999L); // Attempt to change immutable DNI
        updateReq.setNombre("Carlos");
        updateReq.setApellido("Lopez");
        updateReq.setEmailInstitucional("carlos@facultad.edu");
        updateReq.setFechaIngreso(LocalDate.of(2018, 5, 10));

        org.springframework.web.server.ResponseStatusException ex = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> docenteService.modificarPerfilDocente(10, updateReq, "admin_global")
        );

        assertEquals(org.springframework.http.HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertNotNull(ex.getReason());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("DNI es inmutable"));
    }

    @Test
    public void testModificarPerfilDocente_DuplicateEmailThrowsBadRequest() {
        Usuario adminGlobal = new Usuario();
        adminGlobal.setUsername("admin_global");
        Rol rol = new Rol();
        rol.setNombre("ADMIN_GLOBAL");
        adminGlobal.setRol(rol);
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));

        Docente docente = new Docente();
        docente.setId(10);
        docente.setDni(12345678L);
        docente.setEmailInstitucional("original@facultad.edu");
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));

        DocenteProfileUpdateRequest updateReq = new DocenteProfileUpdateRequest();
        updateReq.setDni(12345678L);
        updateReq.setNombre("Carlos");
        updateReq.setApellido("Lopez");
        updateReq.setEmailInstitucional("otro@facultad.edu");
        updateReq.setFechaIngreso(LocalDate.of(2018, 5, 10));

        when(docenteRepository.existsByEmailInstitucionalAndIdNot("otro@facultad.edu", 10)).thenReturn(true);

        org.springframework.web.server.ResponseStatusException ex = assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> docenteService.modificarPerfilDocente(10, updateReq, "admin_global")
        );

        assertEquals(org.springframework.http.HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertNotNull(ex.getReason());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("correo institucional ya se encuentra registrado"));
    }

    @Test
    public void testModificarPerfilDocente_UnitAdminOtherUnitThrowsForbidden() {
        Usuario adminUnidad = new Usuario();
        adminUnidad.setId(5);
        adminUnidad.setUsername("admin_unidad_1");
        Rol rol = new Rol();
        rol.setNombre("ADMIN_UNIDAD");
        adminUnidad.setRol(rol);
        when(usuarioRepository.findByUsername("admin_unidad_1")).thenReturn(Optional.of(adminUnidad));

        AdminUnidad adminUnidadEntity = new AdminUnidad();
        com.atlas.atlas_backend.unidad.Unidad unidad1 = new com.atlas.atlas_backend.unidad.Unidad();
        unidad1.setUnidadId(1);
        adminUnidadEntity.setUnidad(unidad1);
        when(adminUnidadRepository.findById(5)).thenReturn(Optional.of(adminUnidadEntity));

        Docente docente = new Docente();
        docente.setId(20);
        when(docenteRepository.findById(20)).thenReturn(Optional.of(docente));

        // Teacher has no cargos in Unit 1
        when(designacionRepository.findByUsuarioId(20)).thenReturn(java.util.List.of());

        DocenteProfileUpdateRequest updateReq = new DocenteProfileUpdateRequest();
        updateReq.setNombre("Docente");
        updateReq.setApellido("Ajeno");

        org.springframework.security.access.AccessDeniedException ex = assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> docenteService.modificarPerfilDocente(20, updateReq, "admin_unidad_1")
        );

        assertTrue(ex.getMessage().contains("No tiene permisos"));
    }

    @Test
    public void testGetTeacherProfile_MapsFullPersonalData() throws Exception {
        Docente docente = new Docente();
        docente.setId(10);
        docente.setUsername("jdoe");
        docente.setCorreo("jdoe@facultad.edu");
        docente.setTipoDni("DNI");
        docente.setDni(12345678L);
        docente.setCuil(20123456780L);
        docente.setDomicilio("Av. Siempreviva 742");
        docente.setAntigPrevia(4);
        docente.setLegajo(98765);
        docente.setFechaIngreso(LocalDate.of(2019, 3, 1));
        docente.setEmailInstitucional("jdoe@facultad.edu");
        docente.setNombre("John");
        docente.setApellido("Doe");
        docente.setEstado("Activo");
        docente.setTelefonos(java.util.List.of("1234567", "7654321"));

        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(java.util.List.of());

        DocenteDetailsDTO dto = docenteService.getTeacherProfile(10);

        assertNotNull(dto);
        assertNotNull(dto.getDatosPersonales());
        DocenteDetailsDTO.PersonalData pd = dto.getDatosPersonales();
        assertEquals(10, pd.getUsuarioId());
        assertEquals("jdoe", pd.getUsername());
        assertEquals("jdoe@facultad.edu", pd.getCorreo());
        assertEquals("DNI", pd.getTipoDni());
        assertEquals(12345678L, pd.getDni());
        assertEquals(20123456780L, pd.getCuil());
        assertEquals("Av. Siempreviva 742", pd.getDomicilio());
        assertEquals(4, pd.getAntigPrevia());
        assertEquals(98765, pd.getLegajo());
        assertEquals(98765, dto.getLegajo());
        assertEquals(LocalDate.of(2019, 3, 1), pd.getFechaIngreso());
        assertEquals("jdoe@facultad.edu", pd.getEmailInstitucional());
        assertEquals("John", pd.getNombre());
        assertEquals("Doe", pd.getApellido());
        assertEquals("Activo", pd.getEstado());
        assertEquals(2, pd.getTelefonos().size());
    }

    @Test
    public void testGetTeacherProfileForSelf_OwnId_ReturnsProfile() throws Exception {
        Docente docente = new Docente();
        docente.setId(10);
        docente.setUsername("jdoe");
        docente.setNombre("John");
        docente.setApellido("Doe");
        docente.setEstado("Activo");

        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(docente));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(java.util.List.of());

        DocenteDetailsDTO dto = docenteService.getTeacherProfileForSelf(10, "jdoe");

        assertNotNull(dto);
        assertEquals(10, dto.getDatosPersonales().getUsuarioId());
        assertEquals("John", dto.getDatosPersonales().getNombre());
    }

    @Test
    public void testGetTeacherProfileForSelf_OtherId_ThrowsAccessDenied() {
        Docente caller = new Docente();
        caller.setId(10);
        caller.setUsername("jdoe");

        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(caller));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> docenteService.getTeacherProfileForSelf(11, "jdoe"));
    }

    @Test
    public void testGetTeacherProfile_MapsLicenciaEstadoAndMetadata() throws Exception {
        Docente docente = new Docente();
        docente.setId(10);
        docente.setUsername("jdoe");
        docente.setEstado("Licencia");

        com.atlas.atlas_backend.designacion.Designacion designacion = new com.atlas.atlas_backend.designacion.Designacion();
        designacion.setDesignacionId(100);
        designacion.setUsuarioId(10);
        designacion.setDesignacionEstadoActual("Licencia");

        com.atlas.atlas_backend.licencia.MotivoLicencia motivo = new com.atlas.atlas_backend.licencia.MotivoLicencia();
        motivo.setId(1);
        motivo.setNombre("Enfermedad");

        LocalDate today = LocalDate.now();
        com.atlas.atlas_backend.licencia.Licencia aprobada = new com.atlas.atlas_backend.licencia.Licencia();
        aprobada.setId(55);
        aprobada.setDesignacion(designacion);
        aprobada.setMotivo(motivo);
        aprobada.setNroResolucion("LIC-55/2026");
        aprobada.setFechaInicio(today);
        aprobada.setFechaFinEstim(today.plusDays(5));
        aprobada.setCantidadDias(5);
        aprobada.setEstado("APROBADA");
        aprobada.setObservaciones("Certificado presentado");

        com.atlas.atlas_backend.licencia.Licencia rechazada = new com.atlas.atlas_backend.licencia.Licencia();
        rechazada.setId(56);
        rechazada.setDesignacion(designacion);
        rechazada.setMotivo(motivo);
        rechazada.setFechaInicio(today.plusDays(10));
        rechazada.setFechaFinEstim(today.plusDays(12));
        rechazada.setCantidadDias(2);
        rechazada.setEstado("RECHAZADA");
        rechazada.setMotivoRechazo("Documentación incompleta");

        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(java.util.List.of(designacion));
        when(cargoRepository.findByDesignacionDesignacionIdIn(java.util.List.of(100))).thenReturn(java.util.List.of());
        when(licenciaRepository.findByDesignacionDesignacionIdIn(java.util.List.of(100)))
                .thenReturn(java.util.List.of(aprobada, rechazada));

        DocenteDetailsDTO dto = docenteService.getTeacherProfile(10);

        assertNotNull(dto.getLicenciasActuales());
        assertEquals(2, dto.getLicenciasActuales().size());

        DocenteDetailsDTO.LicenciaData first = dto.getLicenciasActuales().get(0);
        assertEquals(55, first.getId());
        assertEquals(100, first.getDesignacionId());
        assertEquals("LIC-55/2026", first.getNroResolucion());
        assertEquals("APROBADA", first.getEstado());
        assertEquals("Enfermedad", first.getMotivo());
        assertEquals("Certificado presentado", first.getObservaciones());
        assertEquals(today.plusDays(5), first.getFechaFin());

        DocenteDetailsDTO.LicenciaData second = dto.getLicenciasActuales().get(1);
        assertEquals(56, second.getId());
        assertEquals("RECHAZADA", second.getEstado());
        assertEquals("Documentación incompleta", second.getMotivoRechazo());
    }

    @Test
    public void testGetTeacherProfile_PopulatesSaldoLicenciaWithNoDesignations() throws Exception {
        Docente docente = new Docente();
        docente.setId(10);
        docente.setUsername("jdoe");
        docente.setEstado("Activo");

        com.atlas.atlas_backend.licencia.SaldoLicenciaDTO expectedSaldo =
                new com.atlas.atlas_backend.licencia.SaldoLicenciaDTO(
                        LocalDate.of(2026, 4, 1),
                        LocalDate.of(2027, 3, 31),
                        "2026/2027",
                        141, 0, 141,
                        java.util.List.of(new com.atlas.atlas_backend.licencia.SaldoPorMotivoDTO(
                                2, "Enfermedad", 30, 0, 30)));

        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(java.util.List.of());
        when(licenciaSaldoService.calcularSaldoDocente(eq(java.util.List.of()), any(LocalDate.class)))
                .thenReturn(expectedSaldo);

        DocenteDetailsDTO dto = docenteService.getTeacherProfile(10);

        assertNotNull(dto.getSaldoLicencia());
        assertEquals("2026/2027", dto.getSaldoLicencia().getPeriodoEtiqueta());
        assertEquals(141, dto.getSaldoLicencia().getDiasRestantesTotales());
        verify(licenciaSaldoService).calcularSaldoDocente(eq(java.util.List.of()), any(LocalDate.class));
    }

    @Test
    public void testGetTeacherProfileForSelf_PopulatesSaldoLicencia() throws Exception {
        Docente docente = new Docente();
        docente.setId(10);
        docente.setUsername("jdoe");
        docente.setEstado("Activo");

        com.atlas.atlas_backend.licencia.SaldoLicenciaDTO expectedSaldo =
                new com.atlas.atlas_backend.licencia.SaldoLicenciaDTO(
                        LocalDate.of(2026, 4, 1),
                        LocalDate.of(2027, 3, 31),
                        "2026/2027",
                        141, 10, 131,
                        java.util.List.of(new com.atlas.atlas_backend.licencia.SaldoPorMotivoDTO(
                                2, "Enfermedad", 30, 10, 20)));

        when(usuarioRepository.findByUsername("jdoe")).thenReturn(Optional.of(docente));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(java.util.List.of());
        when(licenciaSaldoService.calcularSaldoDocente(anyList(), any(LocalDate.class)))
                .thenReturn(expectedSaldo);

        DocenteDetailsDTO dto = docenteService.getTeacherProfileForSelf(10, "jdoe");

        assertNotNull(dto.getSaldoLicencia());
        assertEquals(20, dto.getSaldoLicencia().getSaldosPorMotivo().get(0).getDiasRestantes());
    }
}

