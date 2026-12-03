package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.cambio.CambioService;
import com.atlas.atlas_backend.cambio.TipoOperacion;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.TramiteService;
import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.cargo.CargoRepository;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import com.atlas.atlas_backend.licencia.Licencia;
import com.atlas.atlas_backend.licencia.LicenciaExpirationService;
import com.atlas.atlas_backend.licencia.LicenciaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;

@Service
public class UsuarioService {

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private DocenteRepository docenteRepository;

    @Autowired
    private AdminGlobalRepository adminGlobalRepository;

    @Autowired
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    private AuditorRepository auditorRepository;

    @Autowired
    private DesignacionRepository designacionRepository;

    @Autowired
    private CargoRepository cargoRepository;

    @Autowired
    private LicenciaRepository licenciaRepository;

    @Autowired
    private CambioService cambioService;

    @Autowired(required = false)
    private TramiteService tramiteService;

    private static final Set<String> INACTIVE_DESIGNACION_ESTADOS = Set.of("finalizada", "cancelada", "baja");
    private static final Set<String> INACTIVE_CARGO_ESTADOS = Set.of("dado de baja", "inactivo", "baja", "finalizado", "libre");

    private record CargoConDesignacion(Designacion designacion, Cargo cargo) {}

    private record AdminUnidadHistorialInfo(CargoAdminUnidad cargoNombre, String unidadNombre) {}

    private static final Comparator<CargoConDesignacion> CARGO_RECENCY_COMPARATOR = Comparator
            .<CargoConDesignacion, LocalDate>comparing(
                    item -> item.designacion() != null ? item.designacion().getDesignacionFechaInicio() : null,
                    Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(
                    item -> item.cargo() != null ? item.cargo().getFechaCreacion() : null,
                    Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(
                    item -> item.cargo() != null ? item.cargo().getId() : null,
                    Comparator.nullsLast(Comparator.reverseOrder()));

    @Transactional(readOnly = true)
    public Map<String, Object> obtenerPerfilActual(String authUsername) {
        if (authUsername == null || authUsername.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }

        Usuario u = usuarioRepository.findByUsername(authUsername.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        Map<String, Object> map = new HashMap<>();
        map.put("id", u.getId());
        map.put("usuarioId", u.getId());
        map.put("username", u.getUsername());
        map.put("nombre", u.getNombre());
        map.put("apellido", u.getApellido());
        map.put("correo", u.getCorreo());
        map.put("emailInstitucional", u.getCorreo());
        map.put("activo", u.getActivo());

        String rolRaw = u.getRol() != null ? u.getRol().getNombre() : null;
        map.put("rol", normalizeRoleName(rolRaw));
        if (rolRaw != null) {
            map.put("rolNombre", rolRaw);
        }

        List<String> telefonos = u.getTelefonosUsuario() != null
                ? new ArrayList<>(u.getTelefonosUsuario())
                : new ArrayList<>();
        map.put("telefonos", telefonos);

        if (u.getFechaCreacion() != null) {
            String fechaStr = u.getFechaCreacion().toString();
            map.put("fechaCreacion", fechaStr);
            map.put("fechaIngreso", fechaStr);
        } else {
            map.put("fechaCreacion", null);
            map.put("fechaIngreso", null);
        }

        if (u.getId() != null) {
            Integer userId = Objects.requireNonNull(u.getId());

            adminGlobalRepository.findById(userId).ifPresent(ag -> {
                if (ag.getCargoNombre() != null) {
                    map.put("cargo", ag.getCargoNombre().name());
                    map.put("cargoNombre", ag.getCargoNombre().name());
                }
            });

            adminUnidadRepository.findById(userId).ifPresent(au -> {
                if (au.getCargoNombre() != null) {
                    map.put("cargo", au.getCargoNombre().name());
                    map.put("cargoNombre", au.getCargoNombre().name());
                    map.put("cargoLabel", au.getCargoNombre().getLabel());
                }
                if (au.getUnidad() != null) {
                    map.put("unidadId", au.getUnidad().getUnidadId());
                    map.put("unidad", au.getUnidad().getUnidadNombre());
                    map.put("unidadNombre", au.getUnidad().getUnidadNombre());
                    if (au.getUnidad().getTipoUnidad() != null) {
                        map.put("tipoUnidadId", au.getUnidad().getTipoUnidad().getTipoUnidadId());
                        map.put("dependencia", au.getUnidad().getTipoUnidad().getTipoUnidadId());
                        map.put("tipoUnidadNombre", au.getUnidad().getTipoUnidad().getTipoUnidadNombre());
                    }
                }
            });

            auditorRepository.findById(userId).ifPresent(aud -> {
                if (aud.getCargoNombre() != null) {
                    map.put("cargo", aud.getCargoNombre().name());
                    map.put("cargoNombre", aud.getCargoNombre().name());
                }
            });

            docenteRepository.findById(userId).ifPresent(doc -> {
                if (doc.getDni() != null) {
                    map.put("dni", String.valueOf(doc.getDni()));
                }
                if (doc.getCuil() != null) {
                    map.put("cuil", String.valueOf(doc.getCuil()));
                }
                if (doc.getTipoDni() != null) {
                    map.put("tipoDni", doc.getTipoDni());
                }
                if (doc.getDomicilio() != null) {
                    map.put("domicilio", doc.getDomicilio());
                }
                if (doc.getEmailInstitucional() != null && !doc.getEmailInstitucional().isBlank()) {
                    map.put("emailInstitucional", doc.getEmailInstitucional());
                }
                if (doc.getFechaIngreso() != null) {
                    map.put("fechaIngreso", doc.getFechaIngreso().toString());
                }
                if (doc.getAntigPrevia() != null) {
                    map.put("antigPrevia", doc.getAntigPrevia());
                }
                if (doc.getLegajo() != null) {
                    map.put("legajo", doc.getLegajo());
                }
                if (doc.getEstado() != null) {
                    map.put("estado", doc.getEstado());
                }
                if (telefonos.isEmpty() && doc.getTelefonos() != null && !doc.getTelefonos().isEmpty()) {
                    map.put("telefonos", new ArrayList<>(doc.getTelefonos()));
                }
            });
        }

        return map;
    }

    private String normalizeRoleName(String rolNombre) {
        if (rolNombre == null) {
            return null;
        }
        String normalized = rolNombre.trim().toUpperCase().replace(" ", "_");
        return switch (normalized) {
            case "ADMINISTRADOR_GLOBAL" -> "ADMIN_GLOBAL";
            case "ADMINISTRADOR_DE_UNIDAD", "ADMIN_DE_UNIDAD" -> "ADMIN_UNIDAD";
            default -> normalized;
        };
    }

    @Transactional
    public Map<String, Object> darDeBajaUsuario(@NonNull Integer id, String authUsername) {
        if (authUsername == null || authUsername.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }

        Usuario targetUser = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));

        Usuario usuarioResponsable = usuarioRepository.findByUsername(authUsername)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario autenticado no encontrado"));

        // R1: Self-decommission check
        if (targetUser.getUsername() != null && targetUser.getUsername().equalsIgnoreCase(authUsername.trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No puede darse de baja a sí mismo");
        }

        // Check if already inactive
        if (Boolean.FALSE.equals(targetUser.getActivo())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El usuario ya se encuentra inactivo");
        }

        // B1: Cargos vigentes check for Docente
        Optional<Docente> docenteOpt = docenteRepository.findById(id);
        if (docenteOpt.isPresent()) {
            List<Designacion> designaciones = designacionRepository.findByUsuarioId(id);
            LocalDate today = LocalDate.now();

            boolean tieneCargosVigentes = designaciones.stream().anyMatch(d -> {
                String estado = d.getDesignacionEstadoActual() != null ? d.getDesignacionEstadoActual().trim().toLowerCase() : "";
                boolean estadoActivo = !INACTIVE_DESIGNACION_ESTADOS.contains(estado);
                boolean fechaVigente = d.getDesignacionFechaFin() == null || !d.getDesignacionFechaFin().isBefore(today);
                return estadoActivo && fechaVigente;
            });

            if (tieneCargosVigentes) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede dar de baja el usuario porque posee cargos vigentes");
            }
        }

        Unidad unidadAfectada = null;
        if (targetUser instanceof AdminUnidad au) {
            unidadAfectada = au.getUnidad();
        } else if (usuarioResponsable instanceof AdminUnidad auResp) {
            unidadAfectada = auResp.getUnidad();
        }

        // Perform deactivation and audit on usuarios table
        cambioService.registrarCambio("usuarios", "usuario_activo", "true", "false",
                TipoOperacion.BAJA, usuarioResponsable, targetUser, unidadAfectada);
        targetUser.setActivo(false);
        targetUser.incrementTokenVersion();
        usuarioRepository.save(targetUser);

        // Sub-entity synchronization for Docente
        if (docenteOpt.isPresent()) {
            Docente docente = docenteOpt.get();
            String prevEstado = docente.getEstado();
            cambioService.registrarCambio("docentes", "docente_estado", prevEstado, "Inactivo",
                    TipoOperacion.BAJA, usuarioResponsable, docente, unidadAfectada);
            docente.setEstado("Inactivo");
            docenteRepository.save(docente);

            if (tramiteService != null) {
                tramiteService.registrarTramite(
                        TipoTramite.BAJA_DOCENTE,
                        EstadoTramite.REGISTRADO,
                        docente,
                        unidadAfectada,
                        usuarioResponsable,
                        docente.getId(),
                        null,
                        "Baja de docente");
            }
        }

        // Build response map
        Map<String, Object> usuarioMap = buildUsuarioSummaryMap(targetUser, docenteOpt.orElse(null));

        Map<String, Object> response = new HashMap<>();
        response.put("message", "Usuario dado de baja exitosamente");
        response.put("usuario", usuarioMap);

        return response;
    }

    private Map<String, Object> buildUsuarioSummaryMap(Usuario u, Docente doc) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", u.getId());
        map.put("usuarioId", u.getId());
        map.put("username", u.getUsername());
        map.put("nombre", u.getNombre());
        map.put("apellido", u.getApellido());
        map.put("correo", u.getCorreo());
        map.put("activo", u.getActivo());
        if (u.getRol() != null) {
            map.put("rol", u.getRol().getNombre());
        }

        if (doc != null) {
            map.put("estado", doc.getEstado());
            if (doc.getDni() != null) {
                map.put("dni", String.valueOf(doc.getDni()));
            }
            if (doc.getCuil() != null) {
                map.put("cuil", String.valueOf(doc.getCuil()));
            }
            if (doc.getLegajo() != null) {
                map.put("legajo", doc.getLegajo());
            }
        } else if (u.getId() != null) {
            Integer userId = Objects.requireNonNull(u.getId());
            adminGlobalRepository.findById(userId).ifPresent(ag -> {
                if (ag.getCargoNombre() != null) {
                    map.put("cargo", ag.getCargoNombre().name());
                    map.put("cargoNombre", ag.getCargoNombre().name());
                }
            });

            adminUnidadRepository.findById(userId).ifPresent(au -> {
                if (au.getCargoNombre() != null) {
                    map.put("cargo", au.getCargoNombre().name());
                    map.put("cargoNombre", au.getCargoNombre().name());
                }
                if (au.getUnidad() != null) {
                    map.put("unidadId", au.getUnidad().getUnidadId());
                    map.put("unidad", au.getUnidad().getUnidadNombre());
                }
            });

            auditorRepository.findById(userId).ifPresent(aud -> {
                if (aud.getCargoNombre() != null) {
                    map.put("cargo", aud.getCargoNombre().name());
                    map.put("cargoNombre", aud.getCargoNombre().name());
                }
            });
        }

        return map;
    }

    @Transactional(readOnly = true)
    public Page<UsuarioHistorialDTO> consultarHistorialUsuarios(
            String search,
            String rol,
            String estado,
            Integer unidadId,
            Pageable pageable,
            String authUsername) {
        if (authUsername == null || authUsername.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }

        Usuario authUser = usuarioRepository.findByUsername(authUsername.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario autenticado no encontrado"));

        Pageable effectivePageable = pageable != null ? pageable : PageRequest.of(0, 20);
        String normalizedAuthRole = normalizeRoleName(authUser.getRol() != null ? authUser.getRol().getNombre() : null);

        Integer effectiveUnidadId;
        if ("ADMIN_UNIDAD".equals(normalizedAuthRole)) {
            Integer authUserId = authUser.getId();
            if (authUserId == null) {
                return Page.empty(effectivePageable);
            }
            Optional<Integer> unidadIdOpt = adminUnidadRepository.findUnidadIdByUsuarioId(authUserId);
            if (unidadIdOpt.isEmpty() || unidadIdOpt.get() == null) {
                return Page.empty(effectivePageable);
            }
            effectiveUnidadId = unidadIdOpt.get();
        } else if ("ADMIN_GLOBAL".equals(normalizedAuthRole) || "AUDITOR".equals(normalizedAuthRole)) {
            effectiveUnidadId = unidadId;
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No tiene permisos para consultar el historial de usuarios");
        }

        String cleanSearch = (search != null && !search.trim().isEmpty()) ? search.trim() : null;
        String cleanRol = normalizeRoleFilter(rol);
        String cleanEstado = normalizeEstadoFilter(estado);
        LocalDate today = LocalDate.now();

        Page<Usuario> usuariosPage = usuarioRepository.findHistorialUsuarios(
                cleanSearch, cleanRol, cleanEstado, effectiveUnidadId, today, effectivePageable);

        List<Usuario> usuarios = usuariosPage.getContent();
        if (usuarios.isEmpty()) {
            return new PageImpl<>(new ArrayList<>(), effectivePageable, usuariosPage.getTotalElements());
        }

        List<Integer> userIds = new ArrayList<>();
        for (Usuario u : usuarios) {
            if (u != null && u.getId() != null) {
                userIds.add(u.getId());
            }
        }

        Map<Integer, CargoAdminGlobal> adminGlobalCargos = new HashMap<>();
        Map<Integer, AdminUnidadHistorialInfo> adminUnidadInfos = new HashMap<>();
        Map<Integer, CargoAuditor> auditorCargos = new HashMap<>();
        Map<Integer, String> docenteEstados = new HashMap<>();

        if (!userIds.isEmpty()) {
            for (Object[] row : adminGlobalRepository.findCargoNombresByIds(userIds)) {
                if (row != null && row.length >= 2 && row[0] instanceof Integer uid) {
                    adminGlobalCargos.putIfAbsent(uid, (CargoAdminGlobal) row[1]);
                }
            }

            for (Object[] row : adminUnidadRepository.findHistorialInfoByIds(userIds)) {
                if (row != null && row.length >= 3 && row[0] instanceof Integer uid) {
                    adminUnidadInfos.putIfAbsent(uid,
                            new AdminUnidadHistorialInfo((CargoAdminUnidad) row[1], (String) row[2]));
                }
            }

            for (Object[] row : auditorRepository.findCargoNombresByIds(userIds)) {
                if (row != null && row.length >= 2 && row[0] instanceof Integer uid) {
                    auditorCargos.putIfAbsent(uid, (CargoAuditor) row[1]);
                }
            }

            for (Object[] row : docenteRepository.findHistorialEstadosByIds(userIds)) {
                if (row != null && row.length >= 2 && row[0] instanceof Integer uid) {
                    docenteEstados.putIfAbsent(uid, (String) row[1]);
                }
            }
        }

        Map<Integer, List<Designacion>> designacionesByUserId = new HashMap<>();
        Map<Integer, List<Cargo>> cargosByDesignacionId = new HashMap<>();
        Map<Integer, List<Licencia>> licenciasByDesignacionId = new HashMap<>();

        if (!docenteEstados.isEmpty()) {
            List<Integer> docenteIds = new ArrayList<>(docenteEstados.keySet());
            List<Designacion> designaciones = designacionRepository.findByUsuarioIdIn(docenteIds);
            List<Integer> designacionIds = new ArrayList<>();
            for (Designacion des : designaciones) {
                if (des != null && des.getUsuarioId() != null) {
                    designacionesByUserId.computeIfAbsent(des.getUsuarioId(), k -> new ArrayList<>()).add(des);
                    if (des.getDesignacionId() != null) {
                        designacionIds.add(des.getDesignacionId());
                    }
                }
            }

            if (!designacionIds.isEmpty()) {
                for (Cargo cargo : cargoRepository.findByDesignacionDesignacionIdIn(designacionIds)) {
                    if (cargo != null && cargo.getDesignacion() != null
                            && cargo.getDesignacion().getDesignacionId() != null) {
                        cargosByDesignacionId
                                .computeIfAbsent(cargo.getDesignacion().getDesignacionId(), k -> new ArrayList<>())
                                .add(cargo);
                    }
                }

                for (Licencia licencia : licenciaRepository.findByDesignacionDesignacionIdIn(designacionIds)) {
                    if (licencia != null && licencia.getDesignacion() != null
                            && licencia.getDesignacion().getDesignacionId() != null) {
                        licenciasByDesignacionId
                                .computeIfAbsent(licencia.getDesignacion().getDesignacionId(), k -> new ArrayList<>())
                                .add(licencia);
                    }
                }
            }
        }

        List<UsuarioHistorialDTO> dtos = new ArrayList<>(usuarios.size());
        for (Usuario u : usuarios) {
            Integer uid = u.getId();
            boolean isDocente = uid != null && docenteEstados.containsKey(uid);
            dtos.add(mapToHistorialDTO(
                    u,
                    uid != null ? adminGlobalCargos.get(uid) : null,
                    uid != null ? adminUnidadInfos.get(uid) : null,
                    uid != null ? auditorCargos.get(uid) : null,
                    isDocente,
                    isDocente ? docenteEstados.get(uid) : null,
                    uid != null ? designacionesByUserId.getOrDefault(uid, List.of()) : List.of(),
                    cargosByDesignacionId,
                    licenciasByDesignacionId,
                    today));
        }

        return new PageImpl<>(dtos, effectivePageable, usuariosPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<UsuarioHistorialDTO> obtenerHistorialUsuariosParaExportar(
            String search,
            String rol,
            String estado,
            Integer unidadId,
            String authUsername) {
        return consultarHistorialUsuarios(search, rol, estado, unidadId, Pageable.unpaged(), authUsername).getContent();
    }

    private UsuarioHistorialDTO mapToHistorialDTO(
            Usuario u,
            CargoAdminGlobal agCargo,
            AdminUnidadHistorialInfo auInfo,
            CargoAuditor audCargo,
            boolean isDocente,
            String docenteEstado,
            List<Designacion> docDesigs,
            Map<Integer, List<Cargo>> cargosByDesigId,
            Map<Integer, List<Licencia>> licenciasByDesigId,
            LocalDate today) {

        List<Licencia> docLicencias = new ArrayList<>();
        for (Designacion des : docDesigs) {
            if (des != null && des.getDesignacionId() != null) {
                docLicencias.addAll(licenciasByDesigId.getOrDefault(des.getDesignacionId(), List.of()));
            }
        }

        String estado = deriveHistorialEstado(u, isDocente, docenteEstado, docLicencias, today);
        String cargo = resolveHistorialCargo(agCargo, auInfo, audCargo, isDocente, docDesigs, cargosByDesigId, today);
        String unidad = resolveHistorialUnidad(auInfo, isDocente, docDesigs, cargosByDesigId, today);

        return UsuarioHistorialDTO.builder()
                .id(u.getId())
                .apellido(u.getApellido())
                .nombre(u.getNombre())
                .apellidoYNombre(formatApellidoYNombre(u.getApellido(), u.getNombre()))
                .estado(estado)
                .fechaCreacion(u.getFechaCreacion())
                .rol(u.getRol() != null ? u.getRol().getNombre() : null)
                .cargo(cargo)
                .ultimoAcceso(u.getUltimoAcceso())
                .unidad(unidad)
                .build();
    }

    private String deriveHistorialEstado(
            Usuario u,
            boolean isDocente,
            String docenteEstado,
            List<Licencia> docLicencias,
            LocalDate today) {
        if (!Boolean.TRUE.equals(u.getActivo())) {
            return "Dado de baja";
        }
        if (isDocente) {
            boolean estadoDocenteLicencia = docenteEstado != null
                    && docenteEstado.trim().equalsIgnoreCase("Licencia");
            boolean tieneLicenciaVigente = docLicencias.stream()
                    .anyMatch(l -> LicenciaExpirationService.isLicenciaActiva(l, today));
            if (estadoDocenteLicencia || tieneLicenciaVigente) {
                return "De licencia";
            }
        }
        return "Activo";
    }

    private String resolveHistorialCargo(
            CargoAdminGlobal agCargo,
            AdminUnidadHistorialInfo auInfo,
            CargoAuditor audCargo,
            boolean isDocente,
            List<Designacion> docDesigs,
            Map<Integer, List<Cargo>> cargosByDesigId,
            LocalDate today) {
        String adminCargo = null;
        if (agCargo != null) {
            adminCargo = agCargo.getLabel();
        } else if (auInfo != null && auInfo.cargoNombre() != null) {
            adminCargo = auInfo.cargoNombre().getLabel();
        } else if (audCargo != null) {
            adminCargo = audCargo.getLabel();
        }
        if (adminCargo != null) {
            return isDocente ? adminCargo + ", Docente" : adminCargo;
        }
        if (isDocente) {
            List<CargoConDesignacion> allCargos = collectCargosConDesignacion(docDesigs, cargosByDesigId);
            if (allCargos.isEmpty()) {
                return null;
            }

            Set<String> activeCategorias = new LinkedHashSet<>();
            for (CargoConDesignacion item : allCargos) {
                if (isDesignacionVigente(item.designacion(), today) && isCargoVigente(item.cargo())) {
                    String catNombre = extractCategoriaNombre(item.cargo());
                    if (catNombre != null) {
                        activeCategorias.add(catNombre);
                    }
                }
            }
            if (!activeCategorias.isEmpty()) {
                return String.join(", ", activeCategorias);
            }

            return allCargos.stream()
                    .sorted(CARGO_RECENCY_COMPARATOR)
                    .map(item -> extractCategoriaNombre(item.cargo()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    private String resolveHistorialUnidad(
            AdminUnidadHistorialInfo auInfo,
            boolean isDocente,
            List<Designacion> docDesigs,
            Map<Integer, List<Cargo>> cargosByDesigId,
            LocalDate today) {
        if (auInfo != null && auInfo.unidadNombre() != null && !auInfo.unidadNombre().trim().isEmpty()) {
            return auInfo.unidadNombre();
        }
        if (isDocente) {
            List<CargoConDesignacion> allCargos = collectCargosConDesignacion(docDesigs, cargosByDesigId);
            if (allCargos.isEmpty()) {
                return null;
            }

            Set<String> activeUnidades = new LinkedHashSet<>();
            for (CargoConDesignacion item : allCargos) {
                if (isDesignacionVigente(item.designacion(), today) && isCargoVigente(item.cargo())) {
                    String unidadNombre = extractUnidadNombre(item.cargo());
                    if (unidadNombre != null) {
                        activeUnidades.add(unidadNombre);
                    }
                }
            }
            if (!activeUnidades.isEmpty()) {
                return String.join(", ", activeUnidades);
            }

            return allCargos.stream()
                    .sorted(CARGO_RECENCY_COMPARATOR)
                    .map(item -> extractUnidadNombre(item.cargo()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    private List<CargoConDesignacion> collectCargosConDesignacion(
            List<Designacion> docDesigs,
            Map<Integer, List<Cargo>> cargosByDesigId) {
        List<CargoConDesignacion> result = new ArrayList<>();
        for (Designacion des : docDesigs) {
            if (des == null || des.getDesignacionId() == null) {
                continue;
            }
            for (Cargo cargo : cargosByDesigId.getOrDefault(des.getDesignacionId(), List.of())) {
                if (cargo != null) {
                    result.add(new CargoConDesignacion(des, cargo));
                }
            }
        }
        return result;
    }

    private boolean isDesignacionVigente(Designacion d, LocalDate today) {
        if (d == null) {
            return false;
        }
        String estado = d.getDesignacionEstadoActual() != null
                ? d.getDesignacionEstadoActual().trim().toLowerCase()
                : "";
        boolean estadoActivo = !INACTIVE_DESIGNACION_ESTADOS.contains(estado);
        boolean fechaVigente = d.getDesignacionFechaFin() == null || !d.getDesignacionFechaFin().isBefore(today);
        return estadoActivo && fechaVigente;
    }

    private boolean isCargoVigente(Cargo c) {
        if (c == null) {
            return false;
        }
        String estado = c.getEstado() != null ? c.getEstado().trim().toLowerCase() : "";
        return !INACTIVE_CARGO_ESTADOS.contains(estado);
    }

    private String extractCategoriaNombre(Cargo cargo) {
        if (cargo == null || cargo.getCategoria() == null || cargo.getCategoria().getCategoriaNombre() == null) {
            return null;
        }
        String nombre = cargo.getCategoria().getCategoriaNombre().trim();
        return nombre.isEmpty() ? null : nombre;
    }

    private String extractUnidadNombre(Cargo cargo) {
        if (cargo == null || cargo.getUnidad() == null || cargo.getUnidad().getUnidadNombre() == null) {
            return null;
        }
        String nombre = cargo.getUnidad().getUnidadNombre().trim();
        return nombre.isEmpty() ? null : nombre;
    }

    private String formatApellidoYNombre(String apellido, String nombre) {
        String cleanApellido = apellido != null ? apellido.trim() : "";
        String cleanNombre = nombre != null ? nombre.trim() : "";
        if (!cleanApellido.isEmpty() && !cleanNombre.isEmpty()) {
            return cleanApellido + ", " + cleanNombre;
        }
        return !cleanApellido.isEmpty() ? cleanApellido : cleanNombre;
    }

    private String normalizeRoleFilter(String rol) {
        if (rol == null || rol.trim().isEmpty()) {
            return null;
        }
        return normalizeRoleName(rol);
    }

    private String normalizeEstadoFilter(String estado) {
        if (estado == null || estado.trim().isEmpty()) {
            return null;
        }
        String clean = estado.trim().toLowerCase();
        return switch (clean) {
            case "dado de baja", "dado_de_baja", "baja", "inactivo" -> "Dado de baja";
            case "de licencia", "de_licencia", "licencia" -> "De licencia";
            case "activo", "activa" -> "Activo";
            default -> estado.trim();
        };
    }
}
