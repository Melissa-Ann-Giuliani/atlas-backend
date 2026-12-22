package com.atlas.atlas_backend.renuncia;

import com.atlas.atlas_backend.archivo.Archivo;
import com.atlas.atlas_backend.archivo.ArchivoService;
import com.atlas.atlas_backend.caracter.Caracter;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.categoria.Categoria;
import com.atlas.atlas_backend.dedicacion.Dedicacion;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.licencia.Licencia;
import com.atlas.atlas_backend.licencia.LicenciaRepository;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.Tramite;
import com.atlas.atlas_backend.tramite.TramiteRepository;
import com.atlas.atlas_backend.tramite.TramiteService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("null")
class RenunciaServiceTest {

    @Mock
    private RenunciaRepository renunciaRepository;
    @Mock
    private MotivoRenunciaRepository motivoRenunciaRepository;
    @Mock
    private DocenteRepository docenteRepository;
    @Mock
    private DesignacionRepository designacionRepository;
    @Mock
    private CargoRepository cargoRepository;
    @Mock
    private LicenciaRepository licenciaRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private AdminUnidadRepository adminUnidadRepository;
    @Mock
    private ArchivoService archivoService;
    @Mock
    private TramiteService tramiteService;
    @Mock
    private TramiteRepository tramiteRepository;

    private RenunciaService renunciaService;
    private RenunciaEffectiveService renunciaEffectiveService;

    @BeforeEach
    void setUp() {
        renunciaService = new RenunciaService(
                renunciaRepository,
                motivoRenunciaRepository,
                docenteRepository,
                designacionRepository,
                cargoRepository,
                licenciaRepository,
                usuarioRepository,
                adminUnidadRepository,
                archivoService,
                tramiteService,
                tramiteRepository);
        renunciaEffectiveService = new RenunciaEffectiveService(renunciaRepository, renunciaService);
    }

    private Usuario buildAdminGlobal() {
        Rol rol = new Rol();
        rol.setId(1);
        rol.setNombre("ADMIN_GLOBAL");
        Usuario admin = new Usuario();
        admin.setId(100);
        admin.setUsername("admin");
        admin.setNombre("Laura");
        admin.setApellido("Gomez");
        admin.setRol(rol);
        return admin;
    }

    private AdminUnidad buildAdminUnidad(int id, String username, Unidad unidad) {
        Rol rol = new Rol();
        rol.setId(2);
        rol.setNombre("Admin de unidad");
        AdminUnidad admin = new AdminUnidad();
        admin.setId(id);
        admin.setUsername(username);
        admin.setNombre("Carlos");
        admin.setApellido("Lopez");
        admin.setRol(rol);
        admin.setUnidad(unidad);
        return admin;
    }

    private Docente buildDocente(int id, String username, String estado) {
        Rol rol = new Rol();
        rol.setId(3);
        rol.setNombre("Docente");
        Docente doc = new Docente();
        doc.setId(id);
        doc.setUsername(username);
        doc.setNombre("Juan");
        doc.setApellido("Perez");
        doc.setLegajo(1001);
        doc.setDni(30111222L);
        doc.setCuil(20301112221L);
        doc.setEmailInstitucional("jperez@atlas.edu");
        doc.setEstado(estado);
        doc.setRol(rol);
        return doc;
    }

    private Unidad buildUnidad(int id, String nombre) {
        Unidad u = new Unidad();
        u.setUnidadId(id);
        u.setUnidadNombre(nombre);
        return u;
    }

    private Designacion buildDesignacion(int id, int docenteId, String estado, LocalDate inicio) {
        Designacion des = new Designacion();
        des.setDesignacionId(id);
        des.setDesignacionNumeroResolucion("DES-100/2025");
        des.setDesignacionFechaInicio(inicio);
        des.setDesignacionEstadoActual(estado);
        des.setUsuarioId(docenteId);
        return des;
    }

    private Cargo buildCargo(int id, long codigo, Designacion des, Unidad unidad) {
        Cargo cargo = new Cargo();
        cargo.setId(id);
        cargo.setCodigo(codigo);
        cargo.setEstado("Asignado");
        cargo.setDesignacion(des);
        cargo.setUnidad(unidad);
        Categoria cat = new Categoria();
        cat.setCategoriaNombre("Titular");
        cargo.setCategoria(cat);
        Dedicacion ded = new Dedicacion();
        ded.setDedicacionNombre("Exclusiva");
        cargo.setDedicacion(ded);
        Caracter car = new Caracter();
        car.setCaracterNombre("Efectivo");
        cargo.setCaracter(car);
        return cargo;
    }

    private MotivoRenuncia buildMotivo(int id, String nombre) {
        MotivoRenuncia m = new MotivoRenuncia();
        m.setId(id);
        m.setNombre(nombre);
        return m;
    }

    @Test
    void registrarRenuncia_EfectivaInmediata_AplicaEfectosYGuardaAdjuntosYTramite() throws Exception {
        Usuario admin = buildAdminGlobal();
        Docente docente = buildDocente(10, "jperez", "Activo");
        Unidad unidad = buildUnidad(1, "Matemática");
        Designacion des = buildDesignacion(5, 10, "Activo", LocalDate.of(2025, 1, 1));
        Cargo cargo = buildCargo(50, 5001L, des, unidad);
        MotivoRenuncia motivo = buildMotivo(1, "Renuncia explícita");

        Licencia licenciaActiva = new Licencia();
        licenciaActiva.setId(77);
        licenciaActiva.setDesignacion(des);
        licenciaActiva.setEstado("APROBADA");
        licenciaActiva.setFechaInicio(LocalDate.now().minusDays(5));

        RenunciaCreateRequest req = new RenunciaCreateRequest();
        req.setDocenteId(10);
        req.setDesignacionId(5);
        req.setMotivoId(1);
        req.setFechaEfectiva(LocalDate.now());
        req.setNroResolucion("RES-900/2026");
        req.setObservaciones("Renuncia voluntaria");
        req.setEsParteNovedades(false);

        MockMultipartFile file = new MockMultipartFile(
                "archivos", "nota.pdf", "application/pdf", "pdf-bytes".getBytes());
        Archivo savedArchivo = new Archivo();
        savedArchivo.setArchivoId(1);
        savedArchivo.setNombreOriginal("nota.pdf");
        savedArchivo.setNombreEncriptado("uuid.pdf");
        savedArchivo.setTamano(9L);
        savedArchivo.setTipoContenido("application/pdf");
        savedArchivo.setFechaSubida(LocalDateTime.now());

        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(5)).thenReturn(Optional.of(des));
        when(renunciaRepository.existsByDesignacionDesignacionId(5)).thenReturn(false);
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of(cargo));
        when(motivoRenunciaRepository.findById(1)).thenReturn(Optional.of(motivo));
        when(renunciaRepository.save(any(Renuncia.class))).thenAnswer(inv -> {
            Renuncia r = inv.getArgument(0);
            r.setId(42);
            return r;
        });
        when(archivoService.guardarArchivo(file, "RENUNCIA", 42)).thenReturn(savedArchivo);
        when(licenciaRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of(licenciaActiva));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of(des));
        Tramite tramite = new Tramite();
        tramite.setFechaHora(LocalDateTime.now());
        when(tramiteService.registrarTramite(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(tramite);

        RenunciaDetailDTO result = renunciaService.registrarRenuncia(req, List.of(file), "admin");

        assertEquals(42, result.getRenunciaId());
        assertEquals(Renuncia.ESTADO_EFECTIVA, result.getEstado());
        assertEquals("RES-900/2026", result.getNroResolucion());
        assertEquals("Renunciada", des.getDesignacionEstadoActual());
        assertEquals(req.getFechaEfectiva(), des.getDesignacionFechaFin());
        assertEquals("Libre", cargo.getEstado());
        assertNull(cargo.getDesignacion());
        assertEquals("FINALIZADA", licenciaActiva.getEstado());
        assertEquals(req.getFechaEfectiva(), licenciaActiva.getFechaFin());
        assertEquals("Inactivo", docente.getEstado());
        assertEquals(1, result.getCargosDetalle().size());
        assertEquals(1, result.getDocumentacionAdjunta().size());
        assertEquals("Gomez, Laura", result.getRegistradoPorNombre());

        verify(tramiteService).registrarTramite(
                eq(TipoTramite.RENUNCIA),
                eq(EstadoTramite.FINALIZADO),
                eq(docente),
                eq(unidad),
                eq(admin),
                eq(42),
                eq("RES-900/2026"),
                contains("Renuncia explícita"));
        verify(tramiteService).actualizarEstado(TipoTramite.LICENCIA, 77, EstadoTramite.FINALIZADO);
    }

    @Test
    void registrarRenuncia_MotivoBajaYDocenteConOtraDesignacionActiva_MantieneDocenteActivo() {
        Usuario admin = buildAdminGlobal();
        Docente docente = buildDocente(10, "jperez", "Activo");
        Unidad unidad = buildUnidad(1, "Matemática");
        Designacion des1 = buildDesignacion(5, 10, "Activo", LocalDate.of(2025, 1, 1));
        Designacion des2 = buildDesignacion(6, 10, "Activo", LocalDate.of(2025, 3, 1));
        Cargo cargo = buildCargo(50, 5001L, des1, unidad);
        MotivoRenuncia motivoBaja = buildMotivo(3, "Baja por falta de financiamiento");

        RenunciaCreateRequest req = new RenunciaCreateRequest();
        req.setDocenteId(10);
        req.setDesignacionId(5);
        req.setMotivoId(3);
        req.setFechaEfectiva(LocalDate.now());
        req.setNroResolucion("RES-901/2026");

        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(5)).thenReturn(Optional.of(des1));
        when(renunciaRepository.existsByDesignacionDesignacionId(5)).thenReturn(false);
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of(cargo));
        when(motivoRenunciaRepository.findById(3)).thenReturn(Optional.of(motivoBaja));
        when(renunciaRepository.save(any(Renuncia.class))).thenAnswer(inv -> {
            Renuncia r = inv.getArgument(0);
            r.setId(43);
            return r;
        });
        when(licenciaRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of());
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of(des1, des2));

        renunciaService.registrarRenuncia(req, null, "admin");

        assertEquals("Baja", des1.getDesignacionEstadoActual());
        assertEquals("Activo", docente.getEstado());
    }

    @Test
    void registrarRenuncia_ParteNovedadesYLuegoActualizarResolucion_DiferidaYProcesadaPorScheduler() {
        Usuario admin = buildAdminGlobal();
        Docente docente = buildDocente(10, "jperez", "Activo");
        Unidad unidad = buildUnidad(1, "Matemática");
        Designacion des = buildDesignacion(5, 10, "Activo", LocalDate.of(2025, 1, 1));
        Cargo cargo = buildCargo(50, 5001L, des, unidad);
        MotivoRenuncia motivo = buildMotivo(2, "Renuncia por jubilación");

        LocalDate futura = LocalDate.now().plusDays(15);
        RenunciaCreateRequest req = new RenunciaCreateRequest();
        req.setDocenteId(10);
        req.setDesignacionId(5);
        req.setMotivoId(2);
        req.setFechaEfectiva(futura);
        req.setNroResolucion("PN-104/2026");
        req.setEsParteNovedades(true);

        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(5)).thenReturn(Optional.of(des));
        when(renunciaRepository.existsByDesignacionDesignacionId(5)).thenReturn(false);
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of(cargo));
        when(motivoRenunciaRepository.findById(2)).thenReturn(Optional.of(motivo));
        final Renuncia[] stored = new Renuncia[1];
        when(renunciaRepository.save(any(Renuncia.class))).thenAnswer(inv -> {
            Renuncia r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(55);
            }
            stored[0] = r;
            return r;
        });

        RenunciaDetailDTO created = renunciaService.registrarRenuncia(req, null, "admin");
        assertEquals(Renuncia.ESTADO_PARTE_NOVEDADES, created.getEstado());
        assertEquals("Activo", des.getDesignacionEstadoActual());
        assertEquals("Asignado", cargo.getEstado());
        assertEquals("Activo", docente.getEstado());

        // Step 2: Update to official resolution with future date -> RESUELTA (still
        // deferred)
        RenunciaResolucionRequest patchReq = new RenunciaResolucionRequest();
        patchReq.setNroResolucion("RES-450/2026");
        patchReq.setFechaEfectiva(futura);

        when(renunciaRepository.findWithDetailsById(55)).thenReturn(Optional.of(stored[0]));
        when(tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(TipoTramite.RENUNCIA, 55))
                .thenReturn(List.of());
        when(archivoService.obtenerArchivosPorTramite("RENUNCIA", 55)).thenReturn(List.of());

        RenunciaDetailDTO updated = renunciaService.actualizarResolucion(55, patchReq, "admin");
        assertEquals(Renuncia.ESTADO_RESUELTA, updated.getEstado());
        assertEquals("RES-450/2026", updated.getNroResolucion());
        assertEquals("Activo", des.getDesignacionEstadoActual());

        // Step 3: Daily scheduler runs on fechaEfectiva -> EFECTIVA and applies domain
        // effects
        when(renunciaRepository.findByEstadoIgnoreCaseAndFechaEfectivaLessThanEqual(Renuncia.ESTADO_RESUELTA, futura))
                .thenReturn(List.of(stored[0]));
        when(licenciaRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of());
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of(des));

        int count = renunciaEffectiveService.procesarRenunciasEfectivas(futura);
        assertEquals(1, count);
        assertEquals(Renuncia.ESTADO_EFECTIVA, stored[0].getEstado());
        assertEquals("Renunciada", des.getDesignacionEstadoActual());
        assertEquals("Libre", cargo.getEstado());
        assertNull(cargo.getDesignacion());
        assertEquals("Inactivo", docente.getEstado());
    }

    @Test
    void registrarRenuncia_DocenteInactivo_ThrowsBadRequest() {
        Usuario admin = buildAdminGlobal();
        Docente docente = buildDocente(10, "jperez", "Inactivo");

        RenunciaCreateRequest req = new RenunciaCreateRequest();
        req.setDocenteId(10);
        req.setDesignacionId(5);
        req.setMotivoId(1);
        req.setFechaEfectiva(LocalDate.now());
        req.setNroResolucion("RES-1/2026");

        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> renunciaService.registrarRenuncia(req, null, "admin"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(renunciaRepository, never()).save(any());
    }

    @Test
    void registrarRenuncia_DesignacionDuplicada_ThrowsConflict() {
        Usuario admin = buildAdminGlobal();
        Docente docente = buildDocente(10, "jperez", "Activo");
        Designacion des = buildDesignacion(5, 10, "Activo", LocalDate.of(2025, 1, 1));

        RenunciaCreateRequest req = new RenunciaCreateRequest();
        req.setDocenteId(10);
        req.setDesignacionId(5);
        req.setMotivoId(1);
        req.setFechaEfectiva(LocalDate.now());
        req.setNroResolucion("RES-2/2026");

        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(5)).thenReturn(Optional.of(des));
        when(renunciaRepository.existsByDesignacionDesignacionId(5)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> renunciaService.registrarRenuncia(req, null, "admin"));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void registrarRenuncia_AdminUnidadOtraUnidad_ThrowsAccessDenied() {
        Unidad unidadA = buildUnidad(1, "Matemática");
        Unidad unidadB = buildUnidad(2, "Física");
        AdminUnidad adminUnidad = buildAdminUnidad(200, "admin_mat", unidadA);
        Docente docente = buildDocente(10, "jperez", "Activo");
        Designacion des = buildDesignacion(5, 10, "Activo", LocalDate.of(2025, 1, 1));
        Cargo cargoUnitB = buildCargo(50, 5002L, des, unidadB);

        RenunciaCreateRequest req = new RenunciaCreateRequest();
        req.setDocenteId(10);
        req.setDesignacionId(5);
        req.setMotivoId(1);
        req.setFechaEfectiva(LocalDate.now());
        req.setNroResolucion("RES-3/2026");

        when(usuarioRepository.findByUsername("admin_mat")).thenReturn(Optional.of(adminUnidad));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente));
        when(designacionRepository.findById(5)).thenReturn(Optional.of(des));
        when(renunciaRepository.existsByDesignacionDesignacionId(5)).thenReturn(false);
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of(cargoUnitB));

        assertThrows(AccessDeniedException.class,
                () -> renunciaService.registrarRenuncia(req, null, "admin_mat"));
    }

    @Test
    void obtenerDetalle_DocenteNoTitular_ThrowsAccessDenied() {
        Docente otroDocente = buildDocente(99, "otro", "Activo");
        Designacion des = buildDesignacion(5, 10, "Renunciada", LocalDate.of(2025, 1, 1));
        Renuncia renuncia = new Renuncia();
        renuncia.setId(12);
        renuncia.setDesignacion(des);
        renuncia.setEstado(Renuncia.ESTADO_EFECTIVA);

        when(usuarioRepository.findByUsername("otro")).thenReturn(Optional.of(otroDocente));
        when(renunciaRepository.findWithDetailsById(12)).thenReturn(Optional.of(renuncia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of());
        when(tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(TipoTramite.RENUNCIA, 12))
                .thenReturn(List.of());

        assertThrows(AccessDeniedException.class,
                () -> renunciaService.obtenerDetalle(12, "otro"));
    }

    @Test
    void obtenerDetalle_DocenteTitular_ReturnsDetailDTO() {
        Docente titular = buildDocente(10, "jperez", "Inactivo");
        Unidad unidad = buildUnidad(1, "Matemática");
        Designacion des = buildDesignacion(5, 10, "Renunciada", LocalDate.of(2025, 1, 1));
        MotivoRenuncia motivo = buildMotivo(1, "Renuncia explícita");

        Renuncia renuncia = new Renuncia();
        renuncia.setId(12);
        renuncia.setNroResolucion("RES-12/2026");
        renuncia.setEstado(Renuncia.ESTADO_EFECTIVA);
        renuncia.setFecha(LocalDate.of(2026, 6, 1));
        renuncia.setFechaEfectiva(LocalDate.of(2026, 6, 1));
        renuncia.setMotivo(motivo);
        renuncia.setDesignacion(des);

        Tramite tramite = new Tramite();
        tramite.setUnidad(unidad);
        tramite.setUsuarioResponsable(buildAdminGlobal());
        tramite.setFechaHora(LocalDateTime.of(2026, 6, 1, 10, 0));

        when(usuarioRepository.findByUsername("jperez")).thenReturn(Optional.of(titular));
        when(renunciaRepository.findWithDetailsById(12)).thenReturn(Optional.of(renuncia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of());
        when(tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(TipoTramite.RENUNCIA, 12))
                .thenReturn(List.of(tramite));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(titular));
        when(archivoService.obtenerArchivosPorTramite("RENUNCIA", 12)).thenReturn(List.of());

        RenunciaDetailDTO detail = renunciaService.obtenerDetalle(12, "jperez");
        assertEquals(12, detail.getRenunciaId());
        assertEquals("Matemática", detail.getUnidadNombre());
        assertEquals("Gomez, Laura", detail.getRegistradoPorNombre());
        assertEquals("Perez, Juan", detail.getDocenteNombreCompleto());
    }

    @Test
    void obtenerDetalle_AdminUnidadOtraUnidad_ThrowsAccessDenied() {
        Unidad unidadA = buildUnidad(1, "Matemática");
        Unidad unidadB = buildUnidad(2, "Física");
        AdminUnidad adminUnidad = buildAdminUnidad(200, "admin_mat", unidadA);
        Designacion des = buildDesignacion(5, 10, "Renunciada", LocalDate.of(2025, 1, 1));
        Renuncia renuncia = new Renuncia();
        renuncia.setId(12);
        renuncia.setDesignacion(des);
        renuncia.setEstado(Renuncia.ESTADO_EFECTIVA);

        Tramite tramiteUnitB = new Tramite();
        tramiteUnitB.setUnidad(unidadB);

        when(usuarioRepository.findByUsername("admin_mat")).thenReturn(Optional.of(adminUnidad));
        when(renunciaRepository.findWithDetailsById(12)).thenReturn(Optional.of(renuncia));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of());
        when(tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(TipoTramite.RENUNCIA, 12))
                .thenReturn(List.of(tramiteUnitB));

        assertThrows(AccessDeniedException.class,
                () -> renunciaService.obtenerDetalle(12, "admin_mat"));
    }

    @Test
    void listarRenuncias_AdminUnidad_EnforcesUnitScope() {
        Unidad unidadA = buildUnidad(1, "Matemática");
        AdminUnidad adminUnidad = buildAdminUnidad(200, "admin_mat", unidadA);
        Docente doc = buildDocente(10, "jperez", "Inactivo");
        Designacion des = buildDesignacion(5, 10, "Renunciada", LocalDate.of(2025, 1, 1));
        MotivoRenuncia motivo = buildMotivo(1, "Renuncia explícita");

        Renuncia renuncia = new Renuncia();
        renuncia.setId(12);
        renuncia.setNroResolucion("RES-12/2026");
        renuncia.setEstado(Renuncia.ESTADO_EFECTIVA);
        renuncia.setFecha(LocalDate.of(2026, 6, 1));
        renuncia.setFechaEfectiva(LocalDate.of(2026, 6, 1));
        renuncia.setMotivo(motivo);
        renuncia.setDesignacion(des);

        Tramite tramite = new Tramite();
        tramite.setUnidad(unidadA);

        when(usuarioRepository.findByUsername("admin_mat")).thenReturn(Optional.of(adminUnidad));
        when(renunciaRepository.findFiltered(isNull(), isNull(), eq(1), isNull(), isNull(), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(renuncia)));
        when(docenteRepository.findAllById(any())).thenReturn(List.of(doc));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(5))).thenReturn(List.of());
        when(tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(TipoTramite.RENUNCIA, 12))
                .thenReturn(List.of(tramite));

        // Even if caller passes unidadId=999, service enforces admin's unit (1)
        Page<RenunciaListDTO> page = renunciaService.listarRenuncias(
                null, null, 999, null, null, null, PageRequest.of(0, 10), "admin_mat");

        assertEquals(1, page.getTotalElements());
        assertEquals("Matemática", page.getContent().get(0).getUnidadNombre());
        verify(renunciaRepository).findFiltered(isNull(), isNull(), eq(1), isNull(), isNull(), isNull(), any());
    }

    @Test
    void listarRenuncias_FilterByEstadoAndAdminUnidad_NormalizesEstadoAndEnforcesUnitScope() {
        Unidad unidadA = buildUnidad(1, "Matemática");
        AdminUnidad adminUnidad = buildAdminUnidad(200, "admin_mat", unidadA);

        when(usuarioRepository.findByUsername("admin_mat")).thenReturn(Optional.of(adminUnidad));
        when(renunciaRepository.findFiltered(
                isNull(), isNull(), eq(1), eq(Renuncia.ESTADO_PARTE_NOVEDADES), isNull(), isNull(), any()))
                .thenReturn(Page.empty());

        Page<RenunciaListDTO> page = renunciaService.listarRenuncias(
                null, null, 999, " parte_novedades ", null, null, PageRequest.of(0, 1), "admin_mat");

        assertEquals(0, page.getTotalElements());
        verify(renunciaRepository).findFiltered(
                isNull(), isNull(), eq(1), eq(Renuncia.ESTADO_PARTE_NOVEDADES), isNull(), isNull(), any());
    }

    @Test
    void listarRenuncias_InvalidEstado_ThrowsBadRequest() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> renunciaService.listarRenuncias(
                        null, null, null, "PENDIENTE", null, null, PageRequest.of(0, 10), "admin"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("PARTE_NOVEDADES"));
        verify(renunciaRepository, never()).findFiltered(any(), any(), any(), any(), any(), any(), any());
    }
}
