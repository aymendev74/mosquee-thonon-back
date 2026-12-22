package org.mosqueethonon.referentiel.service.impl;

import lombok.AllArgsConstructor;
import org.mosqueethonon.referentiel.repository.ProfessionRepository;
import org.mosqueethonon.referentiel.service.ProfessionService;
import org.mosqueethonon.referentiel.v1.dto.ProfessionDto;
import org.springframework.stereotype.Component;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
@AllArgsConstructor
public class ProfessionServiceImpl implements ProfessionService {

    private ProfessionRepository professionRepository;

    @Override
    public List<ProfessionDto> findAll() {
        Comparator<String> ordreFrancais = Collator.getInstance(Locale.FRENCH)::compare;
        return this.professionRepository.findAllWithLibelle().stream()
                .sorted(Comparator.comparing(ProfessionDto::libelle, ordreFrancais))
                .toList();
    }

    @Override
    public boolean exists(String code) {
        return this.professionRepository.existsByCode(code);
    }

    @Override
    public Optional<String> findLibelle(String code) {
        return this.findAll().stream()
                .filter(profession -> profession.code().equals(code))
                .map(ProfessionDto::libelle)
                .findFirst();
    }

}
