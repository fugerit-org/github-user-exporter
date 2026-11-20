package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import picocli.CommandLine;

class GithubUserExporterCliTest {

    private HttpServer server;
    private String baseUrl;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(0), 0);
        this.server.createContext("/repos/fugerit-org/fj-doc/contributors", exchange -> sendJson(exchange,
                "[{\"login\":\"fugerit\",\"id\":42,\"html_url\":\"https://github.com/fugerit\",\"type\":\"User\",\"contributions\":999}]"));
        this.server.createContext("/repos/fugerit-org/fj-doc/issues", exchange -> sendJson(exchange,
                "[{\"user\":{\"login\":\"reporter\",\"id\":99,\"html_url\":\"https://github.com/reporter\",\"type\":\"User\"},"
                        + "\"assignee\":{\"login\":\"handler\",\"id\":100,\"html_url\":\"https://github.com/handler\",\"type\":\"User\"},"
                        + "\"assignees\":[]}]"));
        this.server.createContext("/repos/fugerit-org/fj-doc/collaborators", exchange -> sendJson(exchange,
                "[{\"login\":\"fugerit\",\"id\":42,\"html_url\":\"https://github.com/fugerit\",\"type\":\"User\"}]"));
        this.server.createContext("/users/fugerit", exchange -> sendJson(exchange,
                "{\"name\":\"Matteo Franci\",\"email\":\"m@fugerit.org\"}"));
        this.server.createContext("/users/reporter", exchange -> sendJson(exchange,
                "{\"name\":\"Issue Reporter\",\"email\":null}"));
        this.server.createContext("/users/handler", exchange -> sendJson(exchange,
                "{\"name\":\"Issue Assignee\",\"email\":null}"));
        this.server.start();
        this.baseUrl = "http://localhost:" + this.server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        this.server.stop(0);
    }

    @Test
    void testCliCsvExportWithIssuesAllAndItalianLang() throws IOException {
        Path outFile = this.tempDir.resolve("report.csv");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "-o", "fugerit-org", "-r", "fj-doc", "--format", "csv", "-out", outFile.toString(),
                "--include-issues-mode", "ALL", "-l", "it", "-t", "secret-token" };

        int exitCode = GithubUserExporterCli.createCommandLine(cli, args).execute(args);

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        String csv = Files.readString(outFile, StandardCharsets.UTF_8);
        String headerLine = csv.lines().findFirst().orElse("");
        assertEquals(
                "\"Utente\",\"ID\",\"Nome\",\"Email\",\"Ruolo\",\"URL Profilo\",\"Tipo\",\"Contributi\",\"Attività\",\"Issue Create\",\"Issue Assegnate\"",
                headerLine);
        assertTrue(csv.contains("Matteo Franci"));
        assertTrue(csv.contains("Collaboratore"));
        assertTrue(csv.contains("Issue Reporter"));
        assertTrue(csv.contains("Autore Issue"));
        assertTrue(csv.contains("Issue Assignee"));
        assertTrue(csv.contains("Assegnatario"));
        assertTrue(csv.contains("999"));
    }

    @Test
    void testCliCsvExportDefaultNoneOmitsIssueColumns() throws IOException {
        Path outFile = this.tempDir.resolve("report-none.csv");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "-o", "fugerit-org", "-r", "fj-doc", "--format", "csv", "-out", outFile.toString() };

        int exitCode = GithubUserExporterCli.createCommandLine(cli, args).execute(args);

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        String csv = Files.readString(outFile, StandardCharsets.UTF_8);
        String headerLine = csv.lines().findFirst().orElse("");
        assertEquals(
                "\"Login\",\"ID\",\"Name\",\"Email\",\"Role\",\"Profile URL\",\"Type\",\"Contributions\"",
                headerLine);
        assertFalse(csv.contains("Activity"));
        assertFalse(csv.contains("Authored Issues"));
        assertFalse(csv.contains("Assigned Issues"));
    }

    @Test
    void testCliXlsxExport() throws IOException {
        Path outFile = this.tempDir.resolve("report.xlsx");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "--owner", "fugerit-org", "--repo", "fj-doc", "--format", "xlsx", "--output",
                outFile.toString(), "-im", "ASSIGNEE" };

        int exitCode = GithubUserExporterCli.createCommandLine(cli, args).execute(args);

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        assertTrue(Files.size(outFile) > 0);
    }

    @Test
    void testCliInvalidFormatReturnsError() {
        Path outFile = this.tempDir.resolve("report.pdf");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "-o", "fugerit-org", "-r", "fj-doc", "--format", "pdf", "--output", outFile.toString() };

        int exitCode = GithubUserExporterCli.createCommandLine(cli, args).execute(args);

        assertEquals(CommandLine.ExitCode.SOFTWARE, exitCode);
    }

    @Test
    void testCliInvalidIssuesModeReturnsError() {
        Path outFile = this.tempDir.resolve("report.csv");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "-o", "fugerit-org", "-r", "fj-doc", "--format", "csv", "--output", outFile.toString(),
                "--include-issues-mode", "UNKNOWN" };

        int exitCode = GithubUserExporterCli.createCommandLine(cli, args).execute(args);

        assertEquals(CommandLine.ExitCode.SOFTWARE, exitCode);
    }

    @Test
    void testCliHelpLocalizedInItalian() {
        String[] args = { "--lang=it", "--help" };
        CommandLine cmd = GithubUserExporterCli.createCommandLine(args);
        StringWriter out = new StringWriter();
        cmd.setOut(new PrintWriter(out));

        int exitCode = cmd.execute(args);

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        assertTrue(out.toString().contains("Esporta i contributori"));
        assertTrue(out.toString().contains("--include-issues-mode"));
    }

    private static void sendJson(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

}
