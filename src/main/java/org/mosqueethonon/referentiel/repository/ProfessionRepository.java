package org.mosqueethonon.referentiel.repository;

import org.mosqueethonon.referentiel.entity.ProfessionEntity;
import org.mosqueethonon.referentiel.v1.dto.ProfessionDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProfessionRepository extends JpaRepository<ProfessionEntity, Long> {

    @Query("select new org.mosqueethonon.referentiel.v1.dto.ProfessionDto(p.code, t.fr) " +
            "from ProfessionEntity p join TraductionEntity t on t.cle = 'cdprofcode' and t.valeur = p.code")
    List<ProfessionDto> findAllWithLibelle();

    boolean existsByCode(String code);

}
