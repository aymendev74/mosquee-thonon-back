package org.mosqueethonon.adhesion.repository.specification;

import org.mosqueethonon.adhesion.entity.AdhesionLightEntity;
import org.mosqueethonon.adhesion.v1.criteria.AdhesionCriteria;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AdhesionLightEntitySpecifications {

    public static Specification<AdhesionLightEntity> withCriteria(AdhesionCriteria criteria) {
        return (Root<AdhesionLightEntity> root, CriteriaQuery<?> query, CriteriaBuilder builder) -> {
            // Always order by dateInscription desc
            query.orderBy(builder.desc(root.get("dateInscription")));

            List<Predicate> predicates = new ArrayList<>();
            Predicate statutPredicate = null;

            if (StringUtils.hasText(criteria.getNom())) {
                predicates.add(builder.or(builder.like(builder.lower(root.get("nom")), "%" + criteria.getNom().toLowerCase() + "%")));
            }

            if (StringUtils.hasText(criteria.getPrenom())) {
                predicates.add(builder.or(builder.like(builder.lower(root.get("prenom")), "%" + criteria.getPrenom().toLowerCase() + "%")));
            }

            if (criteria.getMontant() != null) {
                predicates.add(builder.or(builder.greaterThanOrEqualTo(root.get("montant"), criteria.getMontant())));
            }

            if(criteria.getDateInscription() != null) {
                DateTimeFormatter df = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.FRANCE);
                predicates.add(builder.greaterThanOrEqualTo(root.get("dateInscription"), criteria.getDateInscription()));
            }

            if (criteria.getStatut() != null) {
                statutPredicate = builder.equal(root.get("statut"), criteria.getStatut());
            }

            if (StringUtils.hasText(criteria.getProfession())) {
                Predicate professionPredicate = builder.equal(root.get("profession"), criteria.getProfession());
                statutPredicate = statutPredicate == null ? professionPredicate : builder.and(statutPredicate, professionPredicate);
            }

            if(predicates.isEmpty()) {
                if(statutPredicate != null) { // uniquement le filtre statut
                    return builder.and(statutPredicate);
                } else { // Réellement aucun filtre - toujours true (tous les résultats)
                    return builder.or(builder.isTrue(builder.literal(true)));
                }
            }

            final Predicate finalPredicateOR = builder.or(predicates.toArray(new Predicate[predicates.size()]));

            return statutPredicate!=null ? builder.and(finalPredicateOR, statutPredicate) : finalPredicateOR;
        };
    }

}
