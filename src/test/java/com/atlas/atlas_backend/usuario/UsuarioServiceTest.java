package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.cambio.CambioService;
import com.atlas.atlas_backend.cambio.TipoOperacion;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.categoria.Categoria;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.licencia.Licencia;
import com.atlas.atlas_backend.licencia.LicenciaRepository;
import com.atlas.atlas_backend.unidad.Unidad;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UsuarioServiceTest {

    @NonNull
    private static Usuario anyUsuario() {
        Usuario u = any(Usuario.class);
        return u != null ? u : new Usuario();
    }

    @NonNull
    private static Docente anyDocente() {
        Docente d = any(Docente.class);
        return d != null ? d : new Docente();
    }

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private DocenteRepository docenteRepository;

    @Mock
    private AdminGlobalRepository adminGlobalRepository;

    @Mock
    private AdminUnidadRepository adminUnidadRepository;

    @Mock
    private AuditorRepository auditorRepository;

    @Mock
    private DesignacionRepository designacionRepository;

    @Mock
    private CargoRepository cargoRepository;

    @Mock
    private LicenciaRepository licenciaRepository;

    @Mock
    private CambioService cambioService;

    @InjectMocks
    private UsuarioService usuarioService;

    private Usuario adminUser;
    private Usuario targetUser;
    private Rol rolAdminGlobal;
    private Rol rolAdminUnidad;
    private Rol rolDocente;

    @BeforeEach
    public void setUp() {
        rolAdminGlobal = new Rol();
        rolAdminGlobal.setId(1);
        rolAdminGlobal.setNombre("ADMIN_GLOBAL");

        rolAdminUnidad = new Rol();
        rolAdminUnidad.setId(2);
        rolAdminUnidad.setNombre("ADMIN_UNIDAD");

        rolDocente = new Rol();
        rolDocente.setId(4);
        rolDocente.setNombre("Docente");

        adminUser = new Usuario();
        adminUser.setId(1);
        adminUser.setUsername("superadmin");
        adminUser.setActivo(true);
        adminUser.setRol(rolAdminGlobal);

        targetUser = new Usuario();
        targetUser.setId(10);
        targetUser.setUsername("target.user");
        targetUser.setNombre("Juan");
        targetUser.setApellido("Perez");
        targetUser.setCorreo("juan.perez@test.com");
        targetUser.setActivo(true);
        targetUser.setRol(rolAdminUnidad);
    }

    @Test
    public void testTC01_DarDeBajaUsuario_NonDocente_Success() {
        when(usuarioRepository.findById(10)).thenReturn(Optional.of(targetUser));
        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));
        when(docenteRepository.findById(10)).thenReturn(Optional.empty());
        when(adminGlobalRepository.findById(10)).thenReturn(Optional.empty());
        when(adminUnidadRepository.findById(10)).thenReturn(Optional.empty());
        when(auditorRepository.findById(10)).thenReturn(Optional.empty());

        Map<String, Object> response = usuarioService.darDeBajaUsuario(10, "superadmin");

        assertNotNull(response);
        assertEquals("Usuario dado de baja exitosamente", response.get("message"));

        @SuppressWarnings("unchecked")
        Map<String, Object> usuarioMap = (Map<String, Object>) response.get("usuario");
        assertNotNull(usuarioMap);
        assertEquals(false, usuarioMap.get("activo"));
        assertEquals("target.user", usuarioMap.get("username"));

        assertFalse(targetUser.getActivo());
        verify(usuarioRepository).save(Objects.requireNonNull(targetUser));
        verify(cambioService).registrarCambio(eq("usuarios"), eq("usuario_activo"), eq("true"), eq("false"),
                eq(TipoOperacion.BAJA), eq(adminUser), eq(targetUser), isNull());
        verify(docenteRepository, never()).save(anyDocente());
    }

    @Test
    public void testTC02_DarDeBajaDocente_NoActiveDesignaciones_Success() {
        Docente docente = new Docente();
        docente.setId(20);
        docente.setUsername("docente.test");
        docente.setNombre("Maria");
        docente.setApellido("Gomez");
        docente.setCorreo("maria@test.com");
        docente.setActivo(true);
        docente.setRol(rolDocente);
        docente.setEstado("Activo");
        docente.setDni(12345678L);
        docente.setCuil(20123456783L);

        Designacion finalizada = new Designacion();
        finalizada.setDesignacionId(101);
        finalizada.setUsuarioId(20);
        finalizada.setDesignacionEstadoActual("Finalizada");
        finalizada.setDesignacionFechaFin(LocalDate.now().minusDays(10));

        when(usuarioRepository.findById(20)).thenReturn(Optional.of(docente));
        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));
        when(docenteRepository.findById(20)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(20)).thenReturn(List.of(finalizada));

        Map<String, Object> response = usuarioService.darDeBajaUsuario(20, "superadmin");

        assertNotNull(response);
        assertEquals("Usuario dado de baja exitosamente", response.get("message"));

        @SuppressWarnings("unchecked")
        Map<String, Object> usuarioMap = (Map<String, Object>) response.get("usuario");
        assertEquals(false, usuarioMap.get("activo"));
        assertEquals("Inactivo", usuarioMap.get("estado"));

        assertFalse(docente.getActivo());
        assertEquals("Inactivo", docente.getEstado());

        verify(usuarioRepository).save(Objects.requireNonNull(docente));
        verify(docenteRepository).save(Objects.requireNonNull(docente));
        verify(cambioService).registrarCambio(eq("usuarios"), eq("usuario_activo"), eq("true"), eq("false"),
                eq(TipoOperacion.BAJA), eq(adminUser), eq(docente), isNull());
        verify(cambioService).registrarCambio(eq("docentes"), eq("docente_estado"), eq("Activo"), eq("Inactivo"),
                eq(TipoOperacion.BAJA), eq(adminUser), eq(docente), isNull());
    }

    @Test
    public void testTC03_DarDeBajaDocente_WithActiveDesignacion_ThrowsConflict() {
        Docente docente = new Docente();
        docente.setId(25);
        docente.setUsername("docente.activo");
        docente.setActivo(true);
        docente.setRol(rolDocente);
        docente.setEstado("Activo");

        Designacion activa = new Designacion();
        activa.setDesignacionId(102);
        activa.setUsuarioId(25);
        activa.setDesignacionEstadoActual("Vigente");
        activa.setDesignacionFechaFin(LocalDate.now().plusMonths(3));

        when(usuarioRepository.findById(25)).thenReturn(Optional.of(docente));
        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));
        when(docenteRepository.findById(25)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(25)).thenReturn(List.of(activa));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.darDeBajaUsuario(25, "superadmin"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("posee cargos vigentes"));
        verify(usuarioRepository, never()).save(anyUsuario());
        verify(cambioService, never()).registrarCambio(any(), any(), any(), any(), any());
    }

    @Test
    public void testTC04_DarDeBajaUsuario_NotFound_Throws404() {
        when(usuarioRepository.findById(99999)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.darDeBajaUsuario(99999, "superadmin"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("Usuario no encontrado"));
    }

    @Test
    public void testTC05_DarDeBajaUsuario_AlreadyInactive_ThrowsBadRequest() {
        targetUser.setActivo(false);

        when(usuarioRepository.findById(30)).thenReturn(Optional.of(targetUser));
        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.darDeBajaUsuario(30, "superadmin"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("ya se encuentra inactivo"));
        verify(usuarioRepository, never()).save(anyUsuario());
    }

    @Test
    public void testTC06_DarDeBajaUsuario_SelfDecommission_ThrowsBadRequest() {
        when(usuarioRepository.findById(1)).thenReturn(Optional.of(adminUser));
        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.darDeBajaUsuario(1, "superadmin"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("No puede darse de baja a sí mismo"));
        verify(usuarioRepository, never()).save(anyUsuario());
    }

    @Test
    public void testTC07_DarDeBajaDocente_DesignacionWithoutEndDate_TreatedAsActive() {
        Docente docente = new Docente();
        docente.setId(26);
        docente.setUsername("docente.sinfin");
        docente.setActivo(true);
        docente.setRol(rolDocente);
        docente.setEstado("Activo");

        Designacion activaIndefinida = new Designacion();
        activaIndefinida.setDesignacionId(103);
        activaIndefinida.setUsuarioId(26);
        activaIndefinida.setDesignacionEstadoActual("Regular");
        activaIndefinida.setDesignacionFechaFin(null); // No end date

        when(usuarioRepository.findById(26)).thenReturn(Optional.of(docente));
        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));
        when(docenteRepository.findById(26)).thenReturn(Optional.of(docente));
        when(designacionRepository.findByUsuarioId(26)).thenReturn(List.of(activaIndefinida));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.darDeBajaUsuario(26, "superadmin"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(Objects.requireNonNull(ex.getReason()).contains("posee cargos vigentes"));
    }

    @Test
    public void testObtenerPerfilActual_AdminUnidad_Success() {
        com.atlas.atlas_backend.unidad.TipoUnidad tipoUnidad = new com.atlas.atlas_backend.unidad.TipoUnidad();
        tipoUnidad.setTipoUnidadId(1);
        tipoUnidad.setTipoUnidadNombre("Departamento");

        com.atlas.atlas_backend.unidad.Unidad unidad = new com.atlas.atlas_backend.unidad.Unidad();
        unidad.setUnidadId(3);
        unidad.setUnidadNombre("Historia");
        unidad.setTipoUnidad(tipoUnidad);

        AdminUnidad au = new AdminUnidad();
        au.setId(12);
        au.setUsername("f.rojas");
        au.setNombre("Francesca");
        au.setApellido("Rojas");
        au.setCorreo("f.rojas@unsj.edu");
        au.setActivo(true);
        au.setRol(rolAdminUnidad);
        au.setCargoNombre(CargoAdminUnidad.VICEDIRECTOR);
        au.setUnidad(unidad);
        au.setFechaCreacion(LocalDate.of(2026, 8, 26));
        au.setTelefonosUsuario(List.of("+54 264 6639848", "+54 264 8964831"));

        when(usuarioRepository.findByUsername("f.rojas")).thenReturn(Optional.of(au));
        when(adminGlobalRepository.findById(12)).thenReturn(Optional.empty());
        when(adminUnidadRepository.findById(12)).thenReturn(Optional.of(au));
        when(auditorRepository.findById(12)).thenReturn(Optional.empty());
        when(docenteRepository.findById(12)).thenReturn(Optional.empty());

        Map<String, Object> perfil = usuarioService.obtenerPerfilActual("f.rojas");

        assertEquals(12, perfil.get("id"));
        assertEquals("f.rojas", perfil.get("username"));
        assertEquals("Francesca", perfil.get("nombre"));
        assertEquals("Rojas", perfil.get("apellido"));
        assertEquals("f.rojas@unsj.edu", perfil.get("correo"));
        assertEquals("f.rojas@unsj.edu", perfil.get("emailInstitucional"));
        assertEquals(List.of("+54 264 6639848", "+54 264 8964831"), perfil.get("telefonos"));
        assertEquals("ADMIN_UNIDAD", perfil.get("rol"));
        assertEquals("VICEDIRECTOR", perfil.get("cargoNombre"));
        assertEquals("2026-08-26", perfil.get("fechaIngreso"));
        assertEquals(3, perfil.get("unidadId"));
        assertEquals("Historia", perfil.get("unidadNombre"));
        assertEquals("Departamento", perfil.get("tipoUnidadNombre"));
    }

    @Test
    public void testObtenerPerfilActual_NotFound_Throws404() {
        when(usuarioRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.obtenerPerfilActual("ghost"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    public void testConsultarHistorialUsuarios_AdminGlobal_MapeaEstadosCargosYUltimoAccesoNull() {
        Rol rolAuditor = new Rol();
        rolAuditor.setId(3);
        rolAuditor.setNombre("Auditor");

        Unidad unidad1 = new Unidad();
        unidad1.setUnidadId(1);
        unidad1.setUnidadNombre("Informática");

        AdminGlobal ag = new AdminGlobal();
        ag.setId(100);
        ag.setUsername("ag.user");
        ag.setApellido("Lopez");
        ag.setNombre("Ana");
        ag.setActivo(true);
        ag.setRol(rolAdminGlobal);
        ag.setCargoNombre(CargoAdminGlobal.DIRECCION_DE_PERSONAL);
        ag.setFechaCreacion(LocalDate.of(2026, 5, 10));
        ag.setUltimoAcceso(LocalDateTime.of(2026, 5, 11, 10, 30));

        AdminUnidad au = new AdminUnidad();
        au.setId(101);
        au.setUsername("au.user");
        au.setApellido("Gomez");
        au.setNombre("Luis");
        au.setActivo(false);
        au.setRol(rolAdminUnidad);
        au.setCargoNombre(CargoAdminUnidad.DIRECTOR);
        au.setUnidad(unidad1);
        au.setFechaCreacion(LocalDate.of(2026, 5, 9));
        au.setUltimoAcceso(null);

        Auditor aud = new Auditor();
        aud.setId(102);
        aud.setUsername("aud.user");
        aud.setApellido("Diaz");
        aud.setNombre("Clara");
        aud.setActivo(true);
        aud.setRol(rolAuditor);
        aud.setCargoNombre(CargoAuditor.DECANO);
        aud.setFechaCreacion(LocalDate.of(2026, 5, 8));
        aud.setUltimoAcceso(null);

        Docente docLic = new Docente();
        docLic.setId(103);
        docLic.setUsername("doc.lic");
        docLic.setApellido("Perez");
        docLic.setNombre("Juan");
        docLic.setActivo(true);
        docLic.setRol(rolDocente);
        docLic.setEstado("Activo");
        docLic.setFechaCreacion(LocalDate.of(2026, 5, 7));

        Docente docBaja = new Docente();
        docBaja.setId(104);
        docBaja.setUsername("doc.baja");
        docBaja.setApellido("Ruiz");
        docBaja.setNombre("Sofia");
        docBaja.setActivo(false);
        docBaja.setRol(rolDocente);
        docBaja.setEstado("Inactivo");
        docBaja.setFechaCreacion(LocalDate.of(2026, 5, 6));

        Docente docSinCargo = new Docente();
        docSinCargo.setId(105);
        docSinCargo.setUsername("doc.nuevo");
        docSinCargo.setApellido("Vera");
        docSinCargo.setNombre("Diego");
        docSinCargo.setActivo(true);
        docSinCargo.setRol(rolDocente);
        docSinCargo.setEstado("Licencia");
        docSinCargo.setFechaCreacion(LocalDate.of(2026, 5, 5));

        Designacion desActiva1 = new Designacion();
        desActiva1.setDesignacionId(201);
        desActiva1.setUsuarioId(103);
        desActiva1.setDesignacionEstadoActual("Licencia");
        desActiva1.setDesignacionFechaInicio(LocalDate.of(2025, 1, 1));
        desActiva1.setDesignacionFechaFin(LocalDate.now().plusMonths(6));

        Designacion desActiva2 = new Designacion();
        desActiva2.setDesignacionId(202);
        desActiva2.setUsuarioId(103);
        desActiva2.setDesignacionEstadoActual("Activo");
        desActiva2.setDesignacionFechaInicio(LocalDate.of(2025, 6, 1));
        desActiva2.setDesignacionFechaFin(null);

        Designacion desHistorica = new Designacion();
        desHistorica.setDesignacionId(203);
        desHistorica.setUsuarioId(104);
        desHistorica.setDesignacionEstadoActual("Finalizada");
        desHistorica.setDesignacionFechaInicio(LocalDate.of(2023, 3, 1));
        desHistorica.setDesignacionFechaFin(LocalDate.of(2024, 12, 31));

        Categoria catTitular = new Categoria();
        catTitular.setCategoriaId(1);
        catTitular.setCategoriaNombre("Titular");

        Categoria catAdjunto = new Categoria();
        catAdjunto.setCategoriaId(2);
        catAdjunto.setCategoriaNombre("Adjunto");

        Cargo cargo1 = new Cargo();
        cargo1.setId(301);
        cargo1.setDesignacion(desActiva1);
        cargo1.setCategoria(catTitular);
        cargo1.setUnidad(unidad1);
        cargo1.setEstado("Licencia");

        Cargo cargo2 = new Cargo();
        cargo2.setId(302);
        cargo2.setDesignacion(desActiva2);
        cargo2.setCategoria(catAdjunto);
        cargo2.setUnidad(unidad1);
        cargo2.setEstado("Asignado");

        Cargo cargoHist = new Cargo();
        cargoHist.setId(303);
        cargoHist.setDesignacion(desHistorica);
        cargoHist.setCategoria(catAdjunto);
        cargoHist.setUnidad(unidad1);
        cargoHist.setEstado("Dado de baja");

        Licencia licActiva = new Licencia();
        licActiva.setId(401);
        licActiva.setDesignacion(desActiva1);
        licActiva.setFechaInicio(LocalDate.now().minusDays(2));
        licActiva.setFechaFin(LocalDate.now().plusDays(5));
        licActiva.setEstado("APROBADA");

        List<Usuario> pageUsers = List.of(ag, au, aud, docLic, docBaja, docSinCargo);
        Pageable pageable = PageRequest.of(0, 20);

        when(usuarioRepository.findByUsername("superadmin")).thenReturn(Optional.of(adminUser));
        when(usuarioRepository.findHistorialUsuarios(isNull(), isNull(), isNull(), eq(1), any(LocalDate.class), eq(pageable)))
                .thenReturn(new PageImpl<>(Objects.requireNonNull(pageUsers), Objects.requireNonNull(pageable),
                        pageUsers.size()));
        when(adminGlobalRepository.findCargoNombresByIds(anyList()))
                .thenReturn(List.<Object[]>of(new Object[] { 100, CargoAdminGlobal.DIRECCION_DE_PERSONAL }));
        when(adminUnidadRepository.findHistorialInfoByIds(anyList()))
                .thenReturn(List.<Object[]>of(new Object[] { 101, CargoAdminUnidad.DIRECTOR, "Informática" }));
        when(auditorRepository.findCargoNombresByIds(anyList()))
                .thenReturn(List.<Object[]>of(new Object[] { 102, CargoAuditor.DECANO }));
        when(docenteRepository.findHistorialEstadosByIds(anyList()))
                .thenReturn(List.<Object[]>of(
                        new Object[] { 103, "Activo" },
                        new Object[] { 104, "Inactivo" },
                        new Object[] { 105, "Licencia" }));
        when(designacionRepository.findByUsuarioIdIn(anyList())).thenReturn(List.of(desActiva1, desActiva2, desHistorica));
        when(cargoRepository.findByDesignacionDesignacionIdIn(anyList())).thenReturn(List.of(cargo1, cargo2, cargoHist));
        when(licenciaRepository.findByDesignacionDesignacionIdIn(anyList())).thenReturn(List.of(licActiva));

        Page<UsuarioHistorialDTO> result = usuarioService.consultarHistorialUsuarios(
                null, null, null, 1, pageable, "superadmin");

        assertEquals(6, result.getTotalElements());

        UsuarioHistorialDTO dtoAg = result.getContent().get(0);
        assertEquals("Lopez, Ana", dtoAg.getApellidoYNombre());
        assertEquals("Activo", dtoAg.getEstado());
        assertEquals("Dirección de Personal", dtoAg.getCargo());
        assertNull(dtoAg.getUnidad());
        assertEquals(LocalDateTime.of(2026, 5, 11, 10, 30), dtoAg.getUltimoAcceso());

        UsuarioHistorialDTO dtoAu = result.getContent().get(1);
        assertEquals("Gomez, Luis", dtoAu.getApellidoYNombre());
        assertEquals("Dado de baja", dtoAu.getEstado());
        assertEquals("Director", dtoAu.getCargo());
        assertEquals("Informática", dtoAu.getUnidad());
        assertNull(dtoAu.getUltimoAcceso());

        UsuarioHistorialDTO dtoAud = result.getContent().get(2);
        assertEquals("Diaz, Clara", dtoAud.getApellidoYNombre());
        assertEquals("Activo", dtoAud.getEstado());
        assertEquals("Decano", dtoAud.getCargo());
        assertNull(dtoAud.getUnidad());

        UsuarioHistorialDTO dtoDocLic = result.getContent().get(3);
        assertEquals("Perez, Juan", dtoDocLic.getApellidoYNombre());
        assertEquals("De licencia", dtoDocLic.getEstado());
        assertEquals("Titular, Adjunto", dtoDocLic.getCargo());
        assertEquals("Informática", dtoDocLic.getUnidad());

        UsuarioHistorialDTO dtoDocBaja = result.getContent().get(4);
        assertEquals("Ruiz, Sofia", dtoDocBaja.getApellidoYNombre());
        assertEquals("Dado de baja", dtoDocBaja.getEstado());
        assertEquals("Adjunto", dtoDocBaja.getCargo());
        assertEquals("Informática", dtoDocBaja.getUnidad());

        UsuarioHistorialDTO dtoDocSinCargo = result.getContent().get(5);
        assertEquals("Vera, Diego", dtoDocSinCargo.getApellidoYNombre());
        assertEquals("De licencia", dtoDocSinCargo.getEstado());
        assertNull(dtoDocSinCargo.getCargo());
        assertNull(dtoDocSinCargo.getUnidad());
    }

    @Test
    public void testConsultarHistorialUsuarios_Auditor_PermiteAlcanceGlobalYFiltroUnidad() {
        Rol rolAuditor = new Rol();
        rolAuditor.setId(3);
        rolAuditor.setNombre("AUDITOR");

        Usuario auditorUser = new Usuario();
        auditorUser.setId(30);
        auditorUser.setUsername("auditor.user");
        auditorUser.setActivo(true);
        auditorUser.setRol(rolAuditor);

        Pageable pageable = PageRequest.of(0, 20);
        when(usuarioRepository.findByUsername("auditor.user")).thenReturn(Optional.of(auditorUser));
        when(usuarioRepository.findHistorialUsuarios(eq("Perez"), eq("DOCENTE"), eq("Dado de baja"), eq(5), any(LocalDate.class), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        Page<UsuarioHistorialDTO> result = usuarioService.consultarHistorialUsuarios(
                "  Perez ", "docente", "dado de baja", 5, pageable, "auditor.user");

        assertTrue(result.isEmpty());
        verify(usuarioRepository).findHistorialUsuarios(eq("Perez"), eq("DOCENTE"), eq("Dado de baja"), eq(5), any(LocalDate.class), eq(pageable));
    }

    @Test
    public void testConsultarHistorialUsuarios_AdminUnidad_FuerzaSuUnidadEIgnoraRequestUnidadId() {
        Unidad unidadPropia = new Unidad();
        unidadPropia.setUnidadId(7);
        unidadPropia.setUnidadNombre("Matemática");

        AdminUnidad authAdminUnidad = new AdminUnidad();
        authAdminUnidad.setId(50);
        authAdminUnidad.setUsername("admin.mat");
        authAdminUnidad.setActivo(true);
        authAdminUnidad.setRol(rolAdminUnidad);
        authAdminUnidad.setUnidad(unidadPropia);

        Pageable pageable = PageRequest.of(0, 20);
        when(usuarioRepository.findByUsername("admin.mat")).thenReturn(Optional.of(authAdminUnidad));
        when(adminUnidadRepository.findUnidadIdByUsuarioId(50)).thenReturn(Optional.of(7));
        when(usuarioRepository.findHistorialUsuarios(isNull(), isNull(), isNull(), eq(7), any(LocalDate.class), eq(pageable)))
                .thenReturn(Page.empty(pageable));

        Page<UsuarioHistorialDTO> result = usuarioService.consultarHistorialUsuarios(
                null, null, null, 999, pageable, "admin.mat");

        assertTrue(result.isEmpty());
        verify(usuarioRepository).findHistorialUsuarios(isNull(), isNull(), isNull(), eq(7), any(LocalDate.class), eq(pageable));
    }

    @Test
    public void testConsultarHistorialUsuarios_AdminUnidadSinUnidad_RetornaPaginaVacia() {
        AdminUnidad authSinUnidad = new AdminUnidad();
        authSinUnidad.setId(51);
        authSinUnidad.setUsername("admin.sinunidad");
        authSinUnidad.setActivo(true);
        authSinUnidad.setRol(rolAdminUnidad);
        authSinUnidad.setUnidad(null);

        Pageable pageable = PageRequest.of(0, 20);
        when(usuarioRepository.findByUsername("admin.sinunidad")).thenReturn(Optional.of(authSinUnidad));
        when(adminUnidadRepository.findUnidadIdByUsuarioId(51)).thenReturn(Optional.empty());

        Page<UsuarioHistorialDTO> result = usuarioService.consultarHistorialUsuarios(
                null, null, null, 2, pageable, "admin.sinunidad");

        assertTrue(result.isEmpty());
        verify(usuarioRepository, never()).findHistorialUsuarios(any(), any(), any(), any(), any(), any());
    }

    @Test
    public void testConsultarHistorialUsuarios_Docente_ThrowsForbidden() {
        Usuario docUser = new Usuario();
        docUser.setId(60);
        docUser.setUsername("docente.user");
        docUser.setActivo(true);
        docUser.setRol(rolDocente);

        when(usuarioRepository.findByUsername("docente.user")).thenReturn(Optional.of(docUser));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> usuarioService.consultarHistorialUsuarios(null, null, null, null, PageRequest.of(0, 20), "docente.user"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }
}
