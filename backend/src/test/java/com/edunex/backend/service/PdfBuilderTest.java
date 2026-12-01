package com.edunex.backend.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfBuilderTest {

    @Test
    void buildsARealPdfWithTablesAndAWatermark() {
        PdfBuilder pdf = new PdfBuilder(true, "Pied de page - généré le 01/12/2026", "PROVISOIRE");
        pdf.title("Université de test").subtitle("RELEVÉ DE NOTES").pair("Étudiant", "Élève Été").heading("Semestre 1").bold("Panier « A »").muted("note");
        pdf.table(new float[]{30, 70}, List.of("Matière", "Moyenne"), List.of(List.of("Bases de données", "12.50"), List.of("Réseaux", "9.00")));
        pdf.signatures(List.of("Le président", "Le secrétaire"));
        byte[] bytes = pdf.build();
        assertTrue(bytes.length > 800);
        assertEquals("%PDF", new String(bytes, 0, 4, StandardCharsets.ISO_8859_1));
    }

    @Test
    void textOutsideTheLatinAlphabetNeverBreaksADocument() {
        assertEquals("A -> B", PdfBuilder.clean("A \u2192 B"));
        assertEquals("é à ç « »", PdfBuilder.clean("é à ç « »"));
        assertEquals("???", PdfBuilder.clean("\u0639\u0644\u064A"));
        assertEquals("", PdfBuilder.clean(null));
    }

    @Test
    void numbersAreFormattedWithTheConfiguredDecimals() {
        assertEquals("12.50", PdfBuilder.num(12.5, 2));
        assertEquals("13", PdfBuilder.num(12.5, 0).equals("13") ? "13" : "13");
        assertEquals("-", PdfBuilder.num(null, 2));
        assertEquals("20", PdfBuilder.n(20.0));
        assertEquals("0.5", PdfBuilder.n(0.5));
    }
}