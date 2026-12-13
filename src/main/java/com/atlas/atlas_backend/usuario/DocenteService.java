package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.archivo.ArchivoAdjuntoDTO;
import com.atlas.atlas_backend.notification.EmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.lang.NonNull;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.Optional;
import java.util.List;
import java.util.Objects;

@Service
public class DocenteService {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private RolRepository rolRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailService emailService;

    @Autowired
    private com.atlas.atlas_backend.archivo.ArchivoRepository archivoRepository;

    @Transactional
    public Docente registrarDocente(DocenteRequest request, StringBuilder warningMessage) throws Exception {
        if (usuarioRepository.findByUsername(request.getUsername()).isPresent()) {
            throw new Exception("Username ya existe");
        }

        // The institutional email must be unique across all users (check both tables if
        // necessary,
        // though typically they shouldn't overlap if using the same email field in
        // Usuario)
        if (usuarioRepository.existsByCorreo(request.getEmailInstitucional()) ||
                docenteRepository.existsByEmailInstitucional(request.getEmailInstitucional())) {
            throw new Exception("Correo institucional ya existe");
        }

        if (docenteRepository.existsByDni(request.getDni())) {
            throw new Exception("DNI ya existe");
        }

        if (docenteRepository.existsByCuil(request.getCuil())) {
            throw new Exception("CUIL ya existe");
        }

        if (request.getLegajo() != null && docenteRepository.existsByLegajo(request.getLegajo())) {
            throw new Exception("Legajo ya existe");
        }

        Rol docenteRol = rolRepository.findByNombre("Docente")
                .or(() -> rolRepository.findByNombre("DOCENTE"))
                .orElseThrow(() -> new Exception("Rol Docente no encontrado"));

        String provisionalPassword = UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        Docente docente = new Docente();
        docente.setUsername(request.getUsername());
        docente.setContrasenia(passwordEncoder.encode(provisionalPassword));
        docente.setCorreo(request.getEmailInstitucional()); // Store in Usuario as well
        docente.setApellido(request.getApellido());
        docente.setNombre(request.getNombre());
        docente.setActivo(true);
        docente.setDebeCambiarContrasenia(true);
        docente.setFechaReset(LocalDateTime.now());
        docente.setRol(docenteRol);

        // Docente specific fields
        docente.setTipoDni(
                request.getTipoDni() != null && !request.getTipoDni().isBlank() ? request.getTipoDni() : "DNI");
        docente.setDni(request.getDni());
        docente.setCuil(request.getCuil());
        docente.setLegajo(request.getLegajo());
        docente.setEmailInstitucional(request.getEmailInstitucional());
        docente.setFechaIngreso(request.getFechaIngreso());
        docente.setDomicilio(request.getDomicilio());
        docente.setTelefonos(request.getTelefonos());

        // Seniority Logic
        if (request.getAntigPrevia() != null) {
            docente.setAntigPrevia(request.getAntigPrevia());
        } else {
            docente.setAntigPrevia(0);
        }

        if (request.getEstado() != null) {
            docente.setEstado(request.getEstado());
        }

        Docente savedUser = docenteRepository.save(docente);
        if (cambioService != null) {
            com.atlas.atlas_backend.usuario.Usuario authUser = cambioService.resolveAuthenticatedUsuario();
            com.atlas.atlas_backend.unidad.Unidad unidadResp = authUser instanceof AdminUnidad au ? au.getUnidad()
                    : null;
            cambioService.registrarCambio("docentes", "registro", null, savedUser.getUsername(),
                    com.atlas.atlas_backend.cambio.TipoOperacion.ALTA, authUser, savedUser, unidadResp);
        }
        if (tramiteService != null) {
            com.atlas.atlas_backend.usuario.Usuario authUser = tramiteService.resolveAuthenticatedUsuario();
            com.atlas.atlas_backend.unidad.Unidad unidadResp = authUser instanceof AdminUnidad au ? au.getUnidad()
                    : null;
            tramiteService.registrarTramite(
                    com.atlas.atlas_backend.tramite.TipoTramite.ALTA_DOCENTE,
                    com.atlas.atlas_backend.tramite.EstadoTramite.REGISTRADO,
                    savedUser,
                    unidadResp,
                    authUser,
                    savedUser.getId(),
                    null,
                    "Alta de docente: " + savedUser.getApellido() + ", " + savedUser.getNombre());
        }

        try {
            emailService.sendWelcomeDocente(savedUser.getEmailInstitucional(), provisionalPassword);
        } catch (Exception e) {
            if (warningMessage != null) {
                warningMessage.append("El docente fue creado, pero falló el envío del correo de bienvenida.");
            }
        }

        return savedUser;
    }

    @Autowired
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    private com.atlas.atlas_backend.designacion.DesignacionRepository designacionRepository;

    @Autowired
    private com.atlas.atlas_backend.cargo.CargoRepository cargoRepository;

    @Autowired
    private com.atlas.atlas_backend.licencia.LicenciaRepository licenciaRepository;

    @Autowired(required = false)
    private com.atlas.atlas_backend.licencia.LicenciaSaldoService licenciaSaldoService;

    @Autowired
    private com.atlas.atlas_backend.funcion.FuncionRepository funcionRepository;

    @Autowired
    private com.atlas.atlas_backend.cambio.CambioService cambioService;

    @Autowired(required = false)
    private com.atlas.atlas_backend.tramite.TramiteService tramiteService;

    @Autowired
    private com.atlas.atlas_backend.categoria.CategoriaRepository categoriaRepository;

    @Autowired
    private com.atlas.atlas_backend.dedicacion.DedicacionRepository dedicacionRepository;

    @Autowired
    private com.atlas.atlas_backend.caracter.CaracterRepository caracterRepository;

    @Autowired
    private com.atlas.atlas_backend.origen.OrigenRepository origenRepository;

    @Autowired
    private com.atlas.atlas_backend.materia.MateriaRepository materiaRepository;

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<DocenteListDTO> getActiveTeachers(
            String username,
            String searchTerm,
            String origen,
            String dedicacion,
            String categoria,
            String caracter,
            String tipoUnidad,
            String estado,
            org.springframework.data.domain.Pageable pageable) throws Exception {

        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new Exception("Usuario no encontrado"));

        Integer unidadId = null;
        String rolNombre = usuario.getRol().getNombre();
        if (rolNombre.equalsIgnoreCase("Admin de unidad") ||
                rolNombre.equalsIgnoreCase("Administrador de Unidad") ||
                rolNombre.equalsIgnoreCase("ADMIN_UNIDAD")) {
            if (usuario.getId() != null) {
                Optional<AdminUnidad> adminUnidadOpt = adminUnidadRepository.findById(usuario.getId().intValue());
                if (adminUnidadOpt.isPresent() && adminUnidadOpt.get().getUnidad() != null) {
                    unidadId = adminUnidadOpt.get().getUnidad().getUnidadId();
                } else {
                    throw new Exception("La Unidad del Administrador no fue encontrada");
                }
            } else {
                throw new Exception("ID de usuario nulo");
            }
        }

        return docenteRepository.findActiveDocentes(unidadId, searchTerm, origen, dedicacion, categoria, caracter,
                tipoUnidad, estado, pageable);
    }

    @Transactional(readOnly = true)
    public DocenteDetailsDTO getTeacherProfileForSelf(@NonNull Integer id, String authUsername) throws Exception {
        if (authUsername == null || authUsername.isBlank()) {
            throw new AccessDeniedException("Usuario no autenticado");
        }
        Usuario caller = usuarioRepository.findByUsername(authUsername.trim())
                .orElseThrow(() -> new AccessDeniedException("Usuario no encontrado"));
        if (caller.getId() == null || !caller.getId().equals(id)) {
            throw new AccessDeniedException("Un docente solo puede consultar su propio perfil");
        }
        return getTeacherProfile(id);
    }

    @Transactional(readOnly = true)
    public DocenteDetailsDTO getTeacherProfile(@NonNull Integer id) throws Exception {
        Docente docente = docenteRepository.findById(id)
                .orElseThrow(() -> new Exception("Docente no encontrado"));

        DocenteDetailsDTO dto = new DocenteDetailsDTO();

        DocenteDetailsDTO.PersonalData pd = new DocenteDetailsDTO.PersonalData();
        pd.setUsuarioId(docente.getId());
        pd.setLegajo(docente.getLegajo());
        pd.setUsername(docente.getUsername());
        pd.setCorreo(docente.getCorreo());
        pd.setTipoDni(docente.getTipoDni());
        pd.setDni(docente.getDni());
        pd.setCuil(docente.getCuil());
        pd.setDomicilio(docente.getDomicilio());
        pd.setAntigPrevia(docente.getAntigPrevia());
        pd.setFechaIngreso(docente.getFechaIngreso());
        pd.setEmailInstitucional(docente.getEmailInstitucional());
        pd.setTelefonos(docente.getTelefonos());
        pd.setNombre(docente.getNombre());
        pd.setApellido(docente.getApellido());
        pd.setEstado(docente.getEstado());
        dto.setDatosPersonales(pd);
        dto.setLegajo(docente.getLegajo());

        java.util.List<com.atlas.atlas_backend.designacion.Designacion> designaciones = designacionRepository
                .findByUsuarioId(id);
        java.util.List<Integer> designacionIds = designaciones.stream()
                .filter(d -> d != null && d.getDesignacionId() != null)
                .map(d -> d.getDesignacionId())
                .collect(java.util.stream.Collectors.toList());

        java.util.List<DocenteDetailsDTO.DesignacionData> designacionDataList = new java.util.ArrayList<>();
        java.util.List<DocenteDetailsDTO.ActividadData> actividadDataList = new java.util.ArrayList<>();
        java.util.List<DocenteDetailsDTO.LicenciaData> licenciaDataList = new java.util.ArrayList<>();
        java.util.List<com.atlas.atlas_backend.licencia.Licencia> licencias = new java.util.ArrayList<>();
        java.time.LocalDate today = java.time.LocalDate.now();

        if (!designacionIds.isEmpty()) {
            java.util.List<com.atlas.atlas_backend.cargo.Cargo> cargos = cargoRepository
                    .findByDesignacionDesignacionIdIn(designacionIds);

            licencias = licenciaRepository
                    .findByDesignacionDesignacionIdIn(designacionIds);
            java.util.Set<Integer> designacionesConLicenciaActiva = licencias.stream()
                    .filter(l -> com.atlas.atlas_backend.licencia.LicenciaExpirationService.isLicenciaActiva(l, today))
                    .map(l -> l.getDesignacion().getDesignacionId())
                    .filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet());

            if (docente.getEstado() != null
                    && (docente.getEstado().equalsIgnoreCase("Activo")
                            || docente.getEstado().equalsIgnoreCase("Licencia"))) {
                pd.setEstado(!designacionesConLicenciaActiva.isEmpty() ? "Licencia" : "Activo");
            }

            if (!cargos.isEmpty()) {
                com.atlas.atlas_backend.unidad.Unidad unidad = cargos.get(0).getUnidad();
                if (unidad != null) {
                    pd.setUnidadNombre(unidad.getUnidadNombre());
                    if (unidad.getTipoUnidad() != null) {
                        pd.setTipoUnidadNombre(unidad.getTipoUnidad().getNombre());
                    }
                }
            }

            for (com.atlas.atlas_backend.cargo.Cargo cargo : cargos) {
                DocenteDetailsDTO.DesignacionData dd = new DocenteDetailsDTO.DesignacionData();
                dd.setDesignacionId(
                        cargo.getDesignacion() != null ? cargo.getDesignacion().getDesignacionId() : null);
                dd.setLegajo(docente.getLegajo());
                dd.setNroResolucion(
                        cargo.getDesignacion() != null ? cargo.getDesignacion().getDesignacionNumeroResolucion()
                                : null);
                dd.setFechaInicio(
                        cargo.getDesignacion() != null ? cargo.getDesignacion().getDesignacionFechaInicio() : null);
                dd.setFechaFin(cargo.getDesignacion() != null ? cargo.getDesignacion().getDesignacionFechaFin() : null);
                dd.setCargoId(cargo.getId());
                dd.setNroCargo(cargo.getCodigo());
                dd.setFechaCreacion(cargo.getFechaCreacion());
                dd.setHorasOcupadas(cargo.getHorasOcupadas());
                dd.setCategoria(cargo.getCategoria() != null ? cargo.getCategoria().getCategoriaNombre() : null);
                dd.setDedicacion(cargo.getDedicacion() != null ? cargo.getDedicacion().getDedicacionNombre() : null);
                dd.setCaracter(cargo.getCaracter() != null ? cargo.getCaracter().getCaracterNombre() : null);
                String desigEstado = cargo.getDesignacion() != null
                        ? cargo.getDesignacion().getDesignacionEstadoActual()
                        : null;
                if (desigEstado != null && desigEstado.equalsIgnoreCase("Licencia")
                        && !designacionesConLicenciaActiva.contains(cargo.getDesignacion().getDesignacionId())) {
                    desigEstado = "Activo";
                }
                dd.setEstado(desigEstado);
                dd.setOrigen(cargo.getOrigen() != null ? cargo.getOrigen().getOrigenNombre() : null);
                designacionDataList.add(dd);
            }

            java.util.List<Integer> cargoIds = cargos.stream()
                    .filter(c -> c != null && c.getId() != null)
                    .map(c -> c.getId())
                    .collect(java.util.stream.Collectors.toList());

            if (!cargoIds.isEmpty()) {
                java.util.List<com.atlas.atlas_backend.funcion.Funcion> funciones = funcionRepository
                        .findByCargoIdIn(cargoIds);
                for (com.atlas.atlas_backend.funcion.Funcion f : funciones) {
                    DocenteDetailsDTO.ActividadData ad = new DocenteDetailsDTO.ActividadData();
                    ad.setFuncionId(f.getId());
                    ad.setFuncionNombre(f.getNombre());
                    ad.setFuncionHoras(f.getHoras());
                    ad.setCargoId(f.getCargo() != null ? f.getCargo().getId() : null);
                    ad.setMateriaId(f.getMateria() != null ? f.getMateria().getId() : null);
                    ad.setMateriaNombre(f.getMateria() != null ? f.getMateria().getNombre() : null);
                    ad.setPlan(f.getMateria() != null ? f.getMateria().getPlanEstudio() : null);
                    actividadDataList.add(ad);
                }
            }

            for (com.atlas.atlas_backend.licencia.Licencia l : licencias) {
                DocenteDetailsDTO.LicenciaData ld = new DocenteDetailsDTO.LicenciaData();
                ld.setId(l.getId());
                ld.setDesignacionId(l.getDesignacion() != null ? l.getDesignacion().getDesignacionId() : null);
                ld.setNroResolucion(l.getNroResolucion());
                ld.setFechaInicio(l.getFechaInicio());
                ld.setFechaFin(com.atlas.atlas_backend.licencia.LicenciaExpirationService.resolveEffectiveEndDate(l));
                ld.setMotivo(l.getMotivo() != null ? l.getMotivo().getNombre() : null);
                ld.setCantidadDias(l.getCantidadDias());
                String licEstado = (l.getEstado() != null && !l.getEstado().isBlank())
                        ? l.getEstado().trim().toUpperCase(java.util.Locale.ROOT)
                        : (com.atlas.atlas_backend.licencia.LicenciaExpirationService.isLicenciaActiva(l, today)
                                ? "APROBADA"
                                : "FINALIZADA");
                ld.setEstado(licEstado);
                ld.setObservaciones(l.getObservaciones());
                ld.setMotivoRechazo(l.getMotivoRechazo());
                licenciaDataList.add(ld);
            }
        }

        dto.setDesignacionesYCargos(designacionDataList);
        dto.setActividadesActuales(actividadDataList);
        dto.setLicenciasActuales(licenciaDataList);
        if (licenciaSaldoService != null) {
            dto.setSaldoLicencia(licenciaSaldoService.calcularSaldoDocente(licencias, today));
        }

        List<ArchivoAdjuntoDTO> docs = new java.util.ArrayList<>();
        for (Integer desigId : designacionIds) {
            if (desigId != null) {
                archivoRepository.findByTipoTramiteAndTramiteId("DESIGNACION", desigId)
                        .forEach(a -> docs.add(ArchivoAdjuntoDTO.fromArchivo(a)));
            }
        }
        dto.setDocumentacionAdjunta(docs);

        return dto;
    }

    private Integer getAdminUnidadId(Usuario usuario) {
        if (usuario == null || usuario.getRol() == null) {
            return null;
        }
        String rolNombre = usuario.getRol().getNombre();
        if (rolNombre.equalsIgnoreCase("Admin de unidad") ||
                rolNombre.equalsIgnoreCase("Administrador de Unidad") ||
                rolNombre.equalsIgnoreCase("ADMIN_UNIDAD") ||
                rolNombre.equalsIgnoreCase("ADMIN_DE_UNIDAD") ||
                rolNombre.equalsIgnoreCase("ADMINISTRADOR_DE_UNIDAD")) {
            if (usuario.getId() != null) {
                Optional<AdminUnidad> adminUnidadOpt = adminUnidadRepository.findById(usuario.getId().intValue());
                if (adminUnidadOpt.isPresent() && adminUnidadOpt.get().getUnidad() != null) {
                    return adminUnidadOpt.get().getUnidad().getUnidadId();
                } else {
                    throw new AccessDeniedException("La Unidad del Administrador no fue encontrada");
                }
            } else {
                throw new AccessDeniedException("ID de usuario nulo");
            }
        }
        return null; // Global Admin or other roles
    }

    public void validarAccesoDocente(Usuario usuario, Integer docenteId) {
        Integer unidadId = getAdminUnidadId(usuario);
        if (unidadId != null) {
            List<com.atlas.atlas_backend.designacion.Designacion> designaciones = designacionRepository
                    .findByUsuarioId(docenteId);
            List<Integer> designacionIds = designaciones.stream()
                    .filter(d -> d != null && d.getDesignacionId() != null)
                    .map(d -> d.getDesignacionId())
                    .toList();

            boolean perteneceAUnidad = false;
            if (!designacionIds.isEmpty()) {
                List<com.atlas.atlas_backend.cargo.Cargo> cargos = cargoRepository
                        .findByDesignacionDesignacionIdIn(designacionIds);
                perteneceAUnidad = cargos.stream()
                        .anyMatch(c -> c.getUnidad() != null && Objects.equals(c.getUnidad().getUnidadId(), unidadId));
            }

            if (!perteneceAUnidad) {
                throw new AccessDeniedException("No tiene permisos para modificar o acceder a docentes de otra unidad");
            }
        }
    }

    @Transactional
    public DocenteDetailsDTO modificarPerfilDocente(@NonNull Integer id, DocenteProfileUpdateRequest request,
            String authUsername) throws Exception {
        Usuario usuarioResponsable = usuarioRepository.findByUsername(authUsername)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario autenticado no encontrado"));

        Docente docente = docenteRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente no encontrado"));

        validarAccesoDocente(usuarioResponsable, id);

        // Immutability validation: DNI and CUIL cannot be altered
        if (request.getDni() != null && !Objects.equals(request.getDni(), docente.getDni())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI es inmutable y no puede ser modificado");
        }
        if (request.getCuil() != null && !Objects.equals(request.getCuil(), docente.getCuil())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El CUIL es inmutable y no puede ser modificado");
        }

        // Uniqueness validation: emailInstitucional
        String nuevoEmail = request.getEmailInstitucional() != null ? request.getEmailInstitucional().trim() : null;
        if (nuevoEmail != null && !nuevoEmail.equalsIgnoreCase(docente.getEmailInstitucional())) {
            if (docenteRepository.existsByEmailInstitucionalAndIdNot(nuevoEmail, id) ||
                    usuarioRepository.existsByCorreoAndIdNot(nuevoEmail, id)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El correo institucional ya se encuentra registrado por otro usuario");
            }
        }

        // Uniqueness validation: legajo
        if (request.getLegajo() != null && !Objects.equals(request.getLegajo(), docente.getLegajo())
                && docenteRepository.existsByLegajoAndIdNot(request.getLegajo(), id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El legajo ya se encuentra registrado por otro docente");
        }

        com.atlas.atlas_backend.unidad.Unidad unidadResp = resolveUnidadParaDocente(usuarioResponsable, id);

        // Audit deltas in cambios table
        cambioService.registrarCambio("docentes", "nombre", docente.getNombre(), request.getNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        cambioService.registrarCambio("docentes", "apellido", docente.getApellido(), request.getApellido(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        cambioService.registrarCambio("docentes", "emailInstitucional", docente.getEmailInstitucional(), nuevoEmail,
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        cambioService.registrarCambio("docentes", "fechaIngreso", docente.getFechaIngreso(), request.getFechaIngreso(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        cambioService.registrarCambio("docentes", "domicilio", docente.getDomicilio(), request.getDomicilio(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        cambioService.registrarCambio("docentes", "antigPrevia", docente.getAntigPrevia(), request.getAntigPrevia(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        if (request.getTipoDni() != null) {
            cambioService.registrarCambio("docentes", "tipoDni", docente.getTipoDni(), request.getTipoDni(),
                    com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        }
        if (request.getEstado() != null) {
            cambioService.registrarCambio("docentes", "estado", docente.getEstado(), request.getEstado(),
                    com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        }
        if (request.getLegajo() != null) {
            cambioService.registrarCambio("docentes", "legajo", docente.getLegajo(), request.getLegajo(),
                    com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        }
        if (request.getTelefonos() != null) {
            String telsAnt = docente.getTelefonos() != null ? String.join(", ", docente.getTelefonos()) : null;
            String telsNuevos = String.join(", ", request.getTelefonos());
            cambioService.registrarCambio("docentes", "telefonos", telsAnt, telsNuevos,
                    com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docente, unidadResp);
        }

        List<String> camposModificados = new java.util.ArrayList<>();
        if (hasFieldChanged(docente.getNombre(), request.getNombre())) {
            camposModificados.add("nombre");
        }
        if (hasFieldChanged(docente.getApellido(), request.getApellido())) {
            camposModificados.add("apellido");
        }
        if (hasFieldChanged(docente.getEmailInstitucional(), nuevoEmail)) {
            camposModificados.add("email institucional");
        }
        if (hasFieldChanged(docente.getFechaIngreso(), request.getFechaIngreso())) {
            camposModificados.add("fecha de ingreso");
        }
        if (hasFieldChanged(docente.getDomicilio(), request.getDomicilio())) {
            camposModificados.add("domicilio");
        }
        if (request.getAntigPrevia() != null && hasFieldChanged(docente.getAntigPrevia(), request.getAntigPrevia())) {
            camposModificados.add("antigüedad previa");
        }
        if (request.getTipoDni() != null && !request.getTipoDni().isBlank()
                && hasFieldChanged(docente.getTipoDni(), request.getTipoDni())) {
            camposModificados.add("tipo DNI");
        }
        if (request.getEstado() != null && !request.getEstado().isBlank()
                && hasFieldChanged(docente.getEstado(), request.getEstado())) {
            camposModificados.add("estado");
        }
        if (request.getLegajo() != null && hasFieldChanged(docente.getLegajo(), request.getLegajo())) {
            camposModificados.add("legajo");
        }
        if (request.getTelefonos() != null) {
            String telsAnt = docente.getTelefonos() != null ? String.join(", ", docente.getTelefonos()) : null;
            String telsNuevos = String.join(", ", request.getTelefonos());
            if (hasFieldChanged(telsAnt, telsNuevos)) {
                camposModificados.add("teléfonos");
            }
        }

        // Apply changes
        docente.setNombre(request.getNombre());
        docente.setApellido(request.getApellido());
        docente.setEmailInstitucional(nuevoEmail);
        docente.setCorreo(nuevoEmail);
        docente.setFechaIngreso(request.getFechaIngreso());
        docente.setDomicilio(request.getDomicilio());
        if (request.getAntigPrevia() != null) {
            docente.setAntigPrevia(request.getAntigPrevia());
        }
        if (request.getTipoDni() != null && !request.getTipoDni().isBlank()) {
            docente.setTipoDni(request.getTipoDni());
        }
        if (request.getEstado() != null && !request.getEstado().isBlank()) {
            docente.setEstado(request.getEstado());
        }
        if (request.getLegajo() != null) {
            docente.setLegajo(request.getLegajo());
        }
        if (request.getTelefonos() != null) {
            docente.setTelefonos(request.getTelefonos());
        }

        docenteRepository.save(docente);

        if (tramiteService != null && !camposModificados.isEmpty()) {
            tramiteService.registrarTramite(
                    com.atlas.atlas_backend.tramite.TipoTramite.MODIFICACION_DATOS,
                    com.atlas.atlas_backend.tramite.EstadoTramite.REGISTRADO,
                    docente,
                    unidadResp,
                    usuarioResponsable,
                    docente.getId(),
                    null,
                    "Modificación de datos: " + String.join(", ", camposModificados));
        }

        return getTeacherProfile(id);
    }

    private static boolean hasFieldChanged(Object anterior, Object nuevo) {
        String a = anterior != null ? anterior.toString().trim() : null;
        String n = nuevo != null ? nuevo.toString().trim() : null;
        return !Objects.equals(a, n);
    }

    private com.atlas.atlas_backend.unidad.Unidad resolveUnidadParaDocente(Usuario usuarioResponsable,
            Integer docenteId) {
        if (usuarioResponsable instanceof AdminUnidad au && au.getUnidad() != null) {
            return au.getUnidad();
        }
        if (docenteId != null && designacionRepository != null && cargoRepository != null) {
            List<com.atlas.atlas_backend.designacion.Designacion> designaciones = designacionRepository
                    .findByUsuarioId(docenteId);
            if (designaciones != null && !designaciones.isEmpty()) {
                List<Integer> desigIds = designaciones.stream()
                        .filter(d -> d != null && d.getDesignacionId() != null)
                        .map(d -> d.getDesignacionId())
                        .toList();
                if (!desigIds.isEmpty()) {
                    List<com.atlas.atlas_backend.cargo.Cargo> cargos = cargoRepository
                            .findByDesignacionDesignacionIdIn(desigIds);
                    if (cargos != null) {
                        for (com.atlas.atlas_backend.cargo.Cargo c : cargos) {
                            if (c != null && c.getUnidad() != null) {
                                return c.getUnidad();
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    @Transactional
    public DocenteDetailsDTO modificarCargoDocente(@NonNull Integer docenteId, @NonNull Integer cargoId,
            DocenteCargoUpdateRequest request, String authUsername) throws Exception {
        Usuario usuarioResponsable = usuarioRepository.findByUsername(authUsername)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario autenticado no encontrado"));

        if (!docenteRepository.existsById(docenteId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente no encontrado");
        }

        validarAccesoDocente(usuarioResponsable, docenteId);

        com.atlas.atlas_backend.cargo.Cargo cargo = cargoRepository.findById(cargoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cargo no encontrado"));

        if (cargo.getDesignacion() == null || !Objects.equals(cargo.getDesignacion().getUsuarioId(), docenteId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El cargo no está asignado al docente especificado");
        }

        Integer unidadId = getAdminUnidadId(usuarioResponsable);
        if (unidadId != null
                && (cargo.getUnidad() == null || !Objects.equals(cargo.getUnidad().getUnidadId(), unidadId))) {
            throw new AccessDeniedException("No tiene permisos para modificar cargos de otra unidad");
        }

        if (request.getCategoriaId() == null || request.getDedicacionId() == null ||
                request.getCaracterId() == null || request.getOrigenId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Los datos de categoría, dedicación, carácter y origen son obligatorios");
        }

        com.atlas.atlas_backend.categoria.Categoria categoria = categoriaRepository
                .findById(Objects.requireNonNull(request.getCategoriaId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));

        com.atlas.atlas_backend.dedicacion.Dedicacion dedicacion = dedicacionRepository
                .findById(Objects.requireNonNull(request.getDedicacionId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dedicación no encontrada"));

        com.atlas.atlas_backend.caracter.Caracter caracter = caracterRepository
                .findById(Objects.requireNonNull(request.getCaracterId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Carácter no encontrado"));

        com.atlas.atlas_backend.origen.Origen origen = origenRepository
                .findById(Objects.requireNonNull(request.getOrigenId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Origen no encontrado"));

        if (cargo.getHorasOcupadas() != null && cargo.getHorasOcupadas() > 0) {
            if (dedicacion.getDedicacionHoras() != null && dedicacion.getDedicacionHoras() < cargo.getHorasOcupadas()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Las horas de la dedicación (" + dedicacion.getDedicacionHoras()
                                + ") no pueden ser inferiores a las horas ocupadas (" + cargo.getHorasOcupadas() + ")");
            }
        }

        com.atlas.atlas_backend.designacion.Designacion designacion = cargo.getDesignacion();
        Docente docenteAfectado = docenteRepository.findById(docenteId).orElse(null);

        // Audit deltas for Designacion
        cambioService.registrarCambio("designaciones", "designacionNumeroResolucion",
                designacion.getDesignacionNumeroResolucion(), request.getNroResolucion(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());
        cambioService.registrarCambio("designaciones", "designacionFechaInicio",
                designacion.getDesignacionFechaInicio(), request.getFechaInicio(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());
        cambioService.registrarCambio("designaciones", "designacionFechaFin",
                designacion.getDesignacionFechaFin(), request.getFechaFin(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());
        if (request.getEstadoDesignacion() != null) {
            cambioService.registrarCambio("designaciones", "designacionEstadoActual",
                    designacion.getDesignacionEstadoActual(), request.getEstadoDesignacion(),
                    com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                    cargo.getUnidad());
            designacion.setDesignacionEstadoActual(request.getEstadoDesignacion());
        }

        designacion.setDesignacionNumeroResolucion(request.getNroResolucion());
        designacion.setDesignacionFechaInicio(request.getFechaInicio());
        designacion.setDesignacionFechaFin(request.getFechaFin());
        designacionRepository.save(designacion);

        // Audit deltas for Cargo
        String antCat = cargo.getCategoria() != null ? cargo.getCategoria().getCategoriaNombre() : null;
        cambioService.registrarCambio("cargos", "categoria", antCat, categoria.getCategoriaNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());

        String antDed = cargo.getDedicacion() != null ? cargo.getDedicacion().getDedicacionNombre() : null;
        cambioService.registrarCambio("cargos", "dedicacion", antDed, dedicacion.getDedicacionNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());

        String antCar = cargo.getCaracter() != null ? cargo.getCaracter().getCaracterNombre() : null;
        cambioService.registrarCambio("cargos", "caracter", antCar, caracter.getCaracterNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());

        String antOrig = cargo.getOrigen() != null ? cargo.getOrigen().getOrigenNombre() : null;
        cambioService.registrarCambio("cargos", "origen", antOrig, origen.getOrigenNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());

        cargo.setCategoria(categoria);
        cargo.setDedicacion(dedicacion);
        cargo.setCaracter(caracter);
        cargo.setOrigen(origen);
        cargoRepository.save(cargo);

        return getTeacherProfile(docenteId);
    }

    @Transactional
    public DocenteDetailsDTO modificarFuncionDocente(@NonNull Integer docenteId, @NonNull Integer funcionId,
            DocenteFuncionUpdateRequest request, String authUsername) throws Exception {
        Usuario usuarioResponsable = usuarioRepository.findByUsername(authUsername)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario autenticado no encontrado"));

        if (!docenteRepository.existsById(docenteId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Docente no encontrado");
        }

        validarAccesoDocente(usuarioResponsable, docenteId);

        com.atlas.atlas_backend.funcion.Funcion funcion = funcionRepository.findById(funcionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Función no encontrada"));

        com.atlas.atlas_backend.cargo.Cargo cargo = funcion.getCargo();
        if (cargo == null || cargo.getDesignacion() == null
                || !Objects.equals(cargo.getDesignacion().getUsuarioId(), docenteId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La función no pertenece a un cargo del docente indicado");
        }

        Integer unidadId = getAdminUnidadId(usuarioResponsable);
        if (unidadId != null
                && (cargo.getUnidad() == null || !Objects.equals(cargo.getUnidad().getUnidadId(), unidadId))) {
            throw new AccessDeniedException("No tiene permisos para modificar funciones de un cargo de otra unidad");
        }

        if (request.getMateriaId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La materia es obligatoria");
        }

        com.atlas.atlas_backend.materia.Materia materia = materiaRepository
                .findById(Objects.requireNonNull(request.getMateriaId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Materia no encontrada"));

        // Validate dedication hours limit
        int totalHorasOtrasFunciones = 0;
        List<com.atlas.atlas_backend.funcion.Funcion> funcionesDelCargo = funcionRepository
                .findByCargoIdIn(List.of(cargo.getId()));
        for (com.atlas.atlas_backend.funcion.Funcion f : funcionesDelCargo) {
            if (!Objects.equals(f.getId(), funcionId)) {
                totalHorasOtrasFunciones += (f.getHoras() != null ? f.getHoras() : 0);
            }
        }

        int maxHoras = cargo.getDedicacion() != null && cargo.getDedicacion().getDedicacionHoras() != null
                ? cargo.getDedicacion().getDedicacionHoras()
                : Integer.MAX_VALUE;

        if (totalHorasOtrasFunciones + request.getHoras() > maxHoras) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La cantidad de horas (" + (totalHorasOtrasFunciones + request.getHoras()) +
                            ") excede el límite de dedicación del cargo (" + maxHoras + " horas)");
        }

        // Audit deltas in cambios table
        Docente docenteAfectado = docenteRepository.findById(docenteId).orElse(null);
        cambioService.registrarCambio("funciones", "funcion_nombre", funcion.getNombre(), request.getNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());
        cambioService.registrarCambio("funciones", "funcion_horas", funcion.getHoras(), request.getHoras(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());
        String antMat = funcion.getMateria() != null ? funcion.getMateria().getNombre() : null;
        cambioService.registrarCambio("funciones", "materia", antMat, materia.getNombre(),
                com.atlas.atlas_backend.cambio.TipoOperacion.MODIFICACION, usuarioResponsable, docenteAfectado,
                cargo.getUnidad());

        funcion.setNombre(request.getNombre());
        funcion.setHoras(request.getHoras());
        funcion.setMateria(materia);
        funcionRepository.save(funcion);

        // Update cargo horasOcupadas
        cargo.setHorasOcupadas(totalHorasOtrasFunciones + request.getHoras());
        cargoRepository.save(cargo);

        return getTeacherProfile(docenteId);
    }
}
