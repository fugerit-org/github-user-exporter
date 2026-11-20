package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        this.server.createContext("/repos/fugerit-org/fj-doc/contributors", exchange -> {
            byte[] body = "[{\"login\":\"fugerit\",\"id\":42,\"html_url\":\"https://github.com/fugerit\",\"type\":\"User\",\"contributions\":999}]"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        this.server.start();
        this.baseUrl = "http://localhost:" + this.server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        this.server.stop(0);
    }

    @Test
    void testCliCsvExportWithShortOutAndItalianLang() throws IOException {
        Path outFile = this.tempDir.resolve("report.csv");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "-o", "fugerit-org", "-r", "fj-doc", "--format", "csv", "-out", outFile.toString(),
                "-l", "it", "-t", "secret-token" };

        int exitCode = GithubUserExporterCli.createCommandLine(cli, args).execute(args);

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        String csv = Files.readString(outFile, StandardCharsets.UTF_8);
        assertTrue(csv.contains("Utente"));
        assertTrue(csv.contains("fugerit"));
        assertTrue(csv.contains("999"));
    }

    @Test
    void testCliXlsxExport() throws IOException {
        Path outFile = this.tempDir.resolve("report.xlsx");
        GithubUserExporterCli cli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl), new UserReportExporter());
        String[] args = { "--owner", "fugerit-org", "--repo", "fj-doc", "--format", "xlsx", "--output",
                outFile.toString() };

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
    void testCliHelpLocalizedInItalian() {
        String[] args = { "--lang=it", "--help" };
        CommandLine cmd = GithubUserExporterCli.createCommandLine(args);
        StringWriter out = new StringWriter();
        cmd.setOut(new PrintWriter(out));

        int exitCode = cmd.execute(args);

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        assertTrue(out.toString().contains("Esporta i contributori"));
    }

}
