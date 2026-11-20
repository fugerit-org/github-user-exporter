package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            new GithubContributor("fugerit", 101L, "https://github.com/fugerit", "User", 420),
            new GithubContributor("dev&ops", 202L, "https://github.com/dev?a=1&b=2", "Bot", 15));

    @TempDir
    Path tempDir;

    @Test
    void testExportCsvEnglish() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("nested/contributors_en.csv");
        MessageResolver messages = MessageResolver.forLanguage("en");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.CSV, outFile, messages);

        assertTrue(Files.exists(outFile));
        String content = Files.readString(outFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("Login"));
        assertTrue(content.contains("Profile URL"));
        assertTrue(content.contains("Contributions"));
        assertTrue(content.contains("fugerit"));
        assertTrue(content.contains("dev&ops"));
        assertTrue(content.contains("420"));
    }

    @Test
    void testExportCsvItalian() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("contributors_it.csv");
        MessageResolver messages = MessageResolver.forLanguage("it");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.CSV, outFile, messages);

        String content = Files.readString(outFile, StandardCharsets.UTF_8);
        assertTrue(content.contains("Utente"));
        assertTrue(content.contains("URL Profilo"));
        assertTrue(content.contains("Contributi"));
    }

    @Test
    void testExportXlsxEnglish() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("contributors_en.xlsx");
        MessageResolver messages = MessageResolver.forLanguage("en");

        exporter.export(SAMPLE_USERS, "fugerit-org", "fj-doc", ExportFormat.XLSX, outFile, messages);

        assertTrue(Files.exists(outFile));
        try (InputStream is = Files.newInputStream(outFile); XSSFWorkbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheet("Contributors");
            assertNotNull(sheet);
            Row header = sheet.getRow(0);
            assertEquals("Login", header.getCell(0).getStringCellValue());
            assertEquals("ID", header.getCell(1).getStringCellValue());
            assertEquals("Profile URL", header.getCell(2).getStringCellValue());
            assertEquals("Type", header.getCell(3).getStringCellValue());
            assertEquals("Contributions", header.getCell(4).getStringCellValue());

            Row firstData = sheet.getRow(1);
            assertEquals("fugerit", firstData.getCell(0).getStringCellValue());
            assertEquals("101", firstData.getCell(1).getStringCellValue());
            assertEquals("https://github.com/fugerit", firstData.getCell(2).getStringCellValue());
            assertEquals("User", firstData.getCell(3).getStringCellValue());
            assertEquals("420", firstData.getCell(4).getStringCellValue());
        }
    }

    @Test
    void testExportEmptyListXlsxItalian() throws IOException {
        UserReportExporter exporter = new UserReportExporter();
        Path outFile = this.tempDir.resolve("empty_it.xlsx");
        MessageResolver messages = MessageResolver.forLanguage("it");

        exporter.export(List.of(), "fugerit-org", "empty-repo", ExportFormat.XLSX, outFile, messages);

        try (InputStream is = Files.newInputStream(outFile); XSSFWorkbook workbook = new XSSFWorkbook(is)) {
            Sheet sheet = workbook.getSheet("Contributors");
            assertNotNull(sheet);
            assertEquals("Utente", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals(0, sheet.getLastRowNum());
        }
    }

}
