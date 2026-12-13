package com.atlas.atlas_backend.licencia;

import com.atlas.atlas_backend.archivo.Archivo;
import com.atlas.atlas_backend.archivo.ArchivoAdjuntoDTO;
import com.atlas.atlas_backend.archivo.ArchivoRepository;
import com.atlas.atlas_backend.archivo.ArchivoService;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.notification.EmailService;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.TramiteService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminGlobal;
import com.atlas.atlas_backend.usuario.AdminGlobalRepository;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
public class LicenciaService {

    public static final String MENSAJE_SOLICITUD_ENVIADA =
            "La solicitud ha sido enviada a administración, y será notificado ante su aprobación o rechazo.";
    public static final String MENSAJE_LICENCIA_APROBADA =
            "La solicitud de licencia fue aprobada correctamente.";
    public static final String MENSAJE_LICENCIA_RECHAZADA =
            "La solicitud de licencia fue rechazada.";

    private static final String ESTADO_PENDIENTE = "PENDIENTE";
    private static final String ESTADO_APROBADA = "APROBADA";
    private static final String ESTADO_RECHAZADA = "RECHAZADA";
    private static final String ESTADO_FINALIZADA = "FINALIZADA";
    private static final int MAX_NRO_RESOLUCION_LENGTH = 20;
    private static final int MAX_MOTIVO_RECHAZO_LENGTH = 500;
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "image/jpeg",
            "image/jpg",
            "image/png"
    );
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".pdf",
            ".jpg",
            ".jpeg",
            ".png"
    );

    @Autowired
    private LicenciaRepository repository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    private AdminGlobalRepository adminGlobalRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private DesignacionRepository designacionRepository;

    @Autowired
    private MotivoLicenciaRepository motivoLicenciaRepository;

    @Autowired
    private CargoRepository cargoRepository;

    @Autowired
    private ArchivoRepository archivoRepository;

    @Autowired
    private ArchivoService archivoService;

    @Autowired
    private TramiteService tramiteService;

    @Autowired
    private EmailService emailService;

    @Autowired(required = false)
    private LicenciaSaldoService licenciaSaldoService;

    @Transactional(readOnly = true)
    public Page<LicenciaListDTO> getActiveLicencias(
            String username,
            String searchTerm,
            Integer motivoId,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Integer unidadIdParam,
            Pageable pageable) throws Exception {

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));

        Integer effectiveUnidadId = null;
        String rolNombre = usuario.getRol().getNombre();

        if (rolNombre.equalsIgnoreCase("Admin de unidad") ||
                rolNombre.equalsIgnoreCase("Administrador de Unidad") ||
                rolNombre.equalsIgnoreCase("ADMIN_UNIDAD")) {
            if (usuario.getId() != null) {
                Optional<AdminUnidad> adminUnidadOpt = adminUnidadRepository.findById(usuario.getId().intValue());
                if (adminUnidadOpt.isPresent() && adminUnidadOpt.get().getUnidad() != null) {
                    effectiveUnidadId = adminUnidadOpt.get().getUnidad().getUnidadId();
                } else {
                    throw new Exception("La Unidad del Administrador no fue encontrada");
                }
            } else {
                throw new Exception("ID de usuario nulo");
            }
        } else {
            effectiveUnidadId = unidadIdParam;
        }

        String safeSearch = (searchTerm != null) ? searchTerm.trim() : null;
        Page<LicenciaListDTO> page = repository.findActiveLicencias(
                effectiveUnidadId, safeSearch, motivoId, fechaDesde, fechaHasta, pageable);
        if (licenciaSaldoService == null || page == null || page.isEmpty()) {
            return page;
        }

        Set<Integer> docenteIds = new LinkedHashSet<>();
        for (LicenciaListDTO item : page.getContent()) {
            if (item != null && item.getDocenteId() != null) {
                docenteIds.add(item.getDocenteId());
            }
        }
        if (docenteIds.isEmpty()) {
            return page;
        }

        Map<Integer, SaldoLicenciaDTO> saldosByDocente = licenciaSaldoService.calcularSaldosPorDocentes(
                docenteIds, LocalDate.now());
        if (saldosByDocente == null || saldosByDocente.isEmpty()) {
            return page;
        }

        return page.map(item -> {
            if (item == null) {
                return null;
            }
            SaldoLicenciaDTO saldo = item.getDocenteId() != null
                    ? saldosByDocente.get(item.getDocenteId())
                    : null;
            Integer diasRestantes = licenciaSaldoService.resolveDiasRestantesMotivo(saldo, item.getMotivoId());
            return new EnrichedLicenciaListDTO(item, diasRestantes);
        });
    }

    @Transactional(readOnly = true)
    public Page<LicenciaSolicitudListDTO> getSolicitudesLicencia(
            String username,
            String estado,
            String searchTerm,
            Integer motivoId,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Integer unidadIdParam,
            Pageable pageable) throws Exception {

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));

        Integer effectiveUnidadId;
        if (isAdminUnidadRole(usuario)) {
            effectiveUnidadId = resolveAdminUnidadId(usuario);
        } else {
            effectiveUnidadId = unidadIdParam;
        }

        String effectiveEstado = ESTADO_PENDIENTE;
        if (estado != null && !estado.isBlank()) {
            String normalized = estado.trim().toUpperCase(Locale.ROOT);
            effectiveEstado = "TODAS".equals(normalized) ? null : normalized;
        }

        String safeSearch = (searchTerm != null && !searchTerm.isBlank()) ? searchTerm.trim() : null;
        return repository.findSolicitudesLicencia(
                effectiveUnidadId, effectiveEstado, safeSearch, motivoId, fechaDesde, fechaHasta, pageable);
    }

    @Transactional(readOnly = true)
    public LicenciaDetailDTO getLicenciaDetails(Integer id, String username) throws Exception {
        if (id == null) {
            throw new IllegalArgumentException("ID de licencia nulo");
        }

        Licencia licencia = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Licencia no encontrada con ID: " + id));

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));

        Integer designacionId = (licencia.getDesignacion() != null)
                ? licencia.getDesignacion().getDesignacionId()
                : null;

        List<Cargo> cargos = (designacionId != null)
                ? cargoRepository.findByDesignacionDesignacionIdIn(List.of(designacionId))
                : new ArrayList<>();

        if (isAdminUnidadRole(usuario)) {
            verifyUnitScopeForAdminUnidad(usuario, cargos);
        } else if (isDocenteRole(usuario)) {
            Integer ownerId = (licencia.getDesignacion() != null)
                    ? licencia.getDesignacion().getUsuarioId()
                    : null;
            if (ownerId == null || !ownerId.equals(usuario.getId())) {
                throw new AccessDeniedException("No tiene permisos para ver esta licencia");
            }
        }

        Integer docenteId = (licencia.getDesignacion() != null)
                ? licencia.getDesignacion().getUsuarioId()
                : null;
        Docente docente = (docenteId != null)
                ? docenteRepository.findById(docenteId).orElse(null)
                : null;

        return buildLicenciaDetailDTO(licencia, cargos, docente);
    }

    @Transactional(rollbackFor = Exception.class)
    public GestionLicenciaResponseDTO aprobarLicencia(
            Integer id,
            String username,
            AprobarLicenciaRequest request) {
        if (id == null) {
            throw new IllegalArgumentException("ID de licencia nulo.");
        }

        Licencia licencia = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Licencia no encontrada con ID: " + id));

        Usuario admin = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));

        Designacion designacion = licencia.getDesignacion();
        Integer designacionId = (designacion != null) ? designacion.getDesignacionId() : null;
        List<Cargo> cargos = (designacionId != null)
                ? cargoRepository.findByDesignacionDesignacionIdIn(List.of(designacionId))
                : new ArrayList<>();

        if (isAdminUnidadRole(admin)) {
            verifyUnitScopeForAdminUnidad(admin, cargos);
        }

        if (licencia.getEstado() == null || !ESTADO_PENDIENTE.equalsIgnoreCase(licencia.getEstado())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Solo se pueden aprobar solicitudes de licencia en estado PENDIENTE.");
        }

        if (designacion == null || designacion.getDesignacionEstadoActual() == null
                || !designacion.getDesignacionEstadoActual().equalsIgnoreCase("Activo")) {
            throw new IllegalArgumentException(
                    "La designación asociada debe encontrarse en estado Activo para aprobar la licencia.");
        }

        if (cargos.isEmpty()) {
            throw new IllegalArgumentException(
                    "La designación asociada debe contar con al menos un cargo vigente.");
        }

        Integer docenteId = designacion.getUsuarioId();
        Docente docente = (docenteId != null) ? docenteRepository.findById(docenteId).orElse(null) : null;
        if (docente == null) {
            throw new IllegalArgumentException("El docente solicitante no se encuentra registrado.");
        }

        MotivoLicencia motivo = licencia.getMotivo();
        Integer motivoId = (motivo != null) ? motivo.getId() : null;
        if (motivo == null || motivoId == null || !motivoLicenciaRepository.existsById(motivoId)) {
            throw new IllegalArgumentException(
                    "El motivo de licencia no corresponde a un motivo válido parametrizado en el sistema.");
        }

        LocalDate fechaInicio = licencia.getFechaInicio();
        LocalDate fechaFinEfectiva = LicenciaExpirationService.resolveEffectiveEndDate(licencia);
        if (fechaFinEfectiva == null && fechaInicio != null && licencia.getCantidadDias() != null) {
            fechaFinEfectiva = fechaInicio.plusDays(licencia.getCantidadDias());
        }
        if (fechaInicio == null || fechaFinEfectiva == null) {
            throw new IllegalArgumentException("Las fechas de la solicitud de licencia son inválidas.");
        }

        if (repository.existsOverlappingApprovedByDesignacion(
                designacionId, licencia.getId(), fechaInicio, fechaFinEfectiva)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ya existe otra licencia aprobada superpuesta para la misma designación en el período solicitado.");
        }

        String nroResolucion;
        String rawNro = (request != null) ? request.getNroResolucion() : null;
        if (rawNro != null && !rawNro.isBlank()) {
            nroResolucion = rawNro.trim();
            if (nroResolucion.length() > MAX_NRO_RESOLUCION_LENGTH) {
                throw new IllegalArgumentException(
                        "El número de resolución no puede superar los " + MAX_NRO_RESOLUCION_LENGTH + " caracteres.");
            }
        } else {
            nroResolucion = generarNroResolucion(licencia.getId(), LocalDate.now().getYear());
        }

        licencia.setNroResolucion(nroResolucion);
        licencia.setEstado(ESTADO_APROBADA);
        Licencia savedLicencia = repository.save(licencia);

        LocalDate today = LocalDate.now();
        boolean estadoAplicadoInmediatamente = !fechaInicio.isAfter(today);
        if (estadoAplicadoInmediatamente) {
            designacion.setDesignacionEstadoActual("Licencia");
            designacionRepository.save(designacion);

            for (Cargo cargo : cargos) {
                cargo.setEstado("Licencia");
                cargoRepository.save(cargo);
            }

            docente.setEstado("Licencia");
            docenteRepository.save(docente);
        }

        Unidad unidad = cargos.stream()
                .map(c -> c != null ? c.getUnidad() : null)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);

        if (tramiteService != null) {
            tramiteService.actualizarEstado(
                    TipoTramite.SOLICITUD_LICENCIA, savedLicencia.getId(), EstadoTramite.FINALIZADO);

            String descripcion = "Licencia aprobada por " + motivo.getNombre()
                    + " (" + savedLicencia.getCantidadDias() + " días, desde "
                    + fechaInicio + " hasta " + fechaFinEfectiva + ")";
            tramiteService.registrarTramite(
                    TipoTramite.LICENCIA,
                    EstadoTramite.VIGENTE,
                    docente,
                    unidad,
                    admin,
                    savedLicencia.getId(),
                    nroResolucion,
                    descripcion);
        }

        if (emailService != null) {
            String docenteEmail = resolveDocenteEmail(docente);
            if (docenteEmail != null) {
                emailService.sendLicenciaAprobadaNotification(
                        docenteEmail,
                        formatNombreCompleto(docente.getApellido(), docente.getNombre()),
                        nroResolucion,
                        motivo.getNombre(),
                        fechaInicio,
                        fechaFinEfectiva,
                        estadoAplicadoInmediatamente);
            }
        }

        GestionLicenciaResponseDTO response = new GestionLicenciaResponseDTO();
        response.setId(savedLicencia.getId());
        response.setEstado(savedLicencia.getEstado());
        response.setNroResolucion(savedLicencia.getNroResolucion());
        response.setAprobadoPorNombre(resolveUsuarioNombreCompleto(admin));
        response.setFechaEmision(LocalDateTime.now());
        response.setEstadoAplicadoInmediatamente(estadoAplicadoInmediatamente);
        response.setDetalle(buildLicenciaDetailDTO(savedLicencia, cargos, docente));
        response.setMensaje(MENSAJE_LICENCIA_APROBADA);
        return response;
    }

    @Transactional(rollbackFor = Exception.class)
    public GestionLicenciaResponseDTO rechazarLicencia(
            Integer id,
            String username,
            RechazarLicenciaRequest request) {
        if (id == null) {
            throw new IllegalArgumentException("ID de licencia nulo.");
        }

        Licencia licencia = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Licencia no encontrada con ID: " + id));

        Usuario admin = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));

        Designacion designacion = licencia.getDesignacion();
        Integer designacionId = (designacion != null) ? designacion.getDesignacionId() : null;
        List<Cargo> cargos = (designacionId != null)
                ? cargoRepository.findByDesignacionDesignacionIdIn(List.of(designacionId))
                : new ArrayList<>();

        if (isAdminUnidadRole(admin)) {
            verifyUnitScopeForAdminUnidad(admin, cargos);
        }

        if (licencia.getEstado() == null || !ESTADO_PENDIENTE.equalsIgnoreCase(licencia.getEstado())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Solo se pueden rechazar solicitudes de licencia en estado PENDIENTE.");
        }

        String rawMotivo = (request != null) ? request.getMotivoRechazo() : null;
        String cleanMotivo = (rawMotivo != null && !rawMotivo.isBlank()) ? rawMotivo.trim() : null;
        if (cleanMotivo != null && cleanMotivo.length() > MAX_MOTIVO_RECHAZO_LENGTH) {
            throw new IllegalArgumentException(
                    "El motivo de rechazo no puede superar los " + MAX_MOTIVO_RECHAZO_LENGTH + " caracteres.");
        }

        licencia.setEstado(ESTADO_RECHAZADA);
        licencia.setMotivoRechazo(cleanMotivo);
        Licencia savedLicencia = repository.save(licencia);

        if (tramiteService != null) {
            tramiteService.actualizarEstado(
                    TipoTramite.SOLICITUD_LICENCIA, savedLicencia.getId(), EstadoTramite.ANULADO);
        }

        Integer docenteId = (designacion != null) ? designacion.getUsuarioId() : null;
        Docente docente = (docenteId != null)
                ? docenteRepository.findById(docenteId).orElse(null)
                : null;

        if (emailService != null && docente != null) {
            String docenteEmail = resolveDocenteEmail(docente);
            if (docenteEmail != null) {
                String motivoNombre = savedLicencia.getMotivo() != null ? savedLicencia.getMotivo().getNombre() : null;
                LocalDate fechaFinEfectiva = LicenciaExpirationService.resolveEffectiveEndDate(savedLicencia);
                emailService.sendLicenciaRechazadaNotification(
                        docenteEmail,
                        formatNombreCompleto(docente.getApellido(), docente.getNombre()),
                        motivoNombre,
                        savedLicencia.getFechaInicio(),
                        fechaFinEfectiva,
                        cleanMotivo);
            }
        }

        GestionLicenciaResponseDTO response = new GestionLicenciaResponseDTO();
        response.setId(savedLicencia.getId());
        response.setEstado(savedLicencia.getEstado());
        response.setNroResolucion(savedLicencia.getNroResolucion());
        response.setAprobadoPorNombre(resolveUsuarioNombreCompleto(admin));
        response.setFechaEmision(LocalDateTime.now());
        response.setEstadoAplicadoInmediatamente(false);
        response.setDetalle(buildLicenciaDetailDTO(savedLicencia, cargos, docente));
        response.setMensaje(MENSAJE_LICENCIA_RECHAZADA);
        return response;
    }

    private LicenciaDetailDTO buildLicenciaDetailDTO(Licencia licencia, List<Cargo> cargos, Docente docente) {
        LicenciaDetailDTO dto = new LicenciaDetailDTO();

        // Licencia Data
        dto.setId(licencia.getId());
        dto.setNroResolucion(licencia.getNroResolucion());
        dto.setFechaInicio(licencia.getFechaInicio());
        dto.setFechaFin(licencia.getFechaFin());
        dto.setFechaFinEstim(licencia.getFechaFinEstim());
        dto.setCantidadDias(licencia.getCantidadDias());
        dto.setObservaciones(licencia.getObservaciones());
        dto.setMotivoRechazo(licencia.getMotivoRechazo());
        dto.setEstado(resolveLicenciaEstado(licencia));

        // Motivo Data
        if (licencia.getMotivo() != null) {
            dto.setMotivoId(licencia.getMotivo().getId());
            dto.setMotivoNombre(licencia.getMotivo().getNombre());
            dto.setMotivoDiasCorresp(licencia.getMotivo().getDiasCorresp());
        }

        // Designación Data
        if (licencia.getDesignacion() != null) {
            dto.setDesignacionId(licencia.getDesignacion().getDesignacionId());
            dto.setDesignacionNroResolucion(licencia.getDesignacion().getDesignacionNumeroResolucion());
            dto.setDesignacionFechaInicio(licencia.getDesignacion().getDesignacionFechaInicio());
            dto.setDesignacionFechaFin(licencia.getDesignacion().getDesignacionFechaFin());
            dto.setDesignacionEstado(licencia.getDesignacion().getDesignacionEstadoActual());
            dto.setDocenteId(licencia.getDesignacion().getUsuarioId());
        }

        // Docente Data
        if (docente != null) {
            dto.setDocenteLegajo(docente.getLegajo());
            dto.setDocenteNombreCompleto(formatNombreCompleto(docente.getApellido(), docente.getNombre()));
            dto.setDocenteDni(docente.getDni());
            dto.setDocenteCuil(docente.getCuil());
            dto.setDocenteEmail(resolveDocenteEmail(docente));
            dto.setDocenteTelefonos(docente.getTelefonos());
        }

        // Cargos Data
        List<String> cargosVinculados = new ArrayList<>();
        List<LicenciaDetailDTO.CargoVinculadoData> cargosDetalle = new ArrayList<>();
        Integer firstUnidadId = null;
        String firstUnidadNombre = null;

        if (!cargos.isEmpty()) {
            Cargo firstCargo = cargos.get(0);
            dto.setCargoId(firstCargo.getId());
            dto.setCargoCodigo(firstCargo.getCodigo());
        }

        for (Cargo cargo : cargos) {
            LicenciaDetailDTO.CargoVinculadoData cd = new LicenciaDetailDTO.CargoVinculadoData();
            cd.setId(cargo.getId());
            cd.setCodigo(cargo.getCodigo());
            cd.setCategoria(cargo.getCategoria() != null ? cargo.getCategoria().getCategoriaNombre() : null);
            cd.setDedicacion(cargo.getDedicacion() != null ? cargo.getDedicacion().getDedicacionNombre() : null);
            cd.setCaracter(cargo.getCaracter() != null ? cargo.getCaracter().getCaracterNombre() : null);
            cd.setEstado(cargo.getEstado());

            if (cargo.getUnidad() != null) {
                cd.setUnidadNombre(cargo.getUnidad().getUnidadNombre());
                if (firstUnidadId == null) {
                    firstUnidadId = cargo.getUnidad().getUnidadId();
                    firstUnidadNombre = cargo.getUnidad().getUnidadNombre();
                }
            }
            cargosDetalle.add(cd);

            String resumen = "Cargo #" + cargo.getCodigo()
                    + (cd.getCategoria() != null ? " - " + cd.getCategoria() : "")
                    + (cd.getUnidadNombre() != null ? " (" + cd.getUnidadNombre() + ")" : "");
            cargosVinculados.add(resumen);
        }

        dto.setUnidadId(firstUnidadId);
        dto.setUnidadNombre(firstUnidadNombre);
        dto.setCargosVinculados(cargosVinculados);
        dto.setCargosDetalle(cargosDetalle);

        // Archivos Adjuntos
        List<Archivo> archivos = archivoRepository.findByTipoTramiteAndTramiteId("LICENCIA", licencia.getId());
        List<LicenciaDetailDTO.ArchivoAdjuntoData> archivosData = new ArrayList<>();
        if (archivos != null) {
            for (Archivo a : archivos) {
                LicenciaDetailDTO.ArchivoAdjuntoData ad = new LicenciaDetailDTO.ArchivoAdjuntoData();
                ad.setId(a.getArchivoId());
                ad.setNombreOriginal(a.getNombreOriginal());
                ad.setNombreEncriptado(a.getNombreEncriptado());
                ad.setFechaSubida(a.getFechaSubida());
                ad.setTamano(a.getTamano());
                ad.setTipoContenido(a.getTipoContenido());
                archivosData.add(ad);
            }
        }
        dto.setDocumentacionAdjunta(archivosData);

        // Saldo de licencia del docente (RF-14)
        if (licenciaSaldoService != null) {
            Integer saldoDocenteId = (docente != null && docente.getId() != null)
                    ? docente.getId()
                    : dto.getDocenteId();
            if (saldoDocenteId != null) {
                SaldoLicenciaDTO saldoDocente = licenciaSaldoService.calcularSaldoDocenteById(
                        saldoDocenteId, LocalDate.now());
                dto.setSaldoLicenciaDocente(saldoDocente);
                dto.setDiasRestantesPeriodo(
                        licenciaSaldoService.resolveDiasRestantesMotivo(saldoDocente, dto.getMotivoId()));
            }
        }

        return dto;
    }

    static final class EnrichedLicenciaListDTO implements LicenciaListDTO {
        private final LicenciaListDTO delegate;
        private final Integer diasRestantes;

        EnrichedLicenciaListDTO(LicenciaListDTO delegate, Integer diasRestantes) {
            this.delegate = delegate;
            this.diasRestantes = diasRestantes;
        }

        @Override
        public Integer getId() {
            return delegate.getId();
        }

        @Override
        public String getNroResolucion() {
            return delegate.getNroResolucion();
        }

        @Override
        public Integer getMotivoId() {
            return delegate.getMotivoId();
        }

        @Override
        public String getMotivoNombre() {
            return delegate.getMotivoNombre();
        }

        @Override
        public String getDocenteNombreCompleto() {
            return delegate.getDocenteNombreCompleto();
        }

        @Override
        public LocalDate getFechaInicio() {
            return delegate.getFechaInicio();
        }

        @Override
        public LocalDate getFechaFin() {
            return delegate.getFechaFin();
        }

        @Override
        public Integer getDiasUsados() {
            return delegate.getDiasUsados();
        }

        @Override
        public Integer getDiasRestantes() {
            return diasRestantes;
        }

        @Override
        public String getEstado() {
            return delegate.getEstado();
        }

        @Override
        public Integer getDocenteId() {
            return delegate.getDocenteId();
        }
    }

    private String resolveLicenciaEstado(Licencia licencia) {
        if (licencia.getEstado() != null && !licencia.getEstado().isBlank()) {
            return licencia.getEstado().trim().toUpperCase(Locale.ROOT);
        }
        return LicenciaExpirationService.isLicenciaActiva(licencia, LocalDate.now())
                ? ESTADO_APROBADA
                : ESTADO_FINALIZADA;
    }

    private boolean isAdminUnidadRole(Usuario usuario) {
        if (usuario == null || usuario.getRol() == null || usuario.getRol().getNombre() == null) {
            return false;
        }
        String rolNombre = usuario.getRol().getNombre();
        return rolNombre.equalsIgnoreCase("Admin de unidad")
                || rolNombre.equalsIgnoreCase("Administrador de Unidad")
                || rolNombre.equalsIgnoreCase("ADMIN_UNIDAD")
                || rolNombre.equalsIgnoreCase("ADMIN_DE_UNIDAD")
                || rolNombre.equalsIgnoreCase("ADMINISTRADOR_DE_UNIDAD");
    }

    private boolean isDocenteRole(Usuario usuario) {
        if (usuario == null || usuario.getRol() == null || usuario.getRol().getNombre() == null) {
            return false;
        }
        return usuario.getRol().getNombre().equalsIgnoreCase("Docente");
    }

    private Integer resolveAdminUnidadId(Usuario usuario) {
        if (usuario.getId() != null) {
            Optional<AdminUnidad> adminUnidadOpt = adminUnidadRepository.findById(usuario.getId().intValue());
            if (adminUnidadOpt.isPresent() && adminUnidadOpt.get().getUnidad() != null) {
                return adminUnidadOpt.get().getUnidad().getUnidadId();
            }
        }
        throw new AccessDeniedException("La Unidad del Administrador no fue encontrada");
    }

    private void verifyUnitScopeForAdminUnidad(Usuario usuario, List<Cargo> cargos) {
        Integer adminUnidadId = null;
        if (usuario.getId() != null) {
            Optional<AdminUnidad> adminUnidadOpt = adminUnidadRepository.findById(usuario.getId().intValue());
            if (adminUnidadOpt.isPresent() && adminUnidadOpt.get().getUnidad() != null) {
                adminUnidadId = adminUnidadOpt.get().getUnidad().getUnidadId();
            }
        }
        final Integer targetUnidadId = adminUnidadId;
        boolean perteneceAUnidad = targetUnidadId != null && cargos.stream().anyMatch(c ->
                c.getUnidad() != null && targetUnidadId.equals(c.getUnidad().getUnidadId()));
        if (!perteneceAUnidad) {
            throw new AccessDeniedException("No tiene permisos para acceder o gestionar esta licencia");
        }
    }

    private String generarNroResolucion(Integer licenciaId, int year) {
        String code = "LIC-" + licenciaId + "/" + year;
        return code.length() <= MAX_NRO_RESOLUCION_LENGTH
                ? code
                : code.substring(0, MAX_NRO_RESOLUCION_LENGTH);
    }

    private String resolveDocenteEmail(Docente docente) {
        if (docente == null) {
            return null;
        }
        if (docente.getEmailInstitucional() != null && !docente.getEmailInstitucional().isBlank()) {
            return docente.getEmailInstitucional().trim();
        }
        if (docente.getCorreo() != null && !docente.getCorreo().isBlank()) {
            return docente.getCorreo().trim();
        }
        return null;
    }

    private String resolveUsuarioNombreCompleto(Usuario usuario) {
        if (usuario == null) {
            return null;
        }
        String formatted = formatNombreCompleto(usuario.getApellido(), usuario.getNombre());
        return formatted != null ? formatted : usuario.getUsername();
    }

    private String formatNombreCompleto(String apellido, String nombre) {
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

    @Transactional(rollbackFor = Exception.class)
    public SolicitarLicenciaResponseDTO solicitarLicencia(
            String username,
            SolicitarLicenciaRequest request,
            List<MultipartFile> archivos) throws IOException {

        if (request == null) {
            throw new IllegalArgumentException("La solicitud de licencia no puede ser nula.");
        }
        Integer designacionId = request.getDesignacionId();
        if (designacionId == null) {
            throw new IllegalArgumentException("La designación es obligatoria.");
        }
        Integer motivoId = request.getMotivoId();
        if (motivoId == null) {
            throw new IllegalArgumentException("El motivo de licencia es obligatorio.");
        }
        if (request.getFechaInicio() == null) {
            throw new IllegalArgumentException("La fecha de inicio es obligatoria.");
        }
        if (request.getCantidadDias() == null || request.getCantidadDias() < 1) {
            throw new IllegalArgumentException("La cantidad de días debe ser al menos 1.");
        }
        if (request.getObservaciones() != null && request.getObservaciones().length() > 500) {
            throw new IllegalArgumentException("Las observaciones no pueden superar los 500 caracteres.");
        }

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));

        Integer usuarioId = usuario.getId();
        if (usuarioId == null) {
            throw new IllegalArgumentException("ID de usuario nulo");
        }

        Docente docente = docenteRepository.findById(usuarioId)
                .orElseThrow(() -> new AccessDeniedException(
                        "El usuario autenticado no corresponde a un docente registrado."));

        Designacion designacion = designacionRepository.findById(designacionId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Designación no encontrada con ID: " + designacionId));

        if (designacion.getUsuarioId() == null || !designacion.getUsuarioId().equals(docente.getId())) {
            throw new AccessDeniedException(
                    "La designación seleccionada no pertenece al docente autenticado.");
        }

        if (designacion.getDesignacionEstadoActual() == null
                || !designacion.getDesignacionEstadoActual().equalsIgnoreCase("Activo")) {
            throw new IllegalArgumentException(
                    "La designación seleccionada debe encontrarse en estado Activo para solicitar una licencia.");
        }

        if (repository.existsActiveOrPendingByDocenteId(docente.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "El docente ya posee una licencia activa o pendiente de aprobación y no puede solicitar una nueva.");
        }

        MotivoLicencia motivo = motivoLicenciaRepository.findById(motivoId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Motivo de licencia no encontrado con ID: " + motivoId));

        if (motivo.getDiasCorresp() != null && motivo.getDiasCorresp() > 0
                && request.getCantidadDias() > motivo.getDiasCorresp()) {
            throw new IllegalArgumentException(
                    "La cantidad de días solicitados (" + request.getCantidadDias()
                            + ") supera el máximo permitido para el motivo '" + motivo.getNombre()
                            + "' (" + motivo.getDiasCorresp() + " días).");
        }

        validarArchivosAdjuntos(archivos);

        LocalDate fechaFinEstim = request.getFechaInicio().plusDays(request.getCantidadDias());

        Licencia licencia = new Licencia();
        licencia.setNroResolucion(null);
        licencia.setFechaInicio(request.getFechaInicio());
        licencia.setFechaFin(null);
        licencia.setFechaFinEstim(fechaFinEstim);
        licencia.setCantidadDias(request.getCantidadDias());
        licencia.setEstado(ESTADO_PENDIENTE);
        String obsLimpia = request.getObservaciones() != null ? request.getObservaciones().trim() : null;
        licencia.setObservaciones((obsLimpia != null && !obsLimpia.isEmpty()) ? obsLimpia : null);
        licencia.setMotivo(motivo);
        licencia.setDesignacion(designacion);

        Licencia savedLicencia = repository.save(licencia);

        List<ArchivoAdjuntoDTO> archivosGuardados = new ArrayList<>();
        if (archivos != null && !archivos.isEmpty()) {
            for (MultipartFile file : archivos) {
                if (file != null && !file.isEmpty()) {
                    Archivo savedArchivo = archivoService.guardarArchivo(file, "LICENCIA", savedLicencia.getId());
                    archivosGuardados.add(ArchivoAdjuntoDTO.fromArchivo(savedArchivo));
                }
            }
        }

        List<Cargo> cargos = cargoRepository.findByDesignacionDesignacionIdIn(
                List.of(designacion.getDesignacionId()));
        Unidad unidad = cargos.stream()
                .map(cargo -> cargo != null ? cargo.getUnidad() : null)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);

        if (tramiteService != null) {
            String descripcion = "Solicitud de licencia por " + motivo.getNombre()
                    + " (" + savedLicencia.getCantidadDias() + " días, desde "
                    + savedLicencia.getFechaInicio() + " hasta " + savedLicencia.getFechaFinEstim() + ")";
            tramiteService.registrarTramite(
                    TipoTramite.SOLICITUD_LICENCIA,
                    EstadoTramite.PENDIENTE,
                    docente,
                    unidad,
                    usuario,
                    savedLicencia.getId(),
                    null,
                    descripcion);
        }

        notificarAdministradores(docente, motivo, savedLicencia, unidad);

        SolicitarLicenciaResponseDTO response = new SolicitarLicenciaResponseDTO();
        response.setId(savedLicencia.getId());
        response.setEstado(savedLicencia.getEstado());
        response.setDesignacionId(designacion.getDesignacionId());
        response.setMotivoNombre(motivo.getNombre());
        response.setFechaInicio(savedLicencia.getFechaInicio());
        response.setFechaFinEstim(savedLicencia.getFechaFinEstim());
        response.setCantidadDias(savedLicencia.getCantidadDias());
        response.setObservaciones(savedLicencia.getObservaciones());
        response.setArchivos(archivosGuardados);
        response.setMensaje(MENSAJE_SOLICITUD_ENVIADA);

        return response;
    }

    private void validarArchivosAdjuntos(List<MultipartFile> archivos) {
        if (archivos == null || archivos.isEmpty()) {
            return;
        }
        for (MultipartFile file : archivos) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            if (file.getSize() > MAX_FILE_SIZE_BYTES) {
                throw new IllegalArgumentException(
                        "El archivo '" + file.getOriginalFilename() + "' supera el tamaño máximo permitido de 10 MB.");
            }
            String contentType = file.getContentType();
            String originalFilename = file.getOriginalFilename();
            String normalizedContentType = contentType != null ? contentType.toLowerCase(Locale.ROOT) : "";
            boolean validContentType = ALLOWED_CONTENT_TYPES.contains(normalizedContentType);
            boolean genericOctetStream = "application/octet-stream".equals(normalizedContentType) || normalizedContentType.isBlank();
            boolean hasExtension = false;
            boolean validExtension = false;
            if (originalFilename != null && originalFilename.contains(".")) {
                hasExtension = true;
                String ext = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase(Locale.ROOT);
                validExtension = ALLOWED_EXTENSIONS.contains(ext);
            }
            boolean allowed = (validContentType && (!hasExtension || validExtension))
                    || (genericOctetStream && validExtension);
            if (!allowed) {
                throw new IllegalArgumentException(
                        "Tipo de archivo no permitido para '" + originalFilename
                                + "'. Formatos admitidos: PDF, JPG, PNG.");
            }
        }
    }

    private void notificarAdministradores(
            Docente docente,
            MotivoLicencia motivo,
            Licencia savedLicencia,
            Unidad unidad) {
        if (emailService == null) {
            return;
        }

        Set<String> destinatarios = new LinkedHashSet<>();
        if (unidad != null && unidad.getUnidadId() != null && adminUnidadRepository != null) {
            List<AdminUnidad> adminsUnidad = adminUnidadRepository
                    .findByUnidadUnidadIdAndActivoTrue(unidad.getUnidadId());
            if (adminsUnidad != null) {
                for (AdminUnidad admin : adminsUnidad) {
                    if (admin.getCorreo() != null && !admin.getCorreo().isBlank()) {
                        destinatarios.add(admin.getCorreo().trim());
                    }
                }
            }
        }

        if (destinatarios.isEmpty() && adminGlobalRepository != null) {
            List<AdminGlobal> adminsGlobales = adminGlobalRepository.findByActivoTrue();
            if (adminsGlobales != null) {
                for (AdminGlobal admin : adminsGlobales) {
                    if (admin.getCorreo() != null && !admin.getCorreo().isBlank()) {
                        destinatarios.add(admin.getCorreo().trim());
                    }
                }
            }
        }

        String docenteNombreCompleto = docente.getApellido() + ", " + docente.getNombre();
        String unidadNombre = unidad != null ? unidad.getUnidadNombre() : null;

        for (String correo : destinatarios) {
            emailService.sendSolicitudLicenciaNotification(
                    correo,
                    docenteNombreCompleto,
                    motivo.getNombre(),
                    savedLicencia.getFechaInicio(),
                    savedLicencia.getFechaFinEstim(),
                    savedLicencia.getCantidadDias(),
                    unidadNombre);
        }
    }
}
