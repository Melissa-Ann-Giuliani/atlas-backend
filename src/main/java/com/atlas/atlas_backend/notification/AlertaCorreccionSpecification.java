package com.atlas.atlas_backend.notification;

import com.atlas.atlas_backend.cargo.Cargo;
import com.atlas.atlas_backend.designacion.Designacion;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.NonNull;

import java.util.ArrayList;
import java.util.List;

public final class AlertaCorreccionSpecification {

    private AlertaCorreccionSpecification() {
    }

    public static @NonNull Specification<AlertaCorreccion> withFilters(
            EstadoAlertaCorreccion estado,
            Integer docenteId,
            Integer unidadId) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (estado != null) {
                predicates.add(cb.equal(root.get("estado"), estado));
            }

            if (docenteId != null) {
                predicates.add(cb.equal(root.get("docente").get("id"), docenteId));
            }

            if (unidadId != null) {
                Subquery<Integer> subquery = query.subquery(Integer.class);
                Root<Cargo> cargoRoot = subquery.from(Cargo.class);
                Join<Cargo, Designacion> designacionJoin = cargoRoot.join("designacion");
                subquery.select(cb.literal(1))
                        .where(
                                cb.equal(designacionJoin.get("usuarioId"), root.get("docente").get("id")),
                                cb.equal(cargoRoot.get("unidad").get("unidadId"), unidadId));
                predicates.add(cb.exists(subquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
