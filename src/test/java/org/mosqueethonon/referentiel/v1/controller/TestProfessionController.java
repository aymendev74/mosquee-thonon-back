package org.mosqueethonon.referentiel.v1.controller;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mosqueethonon.common.controller.TestController;
import org.mosqueethonon.referentiel.entity.ProfessionEntity;
import org.mosqueethonon.referentiel.entity.TraductionEntity;
import org.mosqueethonon.referentiel.repository.ProfessionRepository;
import org.mosqueethonon.referentiel.repository.TraductionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import static org.hamcrest.Matchers.containsString;

public class TestProfessionController extends TestController {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProfessionRepository professionRepository;

    @Autowired
    private TraductionRepository traductionRepository;

    @BeforeAll
    public void insertProfession() {
        professionRepository.save(new ProfessionEntity("F1602"));
        TraductionEntity traduction = new TraductionEntity();
        traduction.setCle("cdprofcode");
        traduction.setValeur("F1602");
        traduction.setFr("Électricien / Électricienne du bâtiment");
        traductionRepository.save(traduction);
    }

    @Test
    public void testFindAllProfessionsSansAuthentificationRetourne200() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/v1/professions"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].code").value("F1602"))
                .andExpect(MockMvcResultMatchers.jsonPath("$[0].libelle").value("Électricien / Électricienne du bâtiment"))
                .andExpect(MockMvcResultMatchers.header().string(HttpHeaders.CACHE_CONTROL, containsString("max-age=86400")));
    }
}
