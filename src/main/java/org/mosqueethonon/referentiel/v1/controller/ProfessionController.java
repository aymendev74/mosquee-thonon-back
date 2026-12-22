package org.mosqueethonon.referentiel.v1.controller;

import lombok.AllArgsConstructor;
import org.mosqueethonon.referentiel.service.ProfessionService;
import org.mosqueethonon.referentiel.v1.dto.ProfessionDto;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@AllArgsConstructor
@RequestMapping("/v1/professions")
public class ProfessionController {

    private ProfessionService professionService;

    @GetMapping
    public ResponseEntity<List<ProfessionDto>> findAllProfessions() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .body(this.professionService.findAll());
    }

}
