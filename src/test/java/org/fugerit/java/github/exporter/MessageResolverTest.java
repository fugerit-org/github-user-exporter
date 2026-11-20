package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

class MessageResolverTest {

    @Test
    void testEnglishDefaultAndHeaders() {
        MessageResolver messages = MessageResolver.forLanguage("en");
        assertEquals("en", messages.languageTag());
        Map<String, String> headers = messages.tableHeaders();
        assertEquals("Login", headers.get("login"));
        assertEquals("ID", headers.get("id"));
        assertEquals("Profile URL", headers.get("htmlUrl"));
        assertEquals("Type", headers.get("type"));
        assertEquals("Contributions", headers.get("contributions"));
    }

    @Test
    void testItalianLocalization() {
        MessageResolver messages = MessageResolver.forLanguage("it");
        assertEquals("it", messages.languageTag());
        Map<String, String> headers = messages.tableHeaders();
        assertEquals("Utente", headers.get("login"));
        assertEquals("URL Profilo", headers.get("htmlUrl"));
        assertEquals("Tipo", headers.get("type"));
        assertEquals("Contributi", headers.get("contributions"));
        assertTrue(messages.get("error.notFound", "fugerit-org", "fj-doc").contains("non trovato"));
    }

    @Test
    void testUnsupportedLanguageFallsBackToEnglish() {
        MessageResolver messages = MessageResolver.forLanguage("fr");
        assertEquals("en", messages.languageTag());
        assertEquals("Login", messages.tableHeaders().get("login"));
    }

    @Test
    void testBlankLanguageFallsBackToEnglish() {
        MessageResolver messages = MessageResolver.forLanguage(" ");
        assertEquals("en", messages.languageTag());
    }

    @Test
    void testExportFormatParsing() {
        MessageResolver messages = MessageResolver.forLanguage("en");
        assertEquals(ExportFormat.CSV, ExportFormat.parse("CSV", messages));
        assertEquals(ExportFormat.XLSX, ExportFormat.parse(" xlsx ", messages));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ExportFormat.parse("pdf", messages));
        assertTrue(ex.getMessage().contains("pdf"));
    }

}
