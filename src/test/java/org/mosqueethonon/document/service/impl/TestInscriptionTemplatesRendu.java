package org.mosqueethonon.document.service.impl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;
import java.util.Map;

/**
 * Vérifie que les fiches d'inscription v002 n'affichent plus la mention « ANNEE SCOLAIRE ».
 */
public class TestInscriptionTemplatesRendu {

    private SpringTemplateEngine templateEngine;

    @BeforeEach
    public void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
    }

    @Test
    public void testInscriptionAdulte002AfficheLaPeriodeSansLaMention() {
        String html = templateEngine.process("documents/ins-adulte-002", variablesCommunes());

        assertTrue(html.contains("2025-2026"));
        assertFalse(html.contains("ANNEE SCOLAIRE"));
    }

    @Test
    public void testInscriptionEnfant002AfficheLaPeriodeSansLaMention() {
        Context context = variablesCommunes();
        context.setVariable("eleves", List.of(Map.of("nom", "Dupont", "prenom", "Léa",
                "dateNaissance", "01/01/2015", "niveau", "CE1", "niveauInterne", "N1")));

        String html = templateEngine.process("documents/ins-enfant-002", context);

        assertTrue(html.contains("2025-2026"));
        assertFalse(html.contains("ANNEE SCOLAIRE"));
    }

    private Context variablesCommunes() {
        Context context = new Context();
        context.setVariable("anneeScolaire", "2025-2026");
        context.setVariable("montantTotal", 250);
        context.setVariable("nom", "Dupont");
        context.setVariable("prenom", "Marie");
        context.setVariable("email", "marie@example.com");
        context.setVariable("mobile", "0601020304");
        context.setVariable("numeroEtRue", "12 rue des Fleurs");
        context.setVariable("codePostal", 74200);
        context.setVariable("ville", "Thonon");
        context.setVariable("sexe", "FEMININ");
        return context;
    }
}
