package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class AlertaCorreccionService {

    private static final Logger log = LoggerFactory.getLogger(AlertaCorreccionService.class);
    private static final int MAX_VALOR_ACTUAL_LEN = 255;

    private final AlertaCorreccionRepository alertaCorreccionRepository;
    private final UsuarioRepository usuarioRepository;
    private final DocenteRepository docenteRepository;
    private final DesignacionRepository designacionRepository;
    private final CargoRepository cargoRepository;
    private final AdminUnidadRepository adminUnidadRepository;
    private final AdminGlobalRepository adminGlobalRepository;
    private final EmailService emailService;

    public AlertaCorreccionService(
            AlertaCorreccionRepository alertaCorreccionRepository,
            UsuarioRepository usuarioRepository,
            DocenteRepository docenteRepository,
            DesignacionRepository designacionRepository,
            CargoRepository cargoRepository,
            AdminUnidadRepository adminUnidadRepository,
            AdminGlobalRepository adminGlobalRepository,
            EmailService emailService) {
        this.alertaCorreccionRepository = alertaCorreccionRepository;
        this.usuarioRepository = usuarioRepository;
        this.docenteRepository = docenteRepository;
        this.designacionRepository = designacionRepository;
        this.cargoRepository = cargoRepository;
        this.adminUnidadRepository = adminUnidadRepository;
        this.adminGlobalRepository = adminGlobalRepository;
        this.emailService = emailService;
    }

    @Transactional
    public AlertaCorreccionResponseDTO notificarErrorDocente(
            Integer docenteId,
            NotificarErrorDocenteRequest request,
            String authUsername) {

        Usuario caller = requireActiveCaller(authUsername);

        if (isDocente(caller)) {
            if (caller.getId() == null || !caller.getId().equals(docenteId)) {
                throw new AccessDeniedException(
                        "Un docente solo puede notificar errores sobre su propia información.");
            }
        } else if (!isAuditor(caller)) {
            throw new AccessDeniedException(
                    "Solo los usuarios con rol Docente o Auditor pueden notificar errores en datos del docente.");
        }

        if (docenteId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debe indicar un ID de docente válido.");
        }

        if (request == null || request.getCampo() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debe seleccionar un campo válido existente del docente.");
        }

        Docente docente = docenteRepository.findById(docenteId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No se encontró el docente con ID " + docenteId));

        if (alertaCorreccionRepository.existsByDocenteIdAndCampoAndEstado(
                docenteId, request.getCampo(), EstadoAlertaCorreccion.PENDIENTE)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe una notificación de corrección pendiente para el campo "
                            + request.getCampo().getEtiqueta() + " de este docente.");
        }

        List<Unidad> unidades = resolverUnidadesDelDocente(docenteId);
        List<String> unidadesNombres = unidades.stream()
                .map(u -> u != null ? u.getUnidadNombre() : null)
                .filter(Objects::nonNull)
                .toList();

        Set<String> destinatarios = resolverDestinatarios(unidades);

        String valorActual = capturarValorActual(docente, request.getCampo(), request.getReferenciaId());
        String descripcionLimpia = (request.getDescripcion() != null && !request.getDescripcion().isBlank())
                ? request.getDescripcion().trim()
                : null;

        AlertaCorreccion alerta = new AlertaCorreccion();
        alerta.setDocente(docente);
        alerta.setReportadoPor(caller);
        alerta.setCampo(request.getCampo());
        alerta.setReferenciaId(request.getReferenciaId());
        alerta.setValorActual(valorActual);
        alerta.setDescripcion(descripcionLimpia);
        alerta.setEstado(EstadoAlertaCorreccion.PENDIENTE);
        alerta.setFechaCreacion(LocalDateTime.now());

        AlertaCorreccion saved = alertaCorreccionRepository.save(alerta);

        String docenteNombreCompleto = formatNombreCompleto(docente);
        String reportadoPorNombre = formatNombreCompleto(caller);
        String reportadoPorRol = caller.getRol() != null ? caller.getRol().getNombre() : null;

        for (String email : destinatarios) {
            try {
                emailService.sendErrorDatoDocenteNotification(
                        email,
                        docenteNombreCompleto,
                        docente.getLegajo(),
                        request.getCampo().getEtiqueta(),
                        valorActual,
                        descripcionLimpia,
                        reportadoPorNombre,
                        reportadoPorRol,
                        unidadesNombres);
            } catch (Exception ex) {
                log.error("Error al despachar email de alerta de corrección #{} a {}: {}",
                        saved.getId(), email, ex.getMessage(), ex);
            }
        }

        return toDto(saved, destinatarios.size());
    }

    @Transactional(readOnly = true)
    public Page<AlertaCorreccionResponseDTO> listarAlertas(
            EstadoAlertaCorreccion estado,
            Integer docenteId,
            Integer unidadId,
            Pageable pageable,
            String authUsername) {

        Usuario caller = requireActiveCaller(authUsername);

        Integer effectiveUnidadId;
        if (isAdminGlobal(caller)) {
            effectiveUnidadId = unidadId;
        } else if (isAdminUnidad(caller)) {
            effectiveUnidadId = adminUnidadRepository.findUnidadIdByUsuarioId(caller.getId())
                    .orElseThrow(() -> new AccessDeniedException(
                            "El administrador de unidad no tiene una unidad académica asignada."));
        } else {
            throw new AccessDeniedException(
                    "Solo los administradores pueden consultar las alertas de corrección.");
        }

        Pageable effectivePageable = applyDefaultSort(pageable);
        Specification<AlertaCorreccion> spec = AlertaCorreccionSpecification.withFilters(
                estado, docenteId, effectiveUnidadId);

        return alertaCorreccionRepository.findAll(spec, effectivePageable)
                .map(alerta -> toDto(alerta, null));
    }

    @Transactional
    public AlertaCorreccionResponseDTO actualizarEstado(
            Integer alertaId,
            EstadoAlertaCorreccion nuevoEstado,
            String authUsername) {

        Usuario caller = requireActiveCaller(authUsername);

        boolean adminGlobal = isAdminGlobal(caller);
        boolean adminUnidad = isAdminUnidad(caller);
        if (!adminGlobal && !adminUnidad) {
            throw new AccessDeniedException(
                    "Solo los administradores pueden actualizar el estado de las alertas de corrección.");
        }

        if (nuevoEstado == null || nuevoEstado == EstadoAlertaCorreccion.PENDIENTE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El estado destino debe ser RESUELTA o DESCARTADA.");
        }

        if (alertaId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Debe indicar un ID de alerta válido.");
        }

        AlertaCorreccion alerta = alertaCorreccionRepository.findById(alertaId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No se encontró la alerta de corrección con ID " + alertaId));

        if (!adminGlobal) {
            Integer callerUnidadId = adminUnidadRepository.findUnidadIdByUsuarioId(caller.getId())
                    .orElseThrow(() -> new AccessDeniedException(
                            "El administrador de unidad no tiene una unidad académica asignada."));

            boolean perteneceAUnidad = resolverUnidadesDelDocente(alerta.getDocente().getId()).stream()
                    .map(u -> u != null ? u.getUnidadId() : null)
                    .anyMatch(callerUnidadId::equals);

            if (!perteneceAUnidad) {
                throw new AccessDeniedException(
                        "No tiene permisos para gestionar alertas de docentes fuera de su unidad académica.");
            }
        }

        if (alerta.getEstado() != EstadoAlertaCorreccion.PENDIENTE) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La alerta ya se encuentra en estado " + alerta.getEstado() + " y no puede modificarse.");
        }

        alerta.setEstado(nuevoEstado);
        alerta.setResueltoPor(caller);
        alerta.setFechaResolucion(LocalDateTime.now());

        AlertaCorreccion saved = alertaCorreccionRepository.save(alerta);
        return toDto(saved, null);
    }

    private Usuario requireActiveCaller(String authUsername) {
        if (authUsername == null || authUsername.isBlank()) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        Usuario caller = usuarioRepository.findByUsername(authUsername)
                .orElseThrow(() -> new AccessDeniedException("Usuario autenticado no encontrado."));
        if (!Boolean.TRUE.equals(caller.getActivo())) {
            throw new AccessDeniedException("El usuario se encuentra inactivo.");
        }
        return caller;
    }

    private List<Unidad> resolverUnidadesDelDocente(Integer docenteId) {
        List<Designacion> designaciones = designacionRepository.findByUsuarioId(docenteId);
        if (designaciones == null || designaciones.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> designacionIds = designaciones.stream()
                .map(d -> d != null ? d.getDesignacionId() : null)
                .filter(Objects::nonNull)
                .toList();
        if (designacionIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Cargo> cargos = cargoRepository.findByDesignacionDesignacionIdIn(designacionIds);
        if (cargos == null || cargos.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Integer, Unidad> uniqueUnidades = new LinkedHashMap<>();
        for (Cargo cargo : cargos) {
            if (cargo != null && cargo.getUnidad() != null && cargo.getUnidad().getUnidadId() != null) {
                uniqueUnidades.putIfAbsent(cargo.getUnidad().getUnidadId(), cargo.getUnidad());
            }
        }
        return new ArrayList<>(uniqueUnidades.values());
    }

    private Set<String> resolverDestinatarios(List<Unidad> unidades) {
        Map<String, String> uniqueEmailsByLower = new LinkedHashMap<>();

        for (Unidad unidad : unidades) {
            List<AdminUnidad> unitAdmins = adminUnidadRepository
                    .findByUnidadUnidadIdAndActivoTrue(unidad.getUnidadId());
            if (unitAdmins != null) {
                for (AdminUnidad admin : unitAdmins) {
                    addEmailIfValid(uniqueEmailsByLower, admin.getCorreo());
                }
            }
        }

        List<AdminGlobal> globalAdmins = adminGlobalRepository.findByActivoTrue();
        if (globalAdmins != null) {
            for (AdminGlobal admin : globalAdmins) {
                addEmailIfValid(uniqueEmailsByLower, admin.getCorreo());
            }
        }

        return new LinkedHashSet<>(uniqueEmailsByLower.values());
    }

    private void addEmailIfValid(Map<String, String> target, String email) {
        if (email == null) {
            return;
        }
        String trimmed = email.trim();
        if (!trimmed.isEmpty()) {
            target.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
        }
    }

    private String capturarValorActual(Docente docente, CampoDocente campo, Integer referenciaId) {
        String raw = switch (campo) {
            case NOMBRE -> docente.getNombre();
            case APELLIDO -> docente.getApellido();
            case TIPO_DNI -> docente.getTipoDni();
            case DNI -> docente.getDni() != null ? String.valueOf(docente.getDni()) : null;
            case CUIL -> docente.getCuil() != null ? String.valueOf(docente.getCuil()) : null;
            case LEGAJO -> docente.getLegajo() != null ? String.valueOf(docente.getLegajo()) : null;
            case EMAIL_INSTITUCIONAL -> docente.getEmailInstitucional();
            case CORREO -> docente.getCorreo();
            case FECHA_INGRESO -> docente.getFechaIngreso() != null ? docente.getFechaIngreso().toString() : null;
            case DOMICILIO -> docente.getDomicilio();
            case ANTIG_PREVIA -> docente.getAntigPrevia() != null ? String.valueOf(docente.getAntigPrevia()) : null;
            case TELEFONOS -> (docente.getTelefonos() != null && !docente.getTelefonos().isEmpty())
                    ? String.join(", ", docente.getTelefonos())
                    : null;
            case ESTADO -> docente.getEstado();
            case DESIGNACION, CARGO, FUNCION, LICENCIA, DOCUMENTACION ->
                    referenciaId != null ? "ID #" + referenciaId : null;
        };

        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > MAX_VALOR_ACTUAL_LEN
                ? trimmed.substring(0, MAX_VALOR_ACTUAL_LEN)
                : trimmed;
    }

    private @NonNull Pageable applyDefaultSort(Pageable pageable) {
        Sort defaultSort = Sort.by(Sort.Order.desc("fechaCreacion"), Sort.Order.desc("id"));
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, 20, defaultSort);
        }
        if (pageable.getSort().isUnsorted()) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), defaultSort);
        }
        return pageable;
    }

    private AlertaCorreccionResponseDTO toDto(AlertaCorreccion alerta, Integer destinatariosNotificados) {
        Docente docente = alerta.getDocente();
        return AlertaCorreccionResponseDTO.builder()
                .id(alerta.getId())
                .docenteId(docente != null ? docente.getId() : null)
                .docenteNombreCompleto(docente != null ? formatNombreCompleto(docente) : null)
                .campo(alerta.getCampo() != null ? alerta.getCampo().name() : null)
                .campoEtiqueta(alerta.getCampo() != null ? alerta.getCampo().getEtiqueta() : null)
                .referenciaId(alerta.getReferenciaId())
                .valorActual(alerta.getValorActual())
                .descripcion(alerta.getDescripcion())
                .estado(alerta.getEstado() != null ? alerta.getEstado().name() : null)
                .fechaCreacion(alerta.getFechaCreacion())
                .reportadoPor(toUsuarioResumen(alerta.getReportadoPor()))
                .resueltoPor(toUsuarioResumen(alerta.getResueltoPor()))
                .fechaResolucion(alerta.getFechaResolucion())
                .destinatariosNotificados(destinatariosNotificados)
                .build();
    }

    private AlertaCorreccionResponseDTO.UsuarioResumenDTO toUsuarioResumen(Usuario usuario) {
        if (usuario == null) {
            return null;
        }
        return AlertaCorreccionResponseDTO.UsuarioResumenDTO.builder()
                .id(usuario.getId())
                .username(usuario.getUsername())
                .nombre(usuario.getNombre())
                .apellido(usuario.getApellido())
                .rol(usuario.getRol() != null ? usuario.getRol().getNombre() : null)
                .build();
    }

    private String formatNombreCompleto(Usuario usuario) {
        String apellido = usuario.getApellido() != null ? usuario.getApellido().trim() : "";
        String nombre = usuario.getNombre() != null ? usuario.getNombre().trim() : "";
        if (!apellido.isEmpty() && !nombre.isEmpty()) {
            return apellido + ", " + nombre;
        }
        return !apellido.isEmpty() ? apellido : nombre;
    }

    private String normalizeRole(Usuario usuario) {
        if (usuario == null || usuario.getRol() == null || usuario.getRol().getNombre() == null) {
            return "";
        }
        return usuario.getRol().getNombre().trim().toUpperCase(Locale.ROOT).replace(" ", "_");
    }

    private boolean isDocente(Usuario usuario) {
        return (usuario instanceof Docente) || "DOCENTE".equals(normalizeRole(usuario));
    }

    private boolean isAuditor(Usuario usuario) {
        return "AUDITOR".equals(normalizeRole(usuario));
    }

    private boolean isAdminGlobal(Usuario usuario) {
        String role = normalizeRole(usuario);
        return "ADMIN_GLOBAL".equals(role) || "ADMINISTRADOR_GLOBAL".equals(role);
    }

    private boolean isAdminUnidad(Usuario usuario) {
        String role = normalizeRole(usuario);
        return "ADMIN_UNIDAD".equals(role)
                || "ADMINISTRADOR_DE_UNIDAD".equals(role)
                || "ADMIN_DE_UNIDAD".equals(role);
    }
}
