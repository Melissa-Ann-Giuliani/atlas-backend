package com.atlas.atlas_backend.tramite;

import com.atlas.atlas_backend.usuario.Docente;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.NonNull;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class TramiteSpecification {

    private TramiteSpecification() {
    }

    @NonNull
    public static Specification<Tramite> withFilters(
            Integer docenteId,
            String docente,
            TipoTramite tipoTramite,
            EstadoTramite estado,
            LocalDate fechaDesde,
            LocalDate fechaHasta,
            Integer usuarioResponsableId,
            Integer unidadId) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (unidadId != null) {
                predicates.add(cb.equal(root.get("unidad").get("unidadId"), unidadId));
            }

            if (docenteId != null) {
                predicates.add(cb.equal(root.get("docente").get("id"), docenteId));
            }

            if (docente != null && !docente.isBlank()) {
                String pattern = "%" + docente.trim().toLowerCase() + "%";
                Join<Tramite, Docente> docenteJoin = root.join("docente", JoinType.INNER);
                Predicate byNombre = cb.like(cb.lower(docenteJoin.get("nombre")), pattern);
                Predicate byApellido = cb.like(cb.lower(docenteJoin.get("apellido")), pattern);
                Predicate byFullName = cb.like(
                        cb.lower(cb.concat(cb.concat(docenteJoin.get("apellido"), " "), docenteJoin.get("nombre"))),
                        pattern);
                Predicate byReverseFullName = cb.like(
                        cb.lower(cb.concat(cb.concat(docenteJoin.get("nombre"), " "), docenteJoin.get("apellido"))),
                        pattern);
                predicates.add(cb.or(byNombre, byApellido, byFullName, byReverseFullName));
            }

            if (tipoTramite != null) {
                predicates.add(cb.equal(root.get("tipoTramite"), tipoTramite));
            }

            if (estado != null) {
                predicates.add(cb.equal(root.get("estado"), estado));
            }

            if (fechaDesde != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("fechaHora"), fechaDesde.atStartOfDay()));
            }

            if (fechaHasta != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("fechaHora"), fechaHasta.atTime(LocalTime.MAX)));
            }

            if (usuarioResponsableId != null) {
                predicates.add(cb.equal(root.get("usuarioResponsable").get("id"), usuarioResponsableId));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
