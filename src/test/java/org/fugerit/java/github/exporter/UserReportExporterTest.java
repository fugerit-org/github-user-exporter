package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UserReportExporterTest {

    private static final List<GithubContributor> SAMPLE_USERS = List.of(
            new GithubContributor("fugerit", 101L, "Matteo Franci", "m@fugerit.org", "Collaborator", true,
                    "Issue Author, Assignee", 7, 12, "https://github.com/fugerit", "User", 420),
            new GithubContributor("dev&ops", 202L, null, "", "Contributor", false,
                    null, 0, 0, "https://github.com/dev?a=1&b=2", "Bot", 0));

    @TempDir
    Path tempDir;

    @Test
    void testExportCsvEnglishWithIssuesEnabled() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("nested/contributors_en.csv");
        MessageResolver messages = MessageResolver.forLanguage("en");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.CSV, outFile, true, messages);

        assertTrue(Files.exists(outFile));
        String content = Files.readString(outFile, StandardCharsets.UTF_8);
        String headerLine = content.lines().findFirst().orElse("");
        assertEquals(
                "\"Login\",\"ID\",\"Name\",\"Email\",\"Role\",\"Profile URL\",\"Type\",\"Contributions\",\"Activity\",\"Authored Issues\",\"Assigned Issues\"",
                headerLine);
        assertTrue(content.contains("\"420\",\"Issue Author, Assignee\",\"7\",\"12\""));
        assertTrue(content.contains("dev&ops"));
        assertTrue(content.contains("\"-\""));
    }

    @Test
    void testExportCsvEnglishWithoutIssuesOmitsIssueColumns() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("contributors_no_issues.csv");
        MessageResolver messages = MessageResolver.forLanguage("en");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.CSV, outFile, false, messages);

        String content = Files.readString(outFile, StandardCharsets.UTF_8);
        String headerLine = content.lines().findFirst().orElse("");
        assertEquals(
                "\"Login\",\"ID\",\"Name\",\"Email\",\"Role\",\"Profile URL\",\"Type\",\"Contributions\"",
                headerLine);
        assertFalse(content.contains("Activity"));
        assertFalse(content.contains("Authored Issues"));
        assertFalse(content.contains("Assigned Issues"));
    }

    @Test
    void testExportCsvItalianWithIssuesEnabled() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("contributors_it.csv");
        MessageResolver messages = MessageResolver.forLanguage("it");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.CSV, outFile, true, messages);

        String content = Files.readString(outFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("Utente"));
        assertTrue(content.contains("Nome"));
        assertTrue(content.contains("Email"));
        assertTrue(content.contains("Ruolo"));
        assertTrue(content.contains("URL Profilo"));
        assertTrue(content.contains("Contributi"));
        assertTrue(content.contains("Attività"));
        assertTrue(content.contains("Issue Create"));
        assertTrue(content.contains("Issue Assegnate"));
    }

    @Test
    void testExportXlsxEnglishWithIssuesEnabled() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("contributors_en.xlsx");
        MessageResolver messages = MessageResolver.forLanguage("en");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.XLSX, outFile, true, messages);

        assertTrue(Files.exists(outFile));
        try (InputStream is = Files.newInputStream(outFile); XSSFWorkbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheet("Users");
            assertNotNull(sheet);
            Row header = sheet.getRow(0);
            assertEquals(11, header.getLastCellNum());
            assertEquals("Login", header.getCell(0).getStringCellValue());
            assertEquals("ID", header.getCell(1).getStringCellValue());
            assertEquals("Name", header.getCell(2).getStringCellValue());
            assertEquals("Email", header.getCell(3).getStringCellValue());
            assertEquals("Role", header.getCell(4).getStringCellValue());
            assertEquals("Profile URL", header.getCell(5).getStringCellValue());
            assertEquals("Type", header.getCell(6).getStringCellValue());
            assertEquals("Contributions", header.getCell(7).getStringCellValue());
            assertEquals("Activity", header.getCell(8).getStringCellValue());
            assertEquals("Authored Issues", header.getCell(9).getStringCellValue());
            assertEquals("Assigned Issues", header.getCell(10).getStringCellValue());

            Row firstData = sheet.getRow(1);
            assertEquals("fugerit", firstData.getCell(0).getStringCellValue());
            assertEquals("101", firstData.getCell(1).getStringCellValue());
            assertEquals("Matteo Franci", firstData.getCell(2).getStringCellValue());
            assertEquals("m@fugerit.org", firstData.getCell(3).getStringCellValue());
            assertEquals("Collaborator", firstData.getCell(4).getStringCellValue());
            assertEquals("https://github.com/fugerit", firstData.getCell(5).getStringCellValue());
            assertEquals("User", firstData.getCell(6).getStringCellValue());
            assertEquals("420", firstData.getCell(7).getStringCellValue());
            assertEquals("Issue Author, Assignee", firstData.getCell(8).getStringCellValue());
            assertEquals("7", firstData.getCell(9).getStringCellValue());
            assertEquals("12", firstData.getCell(10).getStringCellValue());

            Row secondData = sheet.getRow(2);
            assertEquals("-", secondData.getCell(2).getStringCellValue());
            assertEquals("-", secondData.getCell(3).getStringCellValue());
            assertEquals("Contributor", secondData.getCell(4).getStringCellValue());
            assertEquals("-", secondData.getCell(8).getStringCellValue());
            assertEquals("0", secondData.getCell(9).getStringCellValue());
            assertEquals("0", secondData.getCell(10).getStringCellValue());
        }
    }

    @Test
    void testExportEmptyListXlsxItalianWithoutIssues() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("empty_it.xlsx");
        MessageResolver messages = MessageResolver.forLanguage("it");

        exporter.export(List.of(), "fugerit-org", "empty-repo", ExportFormat.XLSX, outFile, messages);

        try (InputStream is = Files.newInputStream(outFile); XSSFWorkbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheet("Users");
            assertNotNull(sheet);
            Row header = sheet.getRow(0);
            assertEquals(8, header.getLastCellNum());
            assertEquals("Utente", header.getCell(0).getStringCellValue());
            assertEquals("Nome", header.getCell(2).getStringCellValue());
            assertEquals("Ruolo", header.getCell(4).getStringCellValue());
            assertEquals("Contributi", header.getCell(7).getStringCellValue());
            assertEquals(0, sheet.getLastRowNum());
        }
    }

}
