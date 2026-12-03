package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminGlobal;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.Auditor;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings("null")
class TramiteServiceTest {

    @Mock
    private TramiteRepository tramiteRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    private TramiteService tramiteService;

    @BeforeEach
    void setUp() {
        tramiteService = new TramiteService(tramiteRepository, usuarioRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registrarTramite_ConMetadataCompleta_PersisteTramite() {
        Usuario resp = new Usuario();
        resp.setId(1);
        resp.setUsername("admin1");

        Docente docente = new Docente();
        docente.setId(10);
        docente.setNombre("Juan");
        docente.setApellido("Perez");

        Unidad unidad = new Unidad();
        unidad.setUnidadId(2);

        when(tramiteRepository.save(any(Tramite.class))).thenAnswer(inv -> inv.getArgument(0));

        Tramite result = tramiteService.registrarTramite(
                TipoTramite.DESIGNACION,
                EstadoTramite.VIGENTE,
                docente,
                unidad,
                resp,
                55,
                "RES-123/26",
                "Registro de designación");

        assertNotNull(result);
        ArgumentCaptor<Tramite> captor = ArgumentCaptor.forClass(Tramite.class);
        verify(tramiteRepository).save(captor.capture());

        Tramite saved = captor.getValue();
        assertEquals(TipoTramite.DESIGNACION, saved.getTipoTramite());
        assertEquals(EstadoTramite.VIGENTE, saved.getEstado());
        assertNotNull(saved.getFechaHora());
        assertEquals(docente, saved.getDocente());
        assertEquals(unidad, saved.getUnidad());
        assertEquals(resp, saved.getUsuarioResponsable());
        assertEquals(55, saved.getEntidadReferenciaId());
        assertEquals("RES-123/26", saved.getNroResolucion());
        assertEquals("Registro de designación", saved.getDescripcion());
    }

    @Test
    void registrarTramite_TruncaResolucionYDescripcionLargas() {
        Usuario resp = new Usuario();
        resp.setId(1);
        Docente docente = new Docente();
        docente.setId(10);

        String longRes = "R".repeat(50);
        String longDesc = "D".repeat(300);

        when(tramiteRepository.save(any(Tramite.class))).thenAnswer(inv -> inv.getArgument(0));

        Tramite saved = tramiteService.registrarTramite(
                TipoTramite.MODIFICACION_DATOS, null, docente, null, resp, 10, longRes, longDesc);

        assertEquals(EstadoTramite.REGISTRADO, saved.getEstado());
        assertEquals(30, saved.getNroResolucion().length());
        assertEquals(255, saved.getDescripcion().length());
    }

    @Test
    void registrarTramite_SinUsuarioNiDocente_NoPersiste() {
        Tramite result = tramiteService.registrarTramite(
                TipoTramite.LICENCIA, EstadoTramite.VIGENTE, null, null, null, 1, null, null);

        assertNull(result);
        verify(tramiteRepository, never()).save(any());
    }

    @Test
    void actualizarEstado_ActualizaRegistrosCoincidentes() {
        Tramite t = new Tramite();
        t.setId(1);
        t.setTipoTramite(TipoTramite.LICENCIA);
        t.setEntidadReferenciaId(42);
        t.setEstado(EstadoTramite.VIGENTE);

        when(tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(TipoTramite.LICENCIA, 42))
                .thenReturn(List.of(t));

        tramiteService.actualizarEstado(TipoTramite.LICENCIA, 42, EstadoTramite.FINALIZADO);

        assertEquals(EstadoTramite.FINALIZADO, t.getEstado());
        verify(tramiteRepository).saveAll(List.of(t));
    }

    @Test
    void consultarHistorial_RangoFechasInvalido_Lanza400() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                tramiteService.consultarHistorial(
                        null, null, null, null,
                        LocalDate.of(2026, 6, 30),
                        LocalDate.of(2026, 1, 1),
                        null, null,
                        PageRequest.of(0, 20)));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void consultarHistorial_Auditor_MapeaRespuestaYOrdenPorDefecto() {
        Auditor auditor = new Auditor();
        auditor.setId(5);
        auditor.setUsername("auditor1");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("auditor1", "pass", List.of()));
        when(usuarioRepository.findByUsername("auditor1")).thenReturn(Optional.of(auditor));

        Usuario resp = new AdminGlobal();
        resp.setId(1);
        resp.setUsername("admin");
        resp.setNombre("Ana");
        resp.setApellido("Gomez");

        Docente docente = new Docente();
        docente.setId(10);
        docente.setNombre("Juan");
        docente.setApellido("Perez");

        Unidad unidad = new Unidad();
        unidad.setUnidadId(3);

        Tramite tramite = new Tramite();
        tramite.setId(100);
        tramite.setTipoTramite(TipoTramite.DESIGNACION);
        tramite.setEstado(EstadoTramite.VIGENTE);
        tramite.setFechaHora(LocalDateTime.of(2026, 5, 1, 10, 30));
        tramite.setUsuarioResponsable(resp);
        tramite.setDocente(docente);
        tramite.setUnidad(unidad);
        tramite.setNroResolucion("RES-123/26");
        tramite.setDescripcion("Registro de designación");

        when(tramiteRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(tramite)));

        Page<TramiteResponseDTO> result = tramiteService.consultarHistorial(
                null, null, null, null, null, null, null, null, PageRequest.of(0, 20));

        assertEquals(1, result.getTotalElements());
        TramiteResponseDTO dto = result.getContent().get(0);
        assertEquals(100, dto.getId());
        assertEquals("DESIGNACION", dto.getTipoTramite());
        assertEquals("VIGENTE", dto.getEstado());
        assertEquals(10, dto.getDocenteId());
        assertEquals("Perez, Juan", dto.getDocenteNombreCompleto());
        assertEquals(3, dto.getUnidadId());
        assertEquals("RES-123/26", dto.getNroResolucion());
        assertEquals("admin", dto.getUsuarioResponsable().getUsername());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(tramiteRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Sort sort = pageableCaptor.getValue().getSort();
        assertEquals(Sort.Direction.DESC, sort.getOrderFor("fechaHora").getDirection());
        assertEquals(Sort.Direction.DESC, sort.getOrderFor("id").getDirection());
    }

    @Test
    @SuppressWarnings("unchecked")
    void consultarHistorial_AdminUnidad_AplicaScopeDeUnidad() {
        Unidad unidad = new Unidad();
        unidad.setUnidadId(7);

        AdminUnidad adminUnidad = new AdminUnidad();
        adminUnidad.setId(2);
        adminUnidad.setUsername("admin_u7");
        adminUnidad.setUnidad(unidad);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin_u7", "pass", List.of()));
        when(usuarioRepository.findByUsername("admin_u7")).thenReturn(Optional.of(adminUnidad));
        when(tramiteRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        Page<TramiteResponseDTO> result = tramiteService.consultarHistorial(
                null, null, null, null, null, null, null, 99, PageRequest.of(0, 20));

        assertTrue(result.isEmpty());
        verify(tramiteRepository).findAll(any(Specification.class), any(Pageable.class));
    }
}
