package org.fugerit.java.github.exporter;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.IVersionProvider;
import picocli.CommandLine.Option;

@Command(name = GithubUserExporterCli.TOOL_NAME, sortOptions = false, versionProvider = GithubUserExporterCli.VersionProvider.class, customSynopsis = {
        "jbang github-user-exporter@fugerit-org [options]",
        "       java -jar github-user-exporter.jar [options]"
})
public class GithubUserExporterCli implements Callable<Integer> {

    private static final Logger log = LoggerFactory.getLogger(GithubUserExporterCli.class);

    static final String TOOL_NAME = "github-user-exporter";
    static final String DEFAULT_VERSION = "1.0.0";
    static final String ENV_GITHUB_TOKEN = "GITHUB_TOKEN";

    private static final Set<String> VALUE_OPTIONS = Set.of(
            "-o", "--owner", "-r", "--repo", "-f", "--format",
            "-out", "--output", "-t", "--token", "-l", "--lang",
            "-im", "-iim", "--include-issues-mode");

    @Option(names = { "-o", "--owner" }, required = true, paramLabel = "<owner>", descriptionKey = "cli.option.owner")
    private String owner;

    @Option(names = { "-r", "--repo" }, required = true, paramLabel = "<repo>", descriptionKey = "cli.option.repo")
    private String repo;

    @Option(names = { "-f", "--format" }, required = true, paramLabel = "<csv|xlsx>", descriptionKey = "cli.option.format")
    private String format;

    @Option(names = { "-out", "--output" }, required = true, paramLabel = "<file>", descriptionKey = "cli.option.output")
    private Path output;

    @Option(names = { "-t", "--token" }, paramLabel = "<token>", descriptionKey = "cli.option.token")
    private String token;

    @Option(names = { "-im", "-iim",
            "--include-issues-mode" }, defaultValue = "NONE", paramLabel = "<mode>", descriptionKey = "cli.option.includeIssuesMode")
    private String includeIssuesMode;

    @Option(names = { "-l", "--lang" }, defaultValue = "en", paramLabel = "<en|it>", descriptionKey = "cli.option.lang")
    private String lang;

    @Option(names = { "-h", "--help" }, usageHelp = true, descriptionKey = "cli.option.help")
    private boolean helpRequested;

    @Option(names = { "-v", "-V", "--version" }, versionHelp = true, descriptionKey = "cli.option.version")
    private boolean versionRequested;

    private final Supplier<GithubApiClient> apiClientFactory;
    private final Supplier<UserReportExporter> reportExporterFactory;
    private final Supplier<String> envTokenSupplier;

    public GithubUserExporterCli() {
        this(GithubApiClient::new, UserReportExporter::new, () -> System.getenv(ENV_GITHUB_TOKEN));
    }

    GithubUserExporterCli(Supplier<GithubApiClient> apiClientFactory, UserReportExporter reportExporter) {
        this(apiClientFactory, () -> reportExporter, () -> null);
    }

    GithubUserExporterCli(Supplier<GithubApiClient> apiClientFactory,
            Supplier<UserReportExporter> reportExporterFactory,
            Supplier<String> envTokenSupplier) {
        this.apiClientFactory = apiClientFactory;
        this.reportExporterFactory = reportExporterFactory;
        this.envTokenSupplier = envTokenSupplier;
    }

    public static void main(String[] args) {
        int exitCode = execute(args);
        System.exit(exitCode);
    }

    static int execute(String[] args) {
        return execute(new GithubUserExporterCli(), args, null, null);
    }

    static int execute(GithubUserExporterCli cli, String[] args, PrintWriter out, PrintWriter err) {
        String[] safeArgs = args != null ? args : new String[0];
        CommandLine commandLine = createCommandLine(cli, safeArgs);
        if (out != null) {
            commandLine.setOut(out);
        }
        if (err != null) {
            commandLine.setErr(err);
        }
        if (isHelpRequested(safeArgs)) {
            commandLine.usage(commandLine.getOut());
            return CommandLine.ExitCode.OK;
        }
        return commandLine.execute(safeArgs);
    }

    static CommandLine createCommandLine(String[] args) {
        return createCommandLine(new GithubUserExporterCli(), args);
    }

    static CommandLine createCommandLine(GithubUserExporterCli cli, String[] args) {
        MessageResolver messages = MessageResolver.forLanguage(extractLanguageArg(args));
        CommandLine commandLine = new CommandLine(cli);
        commandLine.setResourceBundle(messages.bundle());
        commandLine.getCommandSpec().usageMessage().header(TOOL_NAME + " " + resolveVersion());
        return commandLine;
    }

    static boolean isHelpRequested(String[] args) {
        if (args == null) {
            return false;
        }
        boolean expectValue = false;
        for (String arg : args) {
            if ("-h".equals(arg) || "--help".equals(arg)) {
                return true;
            }
            if (!expectValue && "help".equals(arg)) {
                return true;
            }
            expectValue = !expectValue && VALUE_OPTIONS.contains(arg);
        }
        return false;
    }

    static String resolveVersion() {
        Package pkg = GithubUserExporterCli.class.getPackage();
        String implVersion = pkg != null ? pkg.getImplementationVersion() : null;
        return implVersion != null && !implVersion.isBlank() ? implVersion : DEFAULT_VERSION;
    }

    boolean isHelpFlagSet() {
        return this.helpRequested;
    }

    boolean isVersionFlagSet() {
        return this.versionRequested;
    }

    @Override
    public Integer call() {
        MessageResolver messages = MessageResolver.forLanguage(this.lang);
        try {
            ExportFormat exportFormat = ExportFormat.parse(this.format, messages);
            IssueIncludeMode issuesMode = IssueIncludeMode.parse(this.includeIssuesMode, messages);
            executeExport(exportFormat, issuesMode, messages);
            return CommandLine.ExitCode.OK;
        } catch (IllegalArgumentException | ExportException e) {
            log.error("{}", e.getMessage());
            return CommandLine.ExitCode.SOFTWARE;
        }
    }

    private void executeExport(ExportFormat exportFormat, IssueIncludeMode issuesMode, MessageResolver messages) {
        log.info("{}", messages.get("log.start", this.owner, this.repo, this.output, exportFormat.handlerId()));
        List<GithubContributor> contributors = fetchContributors(issuesMode, messages);
        logFetchResult(contributors, messages);
        log.info("{}", messages.get("log.exporting", exportFormat.handlerId(), this.output));
        this.reportExporterFactory.get().export(contributors, this.owner, this.repo, exportFormat, this.output,
                issuesMode.isEnabled(), messages);
        log.info("{}", messages.get("log.success", contributors.size(), this.output));
    }

    private List<GithubContributor> fetchContributors(IssueIncludeMode issuesMode, MessageResolver messages) {
        String effectiveToken = resolveToken();
        try (GithubApiClient client = this.apiClientFactory.get()) {
            return client.fetchContributors(this.owner, this.repo, effectiveToken, issuesMode, messages);
        }
    }

    private String resolveToken() {
        if (this.token != null && !this.token.isBlank()) {
            return this.token.trim();
        }
        String envToken = this.envTokenSupplier.get();
        if (envToken != null && !envToken.isBlank()) {
            return envToken.trim();
        }
        return null;
    }

    private void logFetchResult(List<GithubContributor> contributors, MessageResolver messages) {
        if (contributors.isEmpty()) {
            log.warn("{}", messages.get("log.empty", this.owner, this.repo));
        } else {
            log.info("{}", messages.get("log.fetched", contributors.size(), this.owner, this.repo));
        }
    }

    private static String extractLanguageArg(String[] args) {
        if (args == null) {
            return "en";
        }
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (("-l".equals(arg) || "--lang".equals(arg)) && i + 1 < args.length) {
                return args[i + 1];
            }
            if (arg.startsWith("--lang=")) {
                return arg.substring("--lang=".length());
            }
        }
        return "en";
    }

    static final class VersionProvider implements IVersionProvider {

        @Override
        public String[] getVersion() {
            return new String[] { TOOL_NAME + " " + resolveVersion() };
        }

    }

}
