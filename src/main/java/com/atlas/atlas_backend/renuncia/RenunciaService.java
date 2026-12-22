package com.atlas.atlas_backend.renuncia;

import com.atlas.atlas_backend.archivo.Archivo;
import com.atlas.atlas_backend.archivo.ArchivoService;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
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
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RenunciaService {

    public static final String TIPO_TRAMITE_ARCHIVO = "RENUNCIA";
    private static final Set<String> ESTADOS_VALIDOS = Set.of(
            Renuncia.ESTADO_PARTE_NOVEDADES,
            Renuncia.ESTADO_RESUELTA,
            Renuncia.ESTADO_EFECTIVA);

    private final RenunciaRepository renunciaRepository;
    private final MotivoRenunciaRepository motivoRenunciaRepository;
    private final DocenteRepository docenteRepository;
    private final DesignacionRepository designacionRepository;
    private final CargoRepository cargoRepository;
    private final LicenciaRepository licenciaRepository;
    private final UsuarioRepository usuarioRepository;
    private final AdminUnidadRepository adminUnidadRepository;
    private final ArchivoService archivoService;
    private final TramiteService tramiteService;
    private final TramiteRepository tramiteRepository;

    public RenunciaService(
            RenunciaRepository renunciaRepository,
            MotivoRenunciaRepository motivoRenunciaRepository,
            DocenteRepository docenteRepository,
            DesignacionRepository designacionRepository,
            CargoRepository cargoRepository,
            LicenciaRepository licenciaRepository,
            UsuarioRepository usuarioRepository,
            AdminUnidadRepository adminUnidadRepository,
            ArchivoService archivoService,
            TramiteService tramiteService,
            TramiteRepository tramiteRepository) {
        this.renunciaRepository = renunciaRepository;
        this.motivoRenunciaRepository = motivoRenunciaRepository;
        this.docenteRepository = docenteRepository;
        this.designacionRepository = designacionRepository;
        this.cargoRepository = cargoRepository;
        this.licenciaRepository = licenciaRepository;
        this.usuarioRepository = usuarioRepository;
        this.adminUnidadRepository = adminUnidadRepository;
        this.archivoService = archivoService;
        this.tramiteService = tramiteService;
        this.tramiteRepository = tramiteRepository;
    }

    @Transactional
    public RenunciaDetailDTO registrarRenuncia(
            RenunciaCreateRequest request,
            List<MultipartFile> archivos,
            String username) {

        Usuario usuario = resolveUsuario(username);

        Docente docente = docenteRepository.findById(Objects.requireNonNull(request.getDocenteId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente no encontrado."));

        if (docente.getEstado() == null || !docente.getEstado().equalsIgnoreCase("Activo")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El docente debe encontrarse en estado Activo para registrar una renuncia.");
        }

        Designacion designacion = designacionRepository.findById(Objects.requireNonNull(request.getDesignacionId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Designación no encontrada."));

        if (!Objects.equals(designacion.getUsuarioId(), docente.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La designación indicada no pertenece al docente seleccionado.");
        }

        if (renunciaRepository.existsByDesignacionDesignacionId(designacion.getDesignacionId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "La designación ya posee una renuncia registrada.");
        }

        if (!isDesignacionActivaParaRenuncia(designacion)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La designación no se encuentra en un estado válido para registrar una renuncia.");
        }

        List<Cargo> cargosVinculados = cargoRepository.findByDesignacionDesignacionIdIn(
                List.of(designacion.getDesignacionId()));

        if (isAdminUnidad(usuario)) {
            Integer adminUnidadId = resolveAdminUnidadId(usuario);
            validateCargosBelongToUnit(cargosVinculados, adminUnidadId);
        }

        MotivoRenuncia motivo = motivoRenunciaRepository.findById(Objects.requireNonNull(request.getMotivoId()))
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Motivo de renuncia no encontrado."));

        if (designacion.getDesignacionFechaInicio() != null
                && request.getFechaEfectiva().isBefore(designacion.getDesignacionFechaInicio())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La fecha efectiva de renuncia no puede ser anterior a la fecha de inicio de la designación.");
        }

        // Capture cargo snapshot and primary unit before domain transitions clear
        // cargo.designacion
        List<RenunciaDetailDTO.CargoVinculadoDTO> cargosSnapshot = mapCargos(cargosVinculados);
        Unidad primaryUnidad = resolvePrimaryUnidad(cargosVinculados);

        LocalDate today = LocalDate.now();
        boolean esParte = Boolean.TRUE.equals(request.getEsParteNovedades());
        String estadoInicial;
        if (esParte) {
            estadoInicial = Renuncia.ESTADO_PARTE_NOVEDADES;
        } else if (!request.getFechaEfectiva().isAfter(today)) {
            estadoInicial = Renuncia.ESTADO_EFECTIVA;
        } else {
            estadoInicial = Renuncia.ESTADO_RESUELTA;
        }

        Renuncia renuncia = new Renuncia();
        renuncia.setNroResolucion(request.getNroResolucion().trim());
        renuncia.setFecha(today);
        renuncia.setFechaEfectiva(request.getFechaEfectiva());
        renuncia.setObservaciones(request.getObservaciones() != null ? request.getObservaciones().trim() : null);
        renuncia.setEstado(estadoInicial);
        renuncia.setMotivo(motivo);
        renuncia.setDesignacion(designacion);

        Renuncia saved = renunciaRepository.save(renuncia);

        List<Archivo> archivosGuardados = new ArrayList<>();
        if (archivos != null && !archivos.isEmpty()) {
            for (MultipartFile file : archivos) {
                if (file == null || file.isEmpty()) {
                    continue;
                }
                try {
                    archivosGuardados.add(
                            archivoService.guardarArchivo(file, TIPO_TRAMITE_ARCHIVO, saved.getId()));
                } catch (IOException e) {
                    throw new RuntimeException("Error al guardar el archivo adjunto: " + file.getOriginalFilename(), e);
                }
            }
        }

        if (Renuncia.ESTADO_EFECTIVA.equals(estadoInicial)) {
            aplicarEfectosRenuncia(saved);
        }

        EstadoTramite estadoTramite = mapEstadoTramite(estadoInicial);
        String descripcionTramite = "Renuncia registrada (" + motivo.getNombre() + ")";
        Tramite tramite = tramiteService.registrarTramite(
                TipoTramite.RENUNCIA,
                estadoTramite,
                docente,
                primaryUnidad,
                usuario,
                saved.getId(),
                saved.getNroResolucion(),
                descripcionTramite);

        LocalDateTime fechaEmision = tramite != null && tramite.getFechaHora() != null
                ? tramite.getFechaHora()
                : LocalDateTime.now();

        return buildDetailDTO(
                saved,
                docente,
                primaryUnidad,
                cargosSnapshot,
                formatNombreCompleto(usuario.getApellido(), usuario.getNombre()),
                fechaEmision,
                archivosGuardados);
    }

    @Transactional
    public RenunciaDetailDTO actualizarResolucion(
            Integer renunciaId,
            RenunciaResolucionRequest request,
            String username) {

        Usuario usuario = resolveUsuario(username);

        Renuncia renuncia = renunciaRepository.findWithDetailsById(Objects.requireNonNull(renunciaId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Renuncia no encontrada."));

        Designacion designacion = renuncia.getDesignacion();
        List<Cargo> cargosVinculados = cargoRepository.findByDesignacionDesignacionIdIn(
                List.of(designacion.getDesignacionId()));
        Tramite tramite = findTramiteForRenuncia(renuncia.getId()).orElse(null);

        if (isAdminUnidad(usuario)) {
            Integer adminUnidadId = resolveAdminUnidadId(usuario);
            validateUnitAccess(cargosVinculados, tramite, adminUnidadId);
        }

        if (!Renuncia.ESTADO_PARTE_NOVEDADES.equalsIgnoreCase(renuncia.getEstado())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Solo se puede actualizar el número de resolución de una renuncia en estado PARTE_NOVEDADES.");
        }

        LocalDate nuevaFechaEfectiva = request.getFechaEfectiva() != null
                ? request.getFechaEfectiva()
                : renuncia.getFechaEfectiva();

        if (designacion.getDesignacionFechaInicio() != null
                && nuevaFechaEfectiva.isBefore(designacion.getDesignacionFechaInicio())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La fecha efectiva de renuncia no puede ser anterior a la fecha de inicio de la designación.");
        }

        // Capture cargo snapshot before any state transition releases cargos
        List<RenunciaDetailDTO.CargoVinculadoDTO> cargosSnapshot = mapCargos(cargosVinculados);
        Unidad unidad = resolvePrimaryUnidad(cargosVinculados);
        if (unidad == null && tramite != null) {
            unidad = tramite.getUnidad();
        }

        renuncia.setNroResolucion(request.getNroResolucion().trim());
        renuncia.setFechaEfectiva(nuevaFechaEfectiva);

        LocalDate today = LocalDate.now();
        boolean aplicarAhora = !nuevaFechaEfectiva.isAfter(today);
        String nuevoEstado = aplicarAhora ? Renuncia.ESTADO_EFECTIVA : Renuncia.ESTADO_RESUELTA;
        renuncia.setEstado(nuevoEstado);

        Renuncia updated = renunciaRepository.save(renuncia);

        if (aplicarAhora) {
            aplicarEfectosRenuncia(updated);
        }

        EstadoTramite nuevoEstadoTramite = mapEstadoTramite(nuevoEstado);
        if (tramite != null) {
            tramite.setNroResolucion(updated.getNroResolucion());
            tramite.setEstado(nuevoEstadoTramite);
            tramiteRepository.save(tramite);
        } else {
            tramiteService.actualizarEstado(TipoTramite.RENUNCIA, updated.getId(), nuevoEstadoTramite);
        }

        Docente docente = docenteRepository.findById(Objects.requireNonNull(designacion.getUsuarioId())).orElse(null);
        List<Archivo> archivos = archivoService.obtenerArchivosPorTramite(TIPO_TRAMITE_ARCHIVO, updated.getId());
        String registradoPor = resolveRegistradoPor(tramite, usuario);
        LocalDateTime fechaEmision = tramite != null && tramite.getFechaHora() != null
                ? tramite.getFechaHora()
                : LocalDateTime.now();

        return buildDetailDTO(updated, docente, unidad, cargosSnapshot, registradoPor, fechaEmision, archivos);
    }

    @Transactional
    public void aplicarEfectosRenuncia(Renuncia renuncia) {
        if (renuncia == null || renuncia.getDesignacion() == null) {
            return;
        }

        Designacion designacion = renuncia.getDesignacion();
        LocalDate fechaEfectiva = renuncia.getFechaEfectiva();

        // 1. Designacion (B3-D)
        String estadoDesignacion = resolveEstadoDesignacion(renuncia.getMotivo());
        designacion.setDesignacionFechaFin(fechaEfectiva);
        designacion.setDesignacionEstadoActual(estadoDesignacion);
        designacionRepository.save(designacion);

        // 2. Cargos (R1-A): free cargos and unlink designacion
        List<Cargo> cargos = cargoRepository.findByDesignacionDesignacionIdIn(
                List.of(designacion.getDesignacionId()));
        for (Cargo cargo : cargos) {
            cargo.setEstado("Libre");
            cargo.setDesignacion(null);
            cargoRepository.save(cargo);
        }

        // 3. Active/approved leaves (M1-A): mark FINALIZADA with fechaFin = fechaEfectiva
        List<Licencia> licencias = licenciaRepository.findByDesignacionDesignacionIdIn(
                List.of(designacion.getDesignacionId()));
        for (Licencia licencia : licencias) {
            if (isLicenciaActivaOAprobada(licencia)) {
                licencia.setEstado("FINALIZADA");
                licencia.setFechaFin(fechaEfectiva);
                licenciaRepository.save(licencia);
                if (tramiteService != null && licencia.getId() != null) {
                    tramiteService.actualizarEstado(
                            TipoTramite.LICENCIA, licencia.getId(), EstadoTramite.FINALIZADO);
                }
            }
        }

        // 4. Docente (B4-A): set Inactivo only if no other active designations remain
        Integer docenteId = designacion.getUsuarioId();
        if (docenteId != null) {
            Docente docente = docenteRepository.findById(Objects.requireNonNull(docenteId)).orElse(null);
            if (docente != null) {
                List<Designacion> todasDesignaciones = designacionRepository.findByUsuarioId(docenteId);
                boolean tieneOtrasActivas = todasDesignaciones.stream()
                        .filter(d -> d != null && !Objects.equals(d.getDesignacionId(), designacion.getDesignacionId()))
                        .anyMatch(this::isDesignacionActivaParaRenuncia);
                if (!tieneOtrasActivas) {
                    docente.setEstado("Inactivo");
                    docenteRepository.save(docente);
                }
            }
        }

        // 5. Sync Tramite status
        if (tramiteService != null && renuncia.getId() != null) {
            tramiteService.actualizarEstado(TipoTramite.RENUNCIA, renuncia.getId(), EstadoTramite.FINALIZADO);
        }
    }

    @Transactional(readOnly = true)
    public Page<RenunciaListDTO> listarRenuncias(
            Integer docenteId,
            Integer motivoId,
            Integer unidadIdParam,
            String estado,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Pageable pageable,
            String username) {

        if (fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La fecha desde no puede ser posterior a la fecha hasta.");
        }

        String estadoNormalizado = normalizeAndValidateEstado(estado);

        Usuario usuario = resolveUsuario(username);
        Integer effectiveUnidadId = unidadIdParam;
        if (isAdminUnidad(usuario)) {
            effectiveUnidadId = resolveAdminUnidadId(usuario);
        }

        Page<Renuncia> page = renunciaRepository.findFiltered(
                docenteId, motivoId, effectiveUnidadId, estadoNormalizado, fechaDesde, fechaHasta, pageable);

        if (page.isEmpty()) {
            return page.map(r -> new RenunciaListDTO());
        }

        List<Renuncia> content = page.getContent();
        Set<Integer> docenteIds = content.stream()
                .map(r -> r.getDesignacion() != null ? r.getDesignacion().getUsuarioId() : null)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<Integer, Docente> docentesById = new HashMap<>();
        if (!docenteIds.isEmpty()) {
            docenteRepository.findAllById(Objects.requireNonNull(docenteIds))
                    .forEach(d -> docentesById.put(d.getId(), d));
        }

        List<Integer> desigIds = content.stream()
                .map(r -> r.getDesignacion() != null ? r.getDesignacion().getDesignacionId() : null)
                .filter(Objects::nonNull)
                .toList();

        Map<Integer, Unidad> unidadByDesigId = new HashMap<>();
        if (!desigIds.isEmpty()) {
            for (Cargo cargo : cargoRepository.findByDesignacionDesignacionIdIn(desigIds)) {
                if (cargo.getDesignacion() != null && cargo.getUnidad() != null) {
                    unidadByDesigId.putIfAbsent(cargo.getDesignacion().getDesignacionId(), cargo.getUnidad());
                }
            }
        }

        return page.map(renuncia -> {
            Designacion des = renuncia.getDesignacion();
            Docente doc = des != null ? docentesById.get(des.getUsuarioId()) : null;
            Unidad unidad = des != null ? unidadByDesigId.get(des.getDesignacionId()) : null;
            if (unidad == null) {
                Tramite tramite = findTramiteForRenuncia(renuncia.getId()).orElse(null);
                if (tramite != null) {
                    unidad = tramite.getUnidad();
                }
            }

            RenunciaListDTO dto = new RenunciaListDTO();
            dto.setRenunciaId(renuncia.getId());
            dto.setNroResolucion(renuncia.getNroResolucion());
            dto.setEstado(renuncia.getEstado());
            dto.setFecha(renuncia.getFecha());
            dto.setFechaEfectiva(renuncia.getFechaEfectiva());
            if (renuncia.getMotivo() != null) {
                dto.setMotivoId(renuncia.getMotivo().getId());
                dto.setMotivoNombre(renuncia.getMotivo().getNombre());
            }
            if (doc != null) {
                dto.setDocenteId(doc.getId());
                dto.setDocenteLegajo(doc.getLegajo());
                dto.setDocenteNombreCompleto(formatNombreCompleto(doc.getApellido(), doc.getNombre()));
            } else if (des != null) {
                dto.setDocenteId(des.getUsuarioId());
            }
            if (des != null) {
                dto.setDesignacionId(des.getDesignacionId());
            }
            if (unidad != null) {
                dto.setUnidadId(unidad.getUnidadId());
                dto.setUnidadNombre(unidad.getUnidadNombre());
            }
            return dto;
        });
    }

    @Transactional(readOnly = true)
    public RenunciaDetailDTO obtenerDetalle(Integer renunciaId, String username) {
        Usuario usuario = resolveUsuario(username);

        Renuncia renuncia = renunciaRepository.findWithDetailsById(Objects.requireNonNull(renunciaId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Renuncia no encontrada."));

        Designacion designacion = renuncia.getDesignacion();
        List<Cargo> cargosVinculados = cargoRepository.findByDesignacionDesignacionIdIn(
                List.of(designacion.getDesignacionId()));
        Tramite tramite = findTramiteForRenuncia(renuncia.getId()).orElse(null);

        if (isDocente(usuario)) {
            if (!Objects.equals(designacion.getUsuarioId(), usuario.getId())) {
                throw new AccessDeniedException("No tiene permisos para acceder a la renuncia de otro docente.");
            }
        } else if (isAdminUnidad(usuario)) {
            Integer adminUnidadId = resolveAdminUnidadId(usuario);
            validateUnitAccess(cargosVinculados, tramite, adminUnidadId);
        }

        Integer designacionDocenteId = designacion.getUsuarioId();
        Docente docente = designacionDocenteId != null
                ? docenteRepository.findById(Objects.requireNonNull(designacionDocenteId)).orElse(null)
                : null;

        Unidad unidad = resolvePrimaryUnidad(cargosVinculados);
        if (unidad == null && tramite != null) {
            unidad = tramite.getUnidad();
        }

        List<Archivo> archivos = archivoService.obtenerArchivosPorTramite(TIPO_TRAMITE_ARCHIVO, renuncia.getId());
        String registradoPor = resolveRegistradoPor(tramite, null);
        LocalDateTime fechaEmision = tramite != null && tramite.getFechaHora() != null
                ? tramite.getFechaHora()
                : renuncia.getFecha().atStartOfDay();

        return buildDetailDTO(
                renuncia,
                docente,
                unidad,
                mapCargos(cargosVinculados),
                registradoPor,
                fechaEmision,
                archivos);
    }

    public static String resolveEstadoDesignacion(MotivoRenuncia motivo) {
        if (motivo == null || motivo.getNombre() == null) {
            return "Renunciada";
        }
        String normalized = motivo.getNombre().toLowerCase(Locale.ROOT);
        if (normalized.contains("financiamiento")
                || normalized.contains("sanción")
                || normalized.contains("sancion")
                || normalized.contains("baja")) {
            return "Baja";
        }
        return "Renunciada";
    }

    private boolean isDesignacionActivaParaRenuncia(Designacion designacion) {
        if (designacion == null || designacion.getDesignacionEstadoActual() == null) {
            return false;
        }
        String estado = designacion.getDesignacionEstadoActual().trim().toLowerCase(Locale.ROOT);
        return estado.equals("activo") || estado.equals("activa") || estado.equals("licencia");
    }

    private boolean isLicenciaActivaOAprobada(Licencia licencia) {
        if (licencia == null) {
            return false;
        }
        String estado = licencia.getEstado();
        if (estado == null) {
            return true;
        }
        return estado.equalsIgnoreCase("APROBADA") || estado.equalsIgnoreCase("ACTIVA");
    }

    private String normalizeAndValidateEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            return null;
        }
        String normalized = estado.trim().toUpperCase(Locale.ROOT);
        if (!ESTADOS_VALIDOS.contains(normalized)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Estado de renuncia inválido. Valores permitidos: PARTE_NOVEDADES, RESUELTA, EFECTIVA.");
        }
        return normalized;
    }

    private EstadoTramite mapEstadoTramite(String estadoRenuncia) {
        if (Renuncia.ESTADO_EFECTIVA.equalsIgnoreCase(estadoRenuncia)) {
            return EstadoTramite.FINALIZADO;
        }
        if (Renuncia.ESTADO_PARTE_NOVEDADES.equalsIgnoreCase(estadoRenuncia)) {
            return EstadoTramite.PENDIENTE;
        }
        return EstadoTramite.REGISTRADO;
    }

    private Usuario resolveUsuario(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));
    }

    private boolean isAdminUnidad(Usuario usuario) {
        if (usuario instanceof AdminUnidad) {
            return true;
        }
        if (usuario == null || usuario.getRol() == null || usuario.getRol().getNombre() == null) {
            return false;
        }
        String rol = usuario.getRol().getNombre().trim();
        return rol.equalsIgnoreCase("Admin de unidad")
                || rol.equalsIgnoreCase("Administrador de Unidad")
                || rol.equalsIgnoreCase("ADMIN_UNIDAD")
                || rol.equalsIgnoreCase("ADMIN_DE_UNIDAD")
                || rol.equalsIgnoreCase("ADMINISTRADOR_DE_UNIDAD");
    }

    private boolean isDocente(Usuario usuario) {
        if (usuario instanceof Docente) {
            return true;
        }
        if (usuario == null || usuario.getRol() == null || usuario.getRol().getNombre() == null) {
            return false;
        }
        return usuario.getRol().getNombre().trim().equalsIgnoreCase("Docente");
    }

    private Integer resolveAdminUnidadId(Usuario usuario) {
        if (usuario instanceof AdminUnidad adminUnidad && adminUnidad.getUnidad() != null) {
            return adminUnidad.getUnidad().getUnidadId();
        }
        if (usuario != null && usuario.getId() != null) {
            return adminUnidadRepository.findById(Objects.requireNonNull(usuario.getId()))
                    .filter(au -> au.getUnidad() != null)
                    .map(au -> au.getUnidad().getUnidadId())
                    .orElseThrow(() -> new AccessDeniedException(
                            "No se encontró la unidad académica asociada al administrador."));
        }
        throw new AccessDeniedException("No se encontró la unidad académica asociada al administrador.");
    }

    private void validateCargosBelongToUnit(List<Cargo> cargos, Integer adminUnidadId) {
        if (cargos == null || cargos.isEmpty()) {
            throw new AccessDeniedException(
                    "No tiene permisos para registrar renuncias sobre designaciones sin cargos en su unidad académica.");
        }
        boolean allInUnit = cargos.stream()
                .allMatch(c -> c.getUnidad() != null && Objects.equals(c.getUnidad().getUnidadId(), adminUnidadId));
        if (!allInUnit) {
            throw new AccessDeniedException(
                    "No tiene permisos para operar sobre designaciones de otra unidad académica.");
        }
    }

    private void validateUnitAccess(List<Cargo> cargos, Tramite tramite, Integer adminUnidadId) {
        if (cargos != null && !cargos.isEmpty()) {
            boolean anyInUnit = cargos.stream()
                    .anyMatch(c -> c.getUnidad() != null && Objects.equals(c.getUnidad().getUnidadId(), adminUnidadId));
            if (anyInUnit) {
                return;
            }
            throw new AccessDeniedException("No tiene permisos para acceder a renuncias de otra unidad académica.");
        }
        if (tramite != null && tramite.getUnidad() != null
                && Objects.equals(tramite.getUnidad().getUnidadId(), adminUnidadId)) {
            return;
        }
        throw new AccessDeniedException("No tiene permisos para acceder a renuncias de otra unidad académica.");
    }

    private Unidad resolvePrimaryUnidad(List<Cargo> cargos) {
        if (cargos == null) {
            return null;
        }
        for (Cargo cargo : cargos) {
            if (cargo != null && cargo.getUnidad() != null) {
                return cargo.getUnidad();
            }
        }
        return null;
    }

    private Optional<Tramite> findTramiteForRenuncia(Integer renunciaId) {
        if (renunciaId == null || tramiteRepository == null) {
            return Optional.empty();
        }
        List<Tramite> tramites = tramiteRepository.findByTipoTramiteAndEntidadReferenciaId(
                TipoTramite.RENUNCIA, renunciaId);
        return tramites.isEmpty() ? Optional.empty() : Optional.of(tramites.get(0));
    }

    private String resolveRegistradoPor(Tramite tramite, Usuario fallbackUser) {
        if (tramite != null && tramite.getUsuarioResponsable() != null) {
            Usuario resp = tramite.getUsuarioResponsable();
            return formatNombreCompleto(resp.getApellido(), resp.getNombre());
        }
        if (fallbackUser != null) {
            return formatNombreCompleto(fallbackUser.getApellido(), fallbackUser.getNombre());
        }
        return null;
    }

    private List<RenunciaDetailDTO.CargoVinculadoDTO> mapCargos(List<Cargo> cargos) {
        if (cargos == null || cargos.isEmpty()) {
            return List.of();
        }
        return cargos.stream().map(cargo -> {
            RenunciaDetailDTO.CargoVinculadoDTO dto = new RenunciaDetailDTO.CargoVinculadoDTO();
            dto.setId(cargo.getId());
            dto.setCodigo(cargo.getCodigo());
            dto.setCategoria(cargo.getCategoria() != null ? cargo.getCategoria().getCategoriaNombre() : null);
            dto.setDedicacion(cargo.getDedicacion() != null ? cargo.getDedicacion().getDedicacionNombre() : null);
            dto.setCaracter(cargo.getCaracter() != null ? cargo.getCaracter().getCaracterNombre() : null);
            dto.setEstado(cargo.getEstado());
            dto.setUnidadNombre(cargo.getUnidad() != null ? cargo.getUnidad().getUnidadNombre() : null);
            return dto;
        }).toList();
    }

    private RenunciaDetailDTO buildDetailDTO(
            Renuncia renuncia,
            Docente docente,
            Unidad unidad,
            List<RenunciaDetailDTO.CargoVinculadoDTO> cargosDetalle,
            String registradoPorNombre,
            LocalDateTime fechaEmision,
            List<Archivo> archivos) {

        RenunciaDetailDTO dto = new RenunciaDetailDTO();
        dto.setRenunciaId(renuncia.getId());
        dto.setNroResolucion(renuncia.getNroResolucion());
        dto.setEstado(renuncia.getEstado());
        dto.setFecha(renuncia.getFecha());
        dto.setFechaEfectiva(renuncia.getFechaEfectiva());
        dto.setObservaciones(renuncia.getObservaciones());

        if (renuncia.getMotivo() != null) {
            dto.setMotivoId(renuncia.getMotivo().getId());
            dto.setMotivoNombre(renuncia.getMotivo().getNombre());
        }

        if (docente != null) {
            dto.setDocenteId(docente.getId());
            dto.setDocenteLegajo(docente.getLegajo());
            dto.setDocenteNombreCompleto(formatNombreCompleto(docente.getApellido(), docente.getNombre()));
            dto.setDocenteDni(docente.getDni());
            dto.setDocenteCuil(docente.getCuil());
            dto.setDocenteEmail(
                    docente.getEmailInstitucional() != null ? docente.getEmailInstitucional() : docente.getCorreo());
        }

        Designacion des = renuncia.getDesignacion();
        if (des != null) {
            dto.setDesignacionId(des.getDesignacionId());
            dto.setDesignacionNroResolucion(des.getDesignacionNumeroResolucion());
            dto.setDesignacionFechaInicio(des.getDesignacionFechaInicio());
            dto.setDesignacionFechaFin(des.getDesignacionFechaFin());
            dto.setDesignacionEstado(des.getDesignacionEstadoActual());
            if (dto.getDocenteId() == null) {
                dto.setDocenteId(des.getUsuarioId());
            }
        }

        if (unidad != null) {
            dto.setUnidadId(unidad.getUnidadId());
            dto.setUnidadNombre(unidad.getUnidadNombre());
        }

        dto.setCargosDetalle(cargosDetalle != null ? cargosDetalle : List.of());
        dto.setRegistradoPorNombre(registradoPorNombre);
        dto.setFechaEmision(fechaEmision);

        List<RenunciaDetailDTO.ArchivoAdjuntoDTO> adjuntos = archivos == null
                ? List.of()
                : archivos.stream().map(a -> {
                    RenunciaDetailDTO.ArchivoAdjuntoDTO adj = new RenunciaDetailDTO.ArchivoAdjuntoDTO();
                    adj.setId(a.getArchivoId());
                    adj.setNombreOriginal(a.getNombreOriginal());
                    adj.setNombreEncriptado(a.getNombreEncriptado());
                    adj.setFechaSubida(a.getFechaSubida());
                    adj.setTamano(a.getTamano());
                    adj.setTipoContenido(a.getTipoContenido());
                    return adj;
                }).toList();
        dto.setDocumentacionAdjunta(adjuntos);

        return dto;
    }

    private static String formatNombreCompleto(String apellido, String nombre) {
        String a = apellido != null ? apellido.trim() : "";
        String n = nombre != null ? nombre.trim() : "";
        if (!a.isEmpty() && !n.isEmpty()) {
            return a + ", " + n;
        }
        if (!a.isEmpty()) {
            return a;
        }
        return !n.isEmpty() ? n : null;
    }
}
