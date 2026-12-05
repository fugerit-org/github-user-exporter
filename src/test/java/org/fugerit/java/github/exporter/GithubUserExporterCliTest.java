package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
    private AtomicReference<String> lastAuthHeader;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws IOException {
        this.lastAuthHeader = new AtomicReference<>();
        this.server = HttpServer.create(new InetSocketAddress(0), 0);
        this.server.createContext("/repos/fugerit-org/fj-doc/contributors", exchange -> {
            this.lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            sendJson(exchange,
                    "[{\"login\":\"fugerit\",\"id\":42,\"html_url\":\"https://github.com/fugerit\",\"type\":\"User\",\"contributions\":999}]");
        });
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

    @Test
    void testCliHelpFlagsExitZeroWithoutBootstrapping() {
        String[][] helpArgSets = {
                { "--help" },
                { "-h" },
                { "help" },
                { "-o", "fugerit-org", "--help" }
        };
        for (String[] args : helpArgSets) {
            StringWriter out = new StringWriter();
            StringWriter err = new StringWriter();
            GithubUserExporterCli cli = newNonBootstrappingCli();

            int exitCode = GithubUserExporterCli.execute(cli, args, new PrintWriter(out, true),
                    new PrintWriter(err, true));

            assertEquals(CommandLine.ExitCode.OK, exitCode);
            assertEquals("", err.toString());
            String output = out.toString();
            assertTrue(output.contains("github-user-exporter " + GithubUserExporterCli.DEFAULT_VERSION));
            assertTrue(output.contains("jbang github-user-exporter@fugerit-org [options]"));
            assertTrue(output.contains("java -jar github-user-exporter.jar [options]"));
            assertTrue(output.contains("--owner"));
            assertTrue(output.contains("--repo"));
            assertTrue(output.contains("--format"));
            assertTrue(output.contains("--output"));
            assertTrue(output.contains("GITHUB_TOKEN"));
            assertTrue(output.contains("--help"));
            assertTrue(output.contains("--version"));
        }
    }

    @Test
    void testCliHelpWordLocalizedInItalianWithoutBootstrapping() {
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        GithubUserExporterCli cli = newNonBootstrappingCli();
        String[] args = { "-l", "it", "help" };

        int exitCode = GithubUserExporterCli.execute(cli, args, new PrintWriter(out, true),
                new PrintWriter(err, true));

        assertEquals(CommandLine.ExitCode.OK, exitCode);
        assertEquals("", err.toString());
        assertTrue(out.toString().contains("Uso:"));
        assertTrue(out.toString().contains("Esporta i contributori"));
        assertTrue(out.toString().contains("Opzioni:"));
    }

    @Test
    void testCliVersionFlagsExitZeroWithoutBootstrapping() {
        String[][] versionArgSets = { { "-v" }, { "-V" }, { "--version" } };
        for (String[] args : versionArgSets) {
            StringWriter out = new StringWriter();
            StringWriter err = new StringWriter();
            GithubUserExporterCli cli = newNonBootstrappingCli();

            int exitCode = GithubUserExporterCli.execute(cli, args, new PrintWriter(out, true),
                    new PrintWriter(err, true));

            assertEquals(CommandLine.ExitCode.OK, exitCode);
            assertEquals("", err.toString());
            assertTrue(out.toString().contains("github-user-exporter " + GithubUserExporterCli.DEFAULT_VERSION));
            assertTrue(cli.isVersionFlagSet());
            assertFalse(cli.isHelpFlagSet());
        }
    }

    @Test
    void testCliMissingAndInvalidArgumentsReturnErrorWithoutBootstrapping() {
        String[][] invalidArgSets = {
                {},
                null,
                { "-o", "fugerit-org" },
                { "--unknown-flag" }
        };
        for (String[] args : invalidArgSets) {
            StringWriter out = new StringWriter();
            StringWriter err = new StringWriter();
            GithubUserExporterCli cli = newNonBootstrappingCli();

            int exitCode = GithubUserExporterCli.execute(cli, args, new PrintWriter(out, true),
                    new PrintWriter(err, true));

            assertNotEquals(CommandLine.ExitCode.OK, exitCode);
            assertEquals(CommandLine.ExitCode.USAGE, exitCode);
            assertEquals("", out.toString());
            String errorOutput = err.toString();
            assertFalse(errorOutput.isBlank());
            assertTrue(errorOutput.contains("jbang github-user-exporter@fugerit-org [options]"));
            assertTrue(errorOutput.contains("java -jar github-user-exporter.jar [options]"));
        }
    }

    @Test
    void testCliTokenFallsBackToGithubTokenEnvVarAndCliOverridesIt() throws IOException {
        Path outFile1 = this.tempDir.resolve("env-token.csv");
        GithubUserExporterCli envCli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl),
                UserReportExporter::new,
                () -> "env-secret-token");
        String[] envArgs = { "-o", "fugerit-org", "-r", "fj-doc", "-f", "csv", "-out", outFile1.toString() };

        int envExit = GithubUserExporterCli.execute(envCli, envArgs, new PrintWriter(new StringWriter()),
                new PrintWriter(new StringWriter()));

        assertEquals(CommandLine.ExitCode.OK, envExit);
        assertEquals("Bearer env-secret-token", this.lastAuthHeader.get());
        assertTrue(Files.readString(outFile1, StandardCharsets.UTF_8).contains("Collaborator"));

        Path outFile2 = this.tempDir.resolve("cli-token.csv");
        GithubUserExporterCli overrideCli = new GithubUserExporterCli(
                () -> new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl),
                UserReportExporter::new,
                () -> "env-secret-token");
        String[] overrideArgs = { "-o", "fugerit-org", "-r", "fj-doc", "-f", "csv", "-out", outFile2.toString(),
                "-t", "cli-override-token" };

        int overrideExit = GithubUserExporterCli.execute(overrideCli, overrideArgs, new PrintWriter(new StringWriter()),
                new PrintWriter(new StringWriter()));

        assertEquals(CommandLine.ExitCode.OK, overrideExit);
        assertEquals("Bearer cli-override-token", this.lastAuthHeader.get());
    }

    @Test
    void testHelpDetectionDoesNotMisclassifyOptionValues() {
        assertFalse(GithubUserExporterCli.isHelpRequested(null));
        assertFalse(GithubUserExporterCli.isHelpRequested(new String[0]));
        assertFalse(GithubUserExporterCli.isHelpRequested(new String[] { "-o", "help", "-r", "repo" }));
        assertTrue(GithubUserExporterCli.isHelpRequested(new String[] { "help" }));
        assertTrue(GithubUserExporterCli.isHelpRequested(new String[] { "-h" }));
        assertTrue(GithubUserExporterCli.isHelpRequested(new String[] { "--help" }));
        assertTrue(GithubUserExporterCli.isHelpRequested(new String[] { "-o", "help", "--help" }));
    }

    @Test
    void testMainProcessHelpAndMissingArgs() throws IOException, InterruptedException {
        ProcessResult helpResult = runMainInSubprocess("--help");
        assertEquals(0, helpResult.exitCode());
        assertTrue(helpResult.stdout().contains("jbang github-user-exporter@fugerit-org [options]"));
        assertTrue(helpResult.stdout().contains("java -jar github-user-exporter.jar [options]"));
        assertFalse(helpResult.stderr().contains("FreemarkerDocProcessConfigFacade"));
        assertFalse(helpResult.stderr().contains("Missing required options"));

        ProcessResult shortHelpResult = runMainInSubprocess("-h");
        assertEquals(0, shortHelpResult.exitCode());
        assertTrue(shortHelpResult.stdout().contains("Options:"));
        assertFalse(shortHelpResult.stderr().contains("FreemarkerDocProcessConfigFacade"));

        ProcessResult noArgsResult = runMainInSubprocess();
        assertNotEquals(0, noArgsResult.exitCode());
        assertEquals("", noArgsResult.stdout());
        assertTrue(noArgsResult.stderr().contains("Missing required options"));
        assertTrue(noArgsResult.stderr().contains("jbang github-user-exporter@fugerit-org [options]"));
    }

    private static GithubUserExporterCli newNonBootstrappingCli() {
        return new GithubUserExporterCli(
                () -> fail("GitHub API client must not be initialized"),
                () -> fail("Report exporter must not be initialized"),
                () -> fail("Environment token must not be read"));
    }

    private static ProcessResult runMainInSubprocess(String... cliArgs) throws IOException, InterruptedException {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        List<String> command = new ArrayList<>();
        command.add(javaBin);
        command.add("-cp");
        command.add(classpath);
        command.add(GithubUserExporterCli.class.getName());
        command.addAll(List.of(cliArgs));

        Process process = new ProcessBuilder(command).start();
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(30, TimeUnit.SECONDS), "CLI subprocess timed out");
        return new ProcessResult(process.exitValue(), stdout, stderr);
    }

    private record ProcessResult(int exitCode, String stdout, String stderr) {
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
