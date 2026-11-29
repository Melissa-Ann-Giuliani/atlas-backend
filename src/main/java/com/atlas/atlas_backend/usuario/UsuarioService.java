package com.atlas.atlas_backend.usuario;

import com.atlas.atlas_backend.cambio.CambioService;
import com.atlas.atlas_backend.cambio.TipoOperacion;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.designacion.Designacion;
import com.atlas.atlas_backend.designacion.DesignacionRepository;
import org.springframework.beans.factory.annotation.Autowired;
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
    private CambioService cambioService;

    private static final Set<String> INACTIVE_DESIGNACION_ESTADOS = Set.of("finalizada", "cancelada", "baja");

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
        return rolNombre.trim().toUpperCase()
                .replace("ADMINISTRADOR GLOBAL", "ADMIN_GLOBAL")
                .replace("ADMINISTRADOR DE UNIDAD", "ADMIN_UNIDAD")
                .replace("ADMIN DE UNIDAD", "ADMIN_UNIDAD")
                .replace(" ", "_");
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
}
