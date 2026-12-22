package org.mosqueethonon.referentiel.service.impl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mosqueethonon.referentiel.repository.ProfessionRepository;
import org.mosqueethonon.referentiel.v1.dto.ProfessionDto;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class TestProfessionServiceImpl {

    @Mock
    private ProfessionRepository professionRepository;

    @InjectMocks
    private ProfessionServiceImpl professionService;

    private List<ProfessionDto> professions;

    @BeforeEach
    public void setUp() {
        this.professions = List.of(
                new ProfessionDto("B1", "Zingueur"),
                new ProfessionDto("A1", "Électricien"),
                new ProfessionDto("C1", "Ebéniste"));
    }

    @Test
    public void testFindAllTrieParLibelleEnOrdreFrancais() {
        when(professionRepository.findAllWithLibelle()).thenReturn(professions);

        List<String> libelles = professionService.findAll().stream().map(ProfessionDto::libelle).toList();

        assertEquals(List.of("Ebéniste", "Électricien", "Zingueur"), libelles);
    }

    @Test
    public void testFindAllNeFaitQuUnAppelAuRepository() {
        when(professionRepository.findAllWithLibelle()).thenReturn(professions);

        professionService.findAll();

        verify(professionRepository, times(1)).findAllWithLibelle();
        verifyNoMoreInteractions(professionRepository);
    }

    @Test
    public void testExistsDelegueAuRepository() {
        when(professionRepository.existsByCode("A1")).thenReturn(true);
        when(professionRepository.existsByCode("ZZ")).thenReturn(false);

        assertTrue(professionService.exists("A1"));
        assertFalse(professionService.exists("ZZ"));
    }

    @Test
    public void testFindLibelleRenvoieLeLibelleDuCode() {
        when(professionRepository.findAllWithLibelle()).thenReturn(professions);

        assertEquals(Optional.of("Électricien"), professionService.findLibelle("A1"));
    }

    @Test
    public void testFindLibelleVideSiCodeInconnu() {
        when(professionRepository.findAllWithLibelle()).thenReturn(professions);

        assertTrue(professionService.findLibelle("ZZ").isEmpty());
    }
}
