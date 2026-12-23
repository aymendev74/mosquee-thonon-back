package org.mosqueethonon.referentiel.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

/**
 * Profession du référentiel ROME (France Travail). Le libellé est porté par {@link TraductionEntity}
 * avec la clé {@code cdprofcode}.
 */
@Immutable
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ref_profession", schema = "moth")
public class ProfessionEntity {

    @Id
    @Column(name = "idprof")
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "cdprofcode", nullable = false, unique = true, length = 5)
    private String code;

    public ProfessionEntity(String code) {
        this.code = code;
    }

}
