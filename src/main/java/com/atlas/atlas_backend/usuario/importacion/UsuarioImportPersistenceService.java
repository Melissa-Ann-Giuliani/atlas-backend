package com.atlas.atlas_backend.usuario.importacion;

import com.atlas.atlas_backend.cambio.CambioService;
import com.atlas.atlas_backend.cambio.TipoOperacion;
import com.atlas.atlas_backend.tramite.EstadoTramite;
import com.atlas.atlas_backend.tramite.TipoTramite;
import com.atlas.atlas_backend.tramite.TramiteService;
import com.atlas.atlas_backend.unidad.Unidad;
import com.atlas.atlas_backend.usuario.AdminGlobal;
import com.atlas.atlas_backend.usuario.AdminGlobalRepository;
import com.atlas.atlas_backend.usuario.AdminUnidad;
import com.atlas.atlas_backend.usuario.AdminUnidadRepository;
import com.atlas.atlas_backend.usuario.Auditor;
import com.atlas.atlas_backend.usuario.AuditorRepository;
import com.atlas.atlas_backend.usuario.CargoAdminGlobal;
import com.atlas.atlas_backend.usuario.CargoAdminUnidad;
import com.atlas.atlas_backend.usuario.CargoAuditor;
import com.atlas.atlas_backend.usuario.Docente;
import com.atlas.atlas_backend.usuario.DocenteRepository;
import com.atlas.atlas_backend.usuario.Rol;
import com.atlas.atlas_backend.usuario.Usuario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class UsuarioImportPersistenceService {

    public enum RoleType {
        DOCENTE("Docente"),
        ADMIN_UNIDAD("Administrador de Unidad"),
        ADMIN_GLOBAL("Administrador Global"),
        AUDITOR("Auditor");

        private final String displayName;

        RoleType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public record DocenteRow(
            String hoja,
            int fila,
            String username,
            String apellido,
            String nombre,
            String emailInstitucional,
            String tipoDni,
            Long dni,
            Long cuil,
            Integer legajo,
            LocalDate fechaIngreso,
            String domicilio,
            Integer antigPrevia,
            String estado,
            List<String> telefonos) {
    }

    public record AdminUnidadRow(
            String hoja,
            int fila,
            String username,
            String apellido,
            String nombre,
            String correo,
            CargoAdminUnidad cargo,
            Unidad unidad,
            List<String> telefonos) {
    }

    public record AdminGlobalRow(
            String hoja,
            int fila,
            String username,
            String apellido,
            String nombre,
            String correo,
            CargoAdminGlobal cargo,
            List<String> telefonos) {
    }

    public record AuditorRow(
            String hoja,
            int fila,
            String username,
            String apellido,
            String nombre,
            String correo,
            CargoAuditor cargo,
            List<String> telefonos) {
    }

    public record ImportPlan(
            List<DocenteRow> docentes,
            List<AdminUnidadRow> adminUnidades,
            List<AdminGlobalRow> adminGlobales,
            List<AuditorRow> auditores,
            Rol docenteRol,
            Rol adminUnidadRol,
            Rol adminGlobalRol,
            Rol auditorRol) {
        public int totalRows() {
            return docentes.size() + adminUnidades.size() + adminGlobales.size() + auditores.size();
        }
    }

    public record WelcomeEmailTask(RoleType roleType, String email, String provisionalPassword) {
    }

    public record PersistenceResult(Map<String, Integer> creadosPorRol, List<WelcomeEmailTask> emailTasks) {
        public int totalCreados() {
            return creadosPorRol.values().stream()
                    .mapToInt(v -> v != null ? v : 0)
                    .sum();
        }
    }

    private final DocenteRepository docenteRepository;
    private final AdminUnidadRepository adminUnidadRepository;
    private final AdminGlobalRepository adminGlobalRepository;
    private final AuditorRepository auditorRepository;
    private final PasswordEncoder passwordEncoder;
    private final CambioService cambioService;
    private final TramiteService tramiteService;

    @Autowired
    public UsuarioImportPersistenceService(
            DocenteRepository docenteRepository,
            AdminUnidadRepository adminUnidadRepository,
            AdminGlobalRepository adminGlobalRepository,
            AuditorRepository auditorRepository,
            PasswordEncoder passwordEncoder,
            @Autowired(required = false) CambioService cambioService,
            @Autowired(required = false) TramiteService tramiteService) {
        this.docenteRepository = docenteRepository;
        this.adminUnidadRepository = adminUnidadRepository;
        this.adminGlobalRepository = adminGlobalRepository;
        this.auditorRepository = auditorRepository;
        this.passwordEncoder = passwordEncoder;
        this.cambioService = cambioService;
        this.tramiteService = tramiteService;
    }

    @Transactional(rollbackFor = Exception.class)
    public PersistenceResult persistAll(ImportPlan plan, Usuario responsable, Unidad unidadResponsable) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Integer> creadosPorRol = new LinkedHashMap<>();
        List<WelcomeEmailTask> emailTasks = new ArrayList<>();

        if (!plan.docentes().isEmpty()) {
            int count = 0;
            for (DocenteRow row : plan.docentes()) {
                String provisionalPassword = generateProvisionalPassword();

                Docente docente = new Docente();
                docente.setUsername(row.username());
                docente.setContrasenia(passwordEncoder.encode(provisionalPassword));
                docente.setCorreo(row.emailInstitucional());
                docente.setApellido(row.apellido());
                docente.setNombre(row.nombre());
                docente.setActivo(true);
                docente.setDebeCambiarContrasenia(true);
                docente.setFechaReset(now);
                docente.setRol(plan.docenteRol());

                docente.setTipoDni(row.tipoDni());
                docente.setDni(row.dni());
                docente.setCuil(row.cuil());
                docente.setLegajo(row.legajo());
                docente.setEmailInstitucional(row.emailInstitucional());
                docente.setFechaIngreso(row.fechaIngreso());
                docente.setDomicilio(row.domicilio());
                docente.setAntigPrevia(row.antigPrevia());
                docente.setEstado(row.estado());
                if (row.telefonos() != null && !row.telefonos().isEmpty()) {
                    docente.setTelefonos(new ArrayList<>(row.telefonos()));
                }

                Docente saved = docenteRepository.save(docente);
                if (cambioService != null) {
                    cambioService.registrarCambio("docentes", "registro", null, saved.getUsername(),
                            TipoOperacion.ALTA, responsable, saved, unidadResponsable);
                }
                if (tramiteService != null) {
                    tramiteService.registrarTramite(
                            TipoTramite.ALTA_DOCENTE,
                            EstadoTramite.REGISTRADO,
                            saved,
                            unidadResponsable,
                            responsable,
                            saved.getId(),
                            null,
                            "Alta masiva de docente: " + saved.getApellido() + ", " + saved.getNombre());
                }

                emailTasks.add(new WelcomeEmailTask(RoleType.DOCENTE, saved.getEmailInstitucional(), provisionalPassword));
                count++;
            }
            creadosPorRol.put(RoleType.DOCENTE.getDisplayName(), count);
        }

        if (!plan.adminUnidades().isEmpty()) {
            int count = 0;
            for (AdminUnidadRow row : plan.adminUnidades()) {
                String provisionalPassword = generateProvisionalPassword();

                AdminUnidad adminUnidad = new AdminUnidad();
                adminUnidad.setUsername(row.username());
                adminUnidad.setContrasenia(passwordEncoder.encode(provisionalPassword));
                adminUnidad.setCorreo(row.correo());
                adminUnidad.setApellido(row.apellido());
                adminUnidad.setNombre(row.nombre());
                adminUnidad.setCargoNombre(row.cargo());
                adminUnidad.setUnidad(row.unidad());
                adminUnidad.setActivo(true);
                adminUnidad.setDebeCambiarContrasenia(true);
                adminUnidad.setFechaReset(now);
                adminUnidad.setRol(plan.adminUnidadRol());
                if (row.telefonos() != null && !row.telefonos().isEmpty()) {
                    adminUnidad.setTelefonosUsuario(new ArrayList<>(row.telefonos()));
                }

                AdminUnidad saved = adminUnidadRepository.save(adminUnidad);
                if (cambioService != null) {
                    cambioService.registrarCambio("admin_de_unidad", "registro", null, saved.getUsername(),
                            TipoOperacion.ALTA, responsable, saved, row.unidad());
                }

                emailTasks.add(new WelcomeEmailTask(RoleType.ADMIN_UNIDAD, saved.getCorreo(), provisionalPassword));
                count++;
            }
            creadosPorRol.put(RoleType.ADMIN_UNIDAD.getDisplayName(), count);
        }

        if (!plan.adminGlobales().isEmpty()) {
            int count = 0;
            for (AdminGlobalRow row : plan.adminGlobales()) {
                String provisionalPassword = generateProvisionalPassword();

                AdminGlobal adminGlobal = new AdminGlobal();
                adminGlobal.setUsername(row.username());
                adminGlobal.setContrasenia(passwordEncoder.encode(provisionalPassword));
                adminGlobal.setCorreo(row.correo());
                adminGlobal.setApellido(row.apellido());
                adminGlobal.setNombre(row.nombre());
                adminGlobal.setCargoNombre(row.cargo());
                adminGlobal.setActivo(true);
                adminGlobal.setDebeCambiarContrasenia(true);
                adminGlobal.setFechaReset(now);
                adminGlobal.setRol(plan.adminGlobalRol());
                if (row.telefonos() != null && !row.telefonos().isEmpty()) {
                    adminGlobal.setTelefonosUsuario(new ArrayList<>(row.telefonos()));
                }

                AdminGlobal saved = adminGlobalRepository.save(adminGlobal);
                if (cambioService != null) {
                    cambioService.registrarCambio("admin_globales", "registro", null, saved.getUsername(),
                            TipoOperacion.ALTA, responsable, saved, null);
                }

                emailTasks.add(new WelcomeEmailTask(RoleType.ADMIN_GLOBAL, saved.getCorreo(), provisionalPassword));
                count++;
            }
            creadosPorRol.put(RoleType.ADMIN_GLOBAL.getDisplayName(), count);
        }

        if (!plan.auditores().isEmpty()) {
            int count = 0;
            for (AuditorRow row : plan.auditores()) {
                String provisionalPassword = generateProvisionalPassword();

                Auditor auditor = new Auditor();
                auditor.setUsername(row.username());
                auditor.setContrasenia(passwordEncoder.encode(provisionalPassword));
                auditor.setCorreo(row.correo());
                auditor.setApellido(row.apellido());
                auditor.setNombre(row.nombre());
                auditor.setCargoNombre(row.cargo());
                auditor.setActivo(true);
                auditor.setDebeCambiarContrasenia(true);
                auditor.setFechaReset(now);
                auditor.setRol(plan.auditorRol());
                if (row.telefonos() != null && !row.telefonos().isEmpty()) {
                    auditor.setTelefonosUsuario(new ArrayList<>(row.telefonos()));
                }

                Auditor saved = auditorRepository.save(auditor);
                if (cambioService != null) {
                    cambioService.registrarCambio("auditores", "registro", null, saved.getUsername(),
                            TipoOperacion.ALTA, responsable, saved, null);
                }

                emailTasks.add(new WelcomeEmailTask(RoleType.AUDITOR, saved.getCorreo(), provisionalPassword));
                count++;
            }
            creadosPorRol.put(RoleType.AUDITOR.getDisplayName(), count);
        }

        return new PersistenceResult(creadosPorRol, emailTasks);
    }

    private String generateProvisionalPassword() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
