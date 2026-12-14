package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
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
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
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
class AlertaCorreccionServiceTest {

    @Mock
    private AlertaCorreccionRepository alertaCorreccionRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private DocenteRepository docenteRepository;

    @Mock
    private DesignacionRepository designacionRepository;

    @Mock
    private CargoRepository cargoRepository;

    @Mock
    private AdminUnidadRepository adminUnidadRepository;

    @Mock
    private AdminGlobalRepository adminGlobalRepository;

    @Mock
    private EmailService emailService;

    @InjectMocks
    private AlertaCorreccionService service;

    private Docente docente10;
    private Usuario auditor5;
    private AdminGlobal adminGlobal;
    private AdminUnidad adminUnidad1;
    private AdminUnidad adminUnidad2;
    private Unidad unidad1;
    private Unidad unidad2;

    @BeforeEach
    void setUp() {
        Rol rolDocente = new Rol();
        rolDocente.setNombre("DOCENTE");

        Rol rolAuditor = new Rol();
        rolAuditor.setNombre("AUDITOR");

        Rol rolAdminGlobal = new Rol();
        rolAdminGlobal.setNombre("ADMIN_GLOBAL");

        Rol rolAdminUnidad = new Rol();
        rolAdminUnidad.setNombre("ADMIN_UNIDAD");

        unidad1 = new Unidad();
        unidad1.setUnidadId(1);
        unidad1.setUnidadNombre("Departamento de Historia");

        unidad2 = new Unidad();
        unidad2.setUnidadId(2);
        unidad2.setUnidadNombre("Departamento de Geografía");

        docente10 = new Docente();
        docente10.setId(10);
        docente10.setUsername("docente10");
        docente10.setNombre("Juan");
        docente10.setApellido("Perez");
        docente10.setActivo(true);
        docente10.setRol(rolDocente);
        docente10.setLegajo(4500);
        docente10.setDni(30123456L);
        docente10.setCuil(20301234567L);
        docente10.setDomicilio("Av. Libertador 100");
        docente10.setEmailInstitucional("jperez@uni.edu");
        docente10.setFechaIngreso(LocalDate.of(2020, 3, 1));
        docente10.setEstado("Activo");

        auditor5 = new Auditor();
        auditor5.setId(5);
        auditor5.setUsername("auditor5");
        auditor5.setNombre("Maria");
        auditor5.setApellido("Lopez");
        auditor5.setActivo(true);
        auditor5.setRol(rolAuditor);

        adminGlobal = new AdminGlobal();
        adminGlobal.setId(1);
        adminGlobal.setUsername("admin_global");
        adminGlobal.setNombre("Carlos");
        adminGlobal.setApellido("Gomez");
        adminGlobal.setCorreo("admin.global@uni.edu");
        adminGlobal.setActivo(true);
        adminGlobal.setRol(rolAdminGlobal);

        adminUnidad1 = new AdminUnidad();
        adminUnidad1.setId(2);
        adminUnidad1.setUsername("admin_u1");
        adminUnidad1.setNombre("Ana");
        adminUnidad1.setApellido("Ruiz");
        adminUnidad1.setCorreo("admin.u1@uni.edu");
        adminUnidad1.setActivo(true);
        adminUnidad1.setRol(rolAdminUnidad);
        adminUnidad1.setUnidad(unidad1);

        adminUnidad2 = new AdminUnidad();
        adminUnidad2.setId(3);
        adminUnidad2.setUsername("admin_u2");
        adminUnidad2.setNombre("Luis");
        adminUnidad2.setApellido("Diaz");
        adminUnidad2.setCorreo("admin.u2@uni.edu");
        adminUnidad2.setActivo(true);
        adminUnidad2.setRol(rolAdminUnidad);
        adminUnidad2.setUnidad(unidad2);
    }

    @Test
    void notificarErrorDocente_DocentePropioPerfil_PersisteYEnviaEmails() {
        Designacion des = new Designacion();
        des.setDesignacionId(100);
        des.setUsuarioId(10);

        Cargo cargo = new Cargo();
        cargo.setId(200);
        cargo.setDesignacion(des);
        cargo.setUnidad(unidad1);

        when(usuarioRepository.findByUsername("docente10")).thenReturn(Optional.of(docente10));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente10));
        when(alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                10, CampoDocente.DOMICILIO, EstadoAlertaCorreccion.PENDIENTE)).thenReturn(false);
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of(des));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(100))).thenReturn(List.of(cargo));
        when(adminUnidadRepository.findByUnidadUnidadIdAndActivoTrue(1)).thenReturn(List.of(adminUnidad1));
        when(adminGlobalRepository.findByActivoTrue()).thenReturn(List.of(adminGlobal));
        when(alertaCorreccionRepository.save(any(AlertaCorreccion.class))).thenAnswer(inv -> {
            AlertaCorreccion a = inv.getArgument(0);
            a.setId(50);
            return a;
        });

        NotificarErrorDocenteRequest req = new NotificarErrorDocenteRequest(
                CampoDocente.DOMICILIO, "La dirección actual está desactualizada", null);

        AlertaCorreccionResponseDTO res = service.notificarErrorDocente(10, req, "docente10");

        assertEquals(50, res.getId());
        assertEquals(10, res.getDocenteId());
        assertEquals("DOMICILIO", res.getCampo());
        assertEquals("Domicilio", res.getCampoEtiqueta());
        assertEquals("Av. Libertador 100", res.getValorActual());
        assertEquals("PENDIENTE", res.getEstado());
        assertEquals(2, res.getDestinatariosNotificados());

        verify(emailService).sendErrorDatoDocenteNotification(
                eq("admin.u1@uni.edu"), eq("Perez, Juan"), eq(4500),
                eq("Domicilio"), eq("Av. Libertador 100"),
                eq("La dirección actual está desactualizada"),
                eq("Perez, Juan"), eq("DOCENTE"), eq(List.of("Departamento de Historia")));
        verify(emailService).sendErrorDatoDocenteNotification(
                eq("admin.global@uni.edu"), eq("Perez, Juan"), eq(4500),
                eq("Domicilio"), eq("Av. Libertador 100"),
                eq("La dirección actual está desactualizada"),
                eq("Perez, Juan"), eq("DOCENTE"), eq(List.of("Departamento de Historia")));
    }

    @Test
    void notificarErrorDocente_AuditorDocenteDosUnidades_DeduplicaEmails() {
        Designacion d1 = new Designacion();
        d1.setDesignacionId(101);
        d1.setUsuarioId(10);
        Designacion d2 = new Designacion();
        d2.setDesignacionId(102);
        d2.setUsuarioId(10);

        Cargo c1 = new Cargo();
        c1.setDesignacion(d1);
        c1.setUnidad(unidad1);
        Cargo c2 = new Cargo();
        c2.setDesignacion(d2);
        c2.setUnidad(unidad2);

        // Duplicate email with different case to verify case-insensitive deduplication
        AdminUnidad duplicateEmailAdmin = new AdminUnidad();
        duplicateEmailAdmin.setCorreo("ADMIN.GLOBAL@UNI.EDU");
        duplicateEmailAdmin.setActivo(true);

        when(usuarioRepository.findByUsername("auditor5")).thenReturn(Optional.of(auditor5));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente10));
        when(alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                10, CampoDocente.CUIL, EstadoAlertaCorreccion.PENDIENTE)).thenReturn(false);
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of(d1, d2));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(101, 102))).thenReturn(List.of(c1, c2));
        when(adminUnidadRepository.findByUnidadUnidadIdAndActivoTrue(1))
                .thenReturn(List.of(adminUnidad1, duplicateEmailAdmin));
        when(adminUnidadRepository.findByUnidadUnidadIdAndActivoTrue(2))
                .thenReturn(List.of(adminUnidad2));
        when(adminGlobalRepository.findByActivoTrue()).thenReturn(List.of(adminGlobal));
        when(alertaCorreccionRepository.save(any(AlertaCorreccion.class))).thenAnswer(inv -> {
            AlertaCorreccion a = inv.getArgument(0);
            a.setId(51);
            return a;
        });

        AlertaCorreccionResponseDTO res = service.notificarErrorDocente(
                10, new NotificarErrorDocenteRequest(CampoDocente.CUIL, null, null), "auditor5");

        assertEquals(3, res.getDestinatariosNotificados());
        assertEquals("20301234567", res.getValorActual());
        verify(emailService, times(3)).sendErrorDatoDocenteNotification(
                anyString(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void notificarErrorDocente_DocenteSinCargos_EnviaSoloAdminGlobal() {
        when(usuarioRepository.findByUsername("docente10")).thenReturn(Optional.of(docente10));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente10));
        when(alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                10, CampoDocente.EMAIL_INSTITUCIONAL, EstadoAlertaCorreccion.PENDIENTE)).thenReturn(false);
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of());
        when(adminGlobalRepository.findByActivoTrue()).thenReturn(List.of(adminGlobal));
        when(alertaCorreccionRepository.save(any(AlertaCorreccion.class))).thenAnswer(inv -> {
            AlertaCorreccion a = inv.getArgument(0);
            a.setId(52);
            return a;
        });

        AlertaCorreccionResponseDTO res = service.notificarErrorDocente(
                10, new NotificarErrorDocenteRequest(CampoDocente.EMAIL_INSTITUCIONAL, null, null), "docente10");

        assertEquals(1, res.getDestinatariosNotificados());
        verify(adminUnidadRepository, never()).findByUnidadUnidadIdAndActivoTrue(anyInt());
        verify(emailService).sendErrorDatoDocenteNotification(
                eq("admin.global@uni.edu"), any(), any(), eq("Email Institucional"),
                eq("jperez@uni.edu"), isNull(), any(), any(), eq(List.of()));
    }

    @Test
    void notificarErrorDocente_EmailServiceFalla_NoRevierteNiFallaRespuesta() {
        when(usuarioRepository.findByUsername("docente10")).thenReturn(Optional.of(docente10));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente10));
        when(alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                10, CampoDocente.NOMBRE, EstadoAlertaCorreccion.PENDIENTE)).thenReturn(false);
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of());
        when(adminGlobalRepository.findByActivoTrue()).thenReturn(List.of(adminGlobal));
        when(alertaCorreccionRepository.save(any(AlertaCorreccion.class))).thenAnswer(inv -> {
            AlertaCorreccion a = inv.getArgument(0);
            a.setId(53);
            return a;
        });
        doThrow(new RuntimeException("SMTP down")).when(emailService).sendErrorDatoDocenteNotification(
                any(), any(), any(), any(), any(), any(), any(), any(), any());

        AlertaCorreccionResponseDTO res = service.notificarErrorDocente(
                10, new NotificarErrorDocenteRequest(CampoDocente.NOMBRE, null, null), "docente10");

        assertEquals(53, res.getId());
        assertEquals("PENDIENTE", res.getEstado());
        verify(alertaCorreccionRepository).save(any(AlertaCorreccion.class));
    }

    @Test
    void notificarErrorDocente_DocenteOtroPerfil_Lanza403() {
        when(usuarioRepository.findByUsername("docente10")).thenReturn(Optional.of(docente10));

        assertThrows(AccessDeniedException.class, () -> service.notificarErrorDocente(
                11, new NotificarErrorDocenteRequest(CampoDocente.DNI, null, null), "docente10"));

        verify(alertaCorreccionRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    @Test
    void notificarErrorDocente_UsuarioInactivo_Lanza403() {
        docente10.setActivo(false);
        when(usuarioRepository.findByUsername("docente10")).thenReturn(Optional.of(docente10));

        assertThrows(AccessDeniedException.class, () -> service.notificarErrorDocente(
                10, new NotificarErrorDocenteRequest(CampoDocente.DNI, null, null), "docente10"));

        verifyNoInteractions(alertaCorreccionRepository, emailService);
    }

    @Test
    void notificarErrorDocente_DocenteInexistente_Lanza404() {
        when(usuarioRepository.findByUsername("auditor5")).thenReturn(Optional.of(auditor5));
        when(docenteRepository.findById(99999)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.notificarErrorDocente(
                99999, new NotificarErrorDocenteRequest(CampoDocente.LEGAJO, null, null), "auditor5"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void notificarErrorDocente_DuplicadoPendiente_Lanza409() {
        when(usuarioRepository.findByUsername("docente10")).thenReturn(Optional.of(docente10));
        when(docenteRepository.findById(10)).thenReturn(Optional.of(docente10));
        when(alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                10, CampoDocente.CUIL, EstadoAlertaCorreccion.PENDIENTE)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.notificarErrorDocente(
                10, new NotificarErrorDocenteRequest(CampoDocente.CUIL, null, null), "docente10"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(alertaCorreccionRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listarAlertas_AdminUnidad_FuerzaSuUnidadYOrdenPorDefecto() {
        AlertaCorreccion alerta = new AlertaCorreccion();
        alerta.setId(100);
        alerta.setDocente(docente10);
        alerta.setReportadoPor(docente10);
        alerta.setCampo(CampoDocente.CUIL);
        alerta.setEstado(EstadoAlertaCorreccion.PENDIENTE);
        alerta.setFechaCreacion(LocalDateTime.now());

        when(usuarioRepository.findByUsername("admin_u1")).thenReturn(Optional.of(adminUnidad1));
        when(adminUnidadRepository.findUnidadIdByUsuarioId(2)).thenReturn(Optional.of(1));
        when(alertaCorreccionRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(alerta)));

        Page<AlertaCorreccionResponseDTO> page = service.listarAlertas(
                EstadoAlertaCorreccion.PENDIENTE, null, 999, PageRequest.of(0, 20), "admin_u1");

        assertEquals(1, page.getTotalElements());
        assertEquals(100, page.getContent().get(0).getId());
        verify(adminUnidadRepository).findUnidadIdByUsuarioId(2);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(alertaCorreccionRepository).findAll(any(Specification.class), pageableCaptor.capture());
        assertTrue(pageableCaptor.getValue().getSort().getOrderFor("fechaCreacion").isDescending());
    }

    @Test
    void actualizarEstado_AdminGlobalResuelve_ActualizaCampos() {
        AlertaCorreccion alerta = new AlertaCorreccion();
        alerta.setId(100);
        alerta.setDocente(docente10);
        alerta.setReportadoPor(docente10);
        alerta.setCampo(CampoDocente.DOMICILIO);
        alerta.setEstado(EstadoAlertaCorreccion.PENDIENTE);
        alerta.setFechaCreacion(LocalDateTime.now().minusHours(1));

        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));
        when(alertaCorreccionRepository.findById(100)).thenReturn(Optional.of(alerta));
        when(alertaCorreccionRepository.save(any(AlertaCorreccion.class))).thenAnswer(inv -> inv.getArgument(0));

        AlertaCorreccionResponseDTO res = service.actualizarEstado(
                100, EstadoAlertaCorreccion.RESUELTA, "admin_global");

        assertEquals("RESUELTA", res.getEstado());
        assertNotNull(res.getFechaResolucion());
        assertNotNull(res.getResueltoPor());
        assertEquals(1, res.getResueltoPor().getId());
    }

    @Test
    void actualizarEstado_AdminUnidadFueraDeAlcance_Lanza403() {
        AlertaCorreccion alerta = new AlertaCorreccion();
        alerta.setId(101);
        alerta.setDocente(docente10);
        alerta.setEstado(EstadoAlertaCorreccion.PENDIENTE);

        Designacion des = new Designacion();
        des.setDesignacionId(200);
        des.setUsuarioId(10);
        Cargo cargoEnU2 = new Cargo();
        cargoEnU2.setDesignacion(des);
        cargoEnU2.setUnidad(unidad2);

        when(usuarioRepository.findByUsername("admin_u1")).thenReturn(Optional.of(adminUnidad1));
        when(alertaCorreccionRepository.findById(101)).thenReturn(Optional.of(alerta));
        when(adminUnidadRepository.findUnidadIdByUsuarioId(2)).thenReturn(Optional.of(1));
        when(designacionRepository.findByUsuarioId(10)).thenReturn(List.of(des));
        when(cargoRepository.findByDesignacionDesignacionIdIn(List.of(200))).thenReturn(List.of(cargoEnU2));

        assertThrows(AccessDeniedException.class, () -> service.actualizarEstado(
                101, EstadoAlertaCorreccion.RESUELTA, "admin_u1"));

        verify(alertaCorreccionRepository, never()).save(any());
    }

    @Test
    void actualizarEstado_YaCerrada_Lanza409() {
        AlertaCorreccion alerta = new AlertaCorreccion();
        alerta.setId(100);
        alerta.setDocente(docente10);
        alerta.setEstado(EstadoAlertaCorreccion.RESUELTA);

        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));
        when(alertaCorreccionRepository.findById(100)).thenReturn(Optional.of(alerta));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.actualizarEstado(
                100, EstadoAlertaCorreccion.DESCARTADA, "admin_global"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void actualizarEstado_EstadoPendienteInvalido_Lanza400() {
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.actualizarEstado(
                100, EstadoAlertaCorreccion.PENDIENTE, "admin_global"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void actualizarEstado_AlertaNoExiste_Lanza404() {
        when(usuarioRepository.findByUsername("admin_global")).thenReturn(Optional.of(adminGlobal));
        when(alertaCorreccionRepository.findById(999)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.actualizarEstado(
                999, EstadoAlertaCorreccion.DESCARTADA, "admin_global"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }
}
