package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        assertEquals("Name", headers.get("name"));
        assertEquals("Email", headers.get("email"));
        assertEquals("Role", headers.get("role"));
        assertEquals("Activity", headers.get("activity"));
        assertEquals("Authored Issues", headers.get("authoredIssues"));
        assertEquals("Assigned Issues", headers.get("assignedIssues"));
        assertEquals("Profile URL", headers.get("htmlUrl"));
        assertEquals("Type", headers.get("type"));
        assertEquals("Contributions", headers.get("contributions"));
        assertEquals("Collaborator", messages.roleLabel(true));
        assertEquals("Contributor", messages.roleLabel(false));
    }

    @Test
    void testItalianLocalization() {
        MessageResolver messages = MessageResolver.forLanguage("it");
        assertEquals("it", messages.languageTag());
        Map<String, String> headers = messages.tableHeaders();
        assertEquals("Utente", headers.get("login"));
        assertEquals("Nome", headers.get("name"));
        assertEquals("Email", headers.get("email"));
        assertEquals("Ruolo", headers.get("role"));
        assertEquals("Attività", headers.get("activity"));
        assertEquals("Issue Create", headers.get("authoredIssues"));
        assertEquals("Issue Assegnate", headers.get("assignedIssues"));
        assertEquals("URL Profilo", headers.get("htmlUrl"));
        assertEquals("Tipo", headers.get("type"));
        assertEquals("Contributi", headers.get("contributions"));
        assertEquals("Collaboratore", messages.roleLabel(true));
        assertEquals("Contributore", messages.roleLabel(false));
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

    @Test
    void testIssueIncludeModeParsing() {
        MessageResolver messages = MessageResolver.forLanguage("en");
        assertEquals(IssueIncludeMode.NONE, IssueIncludeMode.parse(null, messages));
        assertEquals(IssueIncludeMode.NONE, IssueIncludeMode.parse("none", messages));
        assertFalse(IssueIncludeMode.NONE.isEnabled());
        assertEquals(IssueIncludeMode.AUTHOR, IssueIncludeMode.parse("author", messages));
        assertTrue(IssueIncludeMode.AUTHOR.includeAuthors());
        assertFalse(IssueIncludeMode.AUTHOR.includeAssignees());
        assertEquals(IssueIncludeMode.ASSIGNEE, IssueIncludeMode.parse("Assignee", messages));
        assertFalse(IssueIncludeMode.ASSIGNEE.includeAuthors());
        assertTrue(IssueIncludeMode.ASSIGNEE.includeAssignees());
        assertEquals(IssueIncludeMode.ALL, IssueIncludeMode.parse("all", messages));
        assertEquals(IssueIncludeMode.ALL, IssueIncludeMode.parse("BOTH", messages));
        assertTrue(IssueIncludeMode.ALL.includeAuthors());
        assertTrue(IssueIncludeMode.ALL.includeAssignees());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> IssueIncludeMode.parse("invalid", messages));
        assertTrue(ex.getMessage().contains("invalid"));
    }

}
