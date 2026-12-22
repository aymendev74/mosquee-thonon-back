package org.mosqueethonon.adhesion.v1.controller;

import org.mosqueethonon.common.controller.TestController;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mosqueethonon.adhesion.entity.AdhesionLightEntity;
import org.mosqueethonon.document.entity.DocumentRequestEntity;
import org.mosqueethonon.referentiel.entity.PeriodeEntity;
import org.mosqueethonon.referentiel.entity.ProfessionEntity;
import org.mosqueethonon.referentiel.entity.TraductionEntity;
import org.mosqueethonon.referentiel.repository.ProfessionRepository;
import org.mosqueethonon.referentiel.repository.TraductionRepository;
import org.mosqueethonon.tarif.entity.TarifEntity;
import org.mosqueethonon.tarif.enums.ApplicationTarifEnum;
import org.mosqueethonon.document.enums.DocumentRequestStatutEnum;
import org.mosqueethonon.document.enums.DocumentRequestTypeEnum;
import org.mosqueethonon.tarif.enums.TypeTarifEnum;
import org.mosqueethonon.adhesion.repository.AdhesionLightRepository;
import org.mosqueethonon.adhesion.repository.AdhesionRepository;
import org.mosqueethonon.document.repository.DocumentRequestRepository;
import org.mosqueethonon.adhesion.v1.dto.AdhesionDto;
import org.mosqueethonon.inscription.enums.StatutInscriptionEnum;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class TestAdhesionController extends TestController {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private AdhesionDto testAdhesion;

    @Autowired
    protected AdhesionRepository adhesionRepository;

    @Autowired
    protected AdhesionLightRepository adhesionLightRepository;

    @Autowired
    protected DocumentRequestRepository documentRequestRepository;

    @Autowired
    private ProfessionRepository professionRepository;

    @Autowired
    private TraductionRepository traductionRepository;

    @BeforeAll
    public void init() {
        this.initTarifAdhesion(this.initPeriodeAdhesion());
        this.initProfession();
    }

    @BeforeEach
    public void setup() {
        testAdhesion = new AdhesionDto();
        TarifEntity tarifAdhesion = this.findFirstTarifAdhesion();
        testAdhesion.setIdTarif(tarifAdhesion.getId());
    }

    private void initTarifAdhesion(PeriodeEntity periode) {
        // tarif adhésion
        TarifEntity tarifAdhesion = TarifEntity.builder().periode(periode).type(TypeTarifEnum.FIXE).montant(bd(15)).build();

        this.tarifRepository.save(tarifAdhesion);
    }

    private void initProfession() {
        professionRepository.save(new ProfessionEntity("F1602"));
        TraductionEntity traduction = new TraductionEntity();
        traduction.setCle("cdprofcode");
        traduction.setValeur("F1602");
        traduction.setFr("Électricien / Électricienne du bâtiment");
        traductionRepository.save(traduction);
    }

    private PeriodeEntity initPeriodeAdhesion() {
        LocalDate today = LocalDate.now();
        PeriodeEntity periode = PeriodeEntity.builder().application(ApplicationTarifEnum.ADHESION.name()).dateDebut(today.minusDays(1))
                .dateFin(today.plusDays(1)).build();
        return this.periodeRepository.save(periode);
    }


    private TarifEntity findFirstTarifAdhesion() {
        return this.tarifRepository.findAll().stream().filter(tarif -> tarif.getPeriode().getApplication().equals("ADHESION"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Aucun tarif de type adhésion trouvé !"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testCreateAdhesion() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(testAdhesion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.statut").value(StatutInscriptionEnum.PROVISOIRE.name()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testGetAdhesionById() throws Exception {
        // Création d'une adhésion pour le test
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andReturn().getResponse().getContentAsString();
        
        AdhesionDto createdAdhesion = objectMapper.readValue(response, AdhesionDto.class);
        
        // Test de récupération
        mockMvc.perform(MockMvcRequestBuilders.get("/v1/adhesions/" + createdAdhesion.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(createdAdhesion.getId()));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testUpdateAdhesion() throws Exception {
        // Création d'une adhésion pour le test
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andReturn().getResponse().getContentAsString();
        
        AdhesionDto createdAdhesion = objectMapper.readValue(response, AdhesionDto.class);
        
        // Mise à jour de l'adhésion
        createdAdhesion.setMontant(new BigDecimal("75.0"));
        createdAdhesion.setStatut(StatutInscriptionEnum.VALIDEE);
        
        mockMvc.perform(MockMvcRequestBuilders.put("/v1/adhesions/" + createdAdhesion.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createdAdhesion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.montant").value(75.0))
                .andExpect(jsonPath("$.statut").value(StatutInscriptionEnum.VALIDEE.name()));
    }

    @Test
    @WithMockUser(roles = "ENSEIGNANT")
    public void testUpdateAdhesionWithNoAuthorizedRole() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.put("/v1/adhesions/" + 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "TRESORIER")
    public void testFindAdhesionsByCriteriaWithTresorierRole() throws Exception {
        // Recherche avec critères
        mockMvc.perform(MockMvcRequestBuilders.get("/v1/adhesions")
                .param("statut", StatutInscriptionEnum.PROVISOIRE.name()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testFindAdhesionsByCriteriaWithAdminRole() throws Exception {
        // Recherche avec critères
        mockMvc.perform(MockMvcRequestBuilders.get("/v1/adhesions")
                        .param("statut", StatutInscriptionEnum.PROVISOIRE.name()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ENSEIGNANT")
    public void testFindAdhesionsByCriteriaWithNoAuthorizedRole() throws Exception {
        // Recherche avec critères
        mockMvc.perform(MockMvcRequestBuilders.get("/v1/adhesions")
                        .param("statut", StatutInscriptionEnum.PROVISOIRE.name()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testDeleteAdhesions() throws Exception {
        // Création d'une adhésion pour le test
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andReturn().getResponse().getContentAsString();
        
        AdhesionDto createdAdhesion = objectMapper.readValue(response, AdhesionDto.class);
        
        // Suppression de l'adhésion
        mockMvc.perform(MockMvcRequestBuilders.delete("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[" + createdAdhesion.getId() + "]"))
                .andExpect(status().isOk());
        
        // Vérification que l'adhésion a bien été supprimée
        mockMvc.perform(MockMvcRequestBuilders.get("/v1/adhesions/" + createdAdhesion.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testAdhesionLight_DocumentPendingTrueAfterCreate() throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andReturn().getResponse().getContentAsString();
        AdhesionDto createdAdhesion = objectMapper.readValue(response, AdhesionDto.class);

        AdhesionLightEntity light = adhesionLightRepository.findById(createdAdhesion.getId()).orElseThrow();
        assertTrue(light.getDocumentPending());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testAdhesionLight_DocumentPendingFalseWhenRequestCompleted() throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andReturn().getResponse().getContentAsString();
        AdhesionDto createdAdhesion = objectMapper.readValue(response, AdhesionDto.class);

        DocumentRequestEntity request = documentRequestRepository
                .findByTypeAndBusinessIdAndStatut(DocumentRequestTypeEnum.ADHESION, createdAdhesion.getId(), DocumentRequestStatutEnum.PENDING)
                .orElseThrow();
        request.setStatut(DocumentRequestStatutEnum.COMPLETED);
        documentRequestRepository.save(request);

        AdhesionLightEntity light = adhesionLightRepository.findById(createdAdhesion.getId()).orElseThrow();
        assertFalse(light.getDocumentPending());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testAdhesionLight_DocumentPendingFalseWhenOnlyWrongTypeRequestPending() throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andReturn().getResponse().getContentAsString();
        AdhesionDto createdAdhesion = objectMapper.readValue(response, AdhesionDto.class);

        // Complete the legitimate ADHESION request created at creation time.
        DocumentRequestEntity adhesionRequest = documentRequestRepository
                .findByTypeAndBusinessIdAndStatut(DocumentRequestTypeEnum.ADHESION, createdAdhesion.getId(), DocumentRequestStatutEnum.PENDING)
                .orElseThrow();
        adhesionRequest.setStatut(DocumentRequestStatutEnum.COMPLETED);
        documentRequestRepository.save(adhesionRequest);

        // Insert an unrelated PENDING request that happens to share the same numeric businessId
        // but a different type -- this must NOT make the adhesion look pending.
        DocumentRequestEntity wrongTypeRequest = new DocumentRequestEntity();
        wrongTypeRequest.setType(DocumentRequestTypeEnum.INSCRIPTION_ENFANT);
        wrongTypeRequest.setBusinessId(createdAdhesion.getId());
        wrongTypeRequest.setStatut(DocumentRequestStatutEnum.PENDING);
        documentRequestRepository.save(wrongTypeRequest);

        AdhesionLightEntity light = adhesionLightRepository.findById(createdAdhesion.getId()).orElseThrow();
        assertFalse(light.getDocumentPending());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testSearchAdhesionsFiltreParProfession() throws Exception {
        testAdhesion.setNom("AvecProfession");
        testAdhesion.setMobile("0612345678");
        testAdhesion.setEmail("avec@profession.fr");
        testAdhesion.setProfession("F1602");
        Long idAvec = createAdhesionAndGetId();
        testAdhesion.setNom("SansProfession");
        testAdhesion.setProfession(null);
        createAdhesionAndGetId();

        mockMvc.perform(MockMvcRequestBuilders.get("/v1/adhesions").param("profession", "F1602"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(idAvec))
                .andExpect(jsonPath("$[0].profession").value("F1602"))
                .andExpect(jsonPath("$[0].libelleProfession").value("Électricien / Électricienne du bâtiment"))
                .andExpect(jsonPath("$[0].mobile").value("0612345678"))
                .andExpect(jsonPath("$[0].email").value("avec@profession.fr"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void testCreateAdhesionProfessionInconnueRetourne400() throws Exception {
        testAdhesion.setProfession("ZZZ99");

        mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andExpect(status().isBadRequest());
    }

    private Long createAdhesionAndGetId() throws Exception {
        String response = mockMvc.perform(MockMvcRequestBuilders.post("/v1/adhesions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(testAdhesion)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(response, AdhesionDto.class).getId();
    }
}
