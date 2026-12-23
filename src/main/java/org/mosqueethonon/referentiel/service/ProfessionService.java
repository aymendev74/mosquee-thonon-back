package org.mosqueethonon.referentiel.service;

import org.mosqueethonon.referentiel.v1.dto.ProfessionDto;

import java.util.List;
import java.util.Optional;

public interface ProfessionService {

    /**
     * @return toutes les professions, triées par libellé en ordre alphabétique français
     */
    List<ProfessionDto> findAll();

    boolean exists(String code);

    Optional<String> findLibelle(String code);

}
