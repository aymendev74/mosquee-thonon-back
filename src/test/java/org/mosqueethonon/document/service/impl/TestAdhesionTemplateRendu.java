package org.mosqueethonon.document.service.impl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vérifie le rendu HTML du template adhesion-002 (profession et consentement).
 */
public class TestAdhesionTemplateRendu {

    private static final String TEMPLATE = "documents/adhesion-002";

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
    public void testRenduAvecProfessionAfficheLaProfessionEtLeConsentement() {
        String html = render("Électricien / Électricienne", "0601020304");

        assertTrue(html.contains("Profession :"));
        assertTrue(html.contains("Électricien / Électricienne"));
        assertTrue(html.contains("Si vous indiquez votre profession"));
    }

    @Test
    public void testRenduSansProfessionNAffichePasLaLigneProfession() {
        String html = render(null, "0601020304");

        assertFalse(html.contains("Profession :"));
        assertTrue(html.contains("Si vous indiquez votre profession"));
    }

    @Test
    public void testEspacementPorteParLeDernierBlocAffiche() {
        Pattern ouvertureBlocMobile = Pattern.compile("<div([^>]*)>\\s*Tél\\. Mobile");
        Pattern ouvertureBlocProfession = Pattern.compile("<div([^>]*)>\\s*Profession :");

        String sansProfession = render(null, "0601020304");
        String avecProfession = render("Plombier", "0601020304");

        assertTrue(attributsDe(ouvertureBlocMobile, sansProfession).contains("margin-bottom: 20px"));
        assertFalse(attributsDe(ouvertureBlocMobile, avecProfession).contains("margin-bottom: 20px"));
        assertTrue(attributsDe(ouvertureBlocProfession, avecProfession).contains("margin-bottom: 20px"));
    }

    private String attributsDe(Pattern pattern, String html) {
        Matcher matcher = pattern.matcher(html);
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    private String render(String profession, String mobile) {
        Context context = new Context();
        context.setVariable("noMembre", 12);
        context.setVariable("nom", "Dupont");
        context.setVariable("prenom", "Marie");
        context.setVariable("email", "marie@example.com");
        context.setVariable("mobile", mobile);
        context.setVariable("numeroEtRue", "12 rue des Fleurs");
        context.setVariable("codePostal", 74200);
        context.setVariable("ville", "Thonon");
        context.setVariable("soussigneLibelle", "Je soussignée");
        context.setVariable("etatCivil", "Madame");
        context.setVariable("montant", new BigDecimal("50.00"));
        context.setVariable("profession", profession);
        return templateEngine.process(TEMPLATE, context);
    }
}
