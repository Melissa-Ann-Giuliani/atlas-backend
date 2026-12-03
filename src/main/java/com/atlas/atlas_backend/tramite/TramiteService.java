package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.Usuario;
import com.atlas.atlas_backend.usuario.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class TramiteService {

    private static final int MAX_NRO_RESOLUCION_LENGTH = 30;
    private static final int MAX_DESCRIPCION_LENGTH = 255;

    private final TramiteRepository repository;
    private final UsuarioRepository usuarioRepository;

    @Autowired(required = false)
    private AdminUnidadRepository adminUnidadRepository;

    @Autowired
    public TramiteService(TramiteRepository repository, UsuarioRepository usuarioRepository) {
        this.repository = repository;
        this.usuarioRepository = usuarioRepository;
    }

    public TramiteService(TramiteRepository repository) {
        this(repository, null);
    }

    @Transactional
    public Tramite registrarTramite(
            TipoTramite tipoTramite,
            EstadoTramite estado,
            Docente docente,
            Unidad unidad,
            Usuario usuarioResponsable,
            Integer entidadReferenciaId,
            String nroResolucion,
            String descripcion) {

        Usuario responsable = usuarioResponsable != null ? usuarioResponsable : resolveAuthenticatedUsuario();
        if (responsable == null || docente == null || tipoTramite == null) {
            return null;
        }

        Tramite tramite = new Tramite();
        tramite.setTipoTramite(tipoTramite);
        tramite.setFechaHora(LocalDateTime.now());
        tramite.setEstado(estado != null ? estado : EstadoTramite.REGISTRADO);
        tramite.setDocente(docente);
        tramite.setUnidad(unidad);
        tramite.setUsuarioResponsable(responsable);
        tramite.setEntidadReferenciaId(entidadReferenciaId);
        tramite.setNroResolucion(truncate(nroResolucion, MAX_NRO_RESOLUCION_LENGTH));
        tramite.setDescripcion(truncate(descripcion, MAX_DESCRIPCION_LENGTH));

        return repository.save(tramite);
    }

    @Transactional
    public void actualizarEstado(TipoTramite tipoTramite, Integer entidadReferenciaId, EstadoTramite nuevoEstado) {
        if (tipoTramite == null || entidadReferenciaId == null || nuevoEstado == null) {
            return;
        }
        List<Tramite> tramites = repository.findByTipoTramiteAndEntidadReferenciaId(tipoTramite, entidadReferenciaId);
        if (tramites.isEmpty()) {
            return;
        }
        for (Tramite tramite : tramites) {
            tramite.setEstado(nuevoEstado);
        }
        repository.saveAll(tramites);
    }

    @Transactional(readOnly = true)
    public Page<TramiteResponseDTO> consultarHistorial(
            Integer docenteId,
            String docente,
            TipoTramite tipoTramite,
            EstadoTramite estado,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Integer usuarioResponsableId,
            Integer unidadId,
            @NonNull Pageable pageable) {

        if (fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La fecha desde no puede ser posterior a la fecha hasta.");
        }

        Usuario authenticated = resolveAuthenticatedUsuario();
        Integer effectiveUnidadId = unidadId;

        if (authenticated instanceof AdminUnidad adminUnidad) {
            effectiveUnidadId = adminUnidad.getUnidad() != null ? adminUnidad.getUnidad().getUnidadId() : -1;
        } else if (isAdminUnidadRole(authenticated)) {
            effectiveUnidadId = resolveAdminUnidadId(authenticated);
        }

        Sort defaultSort = Sort.by(Sort.Order.desc("fechaHora"), Sort.Order.desc("id"));
        Sort effectiveSort = pageable.getSort().isSorted() ? pageable.getSort() : defaultSort;
        Pageable sortedPageable = pageable.isUnpaged()
                ? Pageable.unpaged(Objects.requireNonNull(effectiveSort))
                : PageRequest.of(
                        pageable.getPageNumber(),
                        pageable.getPageSize(),
                        Objects.requireNonNull(effectiveSort));

        Specification<Tramite> spec = TramiteSpecification.withFilters(
                docenteId,
                docente,
                tipoTramite,
                estado,
                fechaDesde,
                fechaHasta,
                usuarioResponsableId,
                effectiveUnidadId);

        return repository.findAll(spec, sortedPageable).map(this::toResponseDTO);
    }

    public Usuario resolveAuthenticatedUsuario() {
        if (usuarioRepository == null) {
            return null;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        return usuarioRepository.findByUsername(auth.getName()).orElse(null);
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

    private Integer resolveAdminUnidadId(Usuario usuario) {
        if (adminUnidadRepository != null && usuario != null && usuario.getId() != null) {
            return adminUnidadRepository.findById(Objects.requireNonNull(usuario.getId()))
                    .filter(au -> au.getUnidad() != null)
                    .map(au -> au.getUnidad().getUnidadId())
                    .orElse(-1);
        }
        return -1;
    }

    private TramiteResponseDTO toResponseDTO(Tramite tramite) {
        TramiteResponseDTO.UsuarioResumenDTO responsableDto = null;
        if (tramite.getUsuarioResponsable() != null) {
            Usuario u = tramite.getUsuarioResponsable();
            responsableDto = TramiteResponseDTO.UsuarioResumenDTO.builder()
                    .id(u.getId())
                    .username(u.getUsername())
                    .nombre(u.getNombre())
                    .apellido(u.getApellido())
                    .build();
        }

        Integer docenteId = null;
        String docenteNombreCompleto = null;
        if (tramite.getDocente() != null) {
            Docente d = tramite.getDocente();
            docenteId = d.getId();
            docenteNombreCompleto = formatNombreCompleto(d.getApellido(), d.getNombre());
        }

        return TramiteResponseDTO.builder()
                .id(tramite.getId())
                .tipoTramite(tramite.getTipoTramite() != null ? tramite.getTipoTramite().name() : null)
                .fechaHora(tramite.getFechaHora())
                .estado(tramite.getEstado() != null ? tramite.getEstado().name() : null)
                .usuarioResponsable(responsableDto)
                .docenteId(docenteId)
                .docenteNombreCompleto(docenteNombreCompleto)
                .unidadId(tramite.getUnidad() != null ? tramite.getUnidad().getUnidadId() : null)
                .nroResolucion(tramite.getNroResolucion())
                .descripcion(tramite.getDescripcion())
                .build();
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

    private String truncate(String val, int maxLength) {
        if (val == null) {
            return null;
        }
        String trimmed = val.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
