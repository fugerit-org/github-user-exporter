package org.fugerit.java.github.exporter;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(name = "github-user-exporter", mixinStandardHelpOptions = true, version = "1.0.0")
public class GithubUserExporterCli implements Callable<Integer> {

    private static final Logger log = LoggerFactory.getLogger(GithubUserExporterCli.class);

    @Option(names = { "-o", "--owner" }, required = true, descriptionKey = "cli.option.owner")
    private String owner;

    @Option(names = { "-r", "--repo" }, required = true, descriptionKey = "cli.option.repo")
    private String repo;

    @Option(names = { "-f", "--format" }, required = true, descriptionKey = "cli.option.format")
    private String format;

    @Option(names = { "--output", "-out" }, required = true, descriptionKey = "cli.option.output")
    private Path output;

    @Option(names = { "-t", "--token" }, descriptionKey = "cli.option.token")
    private String token;

    @Option(names = { "-l", "--lang" }, defaultValue = "en", descriptionKey = "cli.option.lang")
    private String lang;

    @Option(names = { "-im", "-iim",
            "--include-issues-mode" }, defaultValue = "NONE", descriptionKey = "cli.option.includeIssuesMode")
    private String includeIssuesMode;

    private final Supplier<GithubApiClient> apiClientFactory;
    private final UserReportExporter reportExporter;

    public GithubUserExporterCli() {
        this(GithubApiClient::new, new UserReportExporter());
    }

    GithubUserExporterCli(Supplier<GithubApiClient> apiClientFactory, UserReportExporter reportExporter) {
        this.apiClientFactory = apiClientFactory;
        this.reportExporter = reportExporter;
    }

    public static void main(String[] args) {
        int exitCode = createCommandLine(args).execute(args);
        System.exit(exitCode);
    }

    static CommandLine createCommandLine(String[] args) {
        return createCommandLine(new GithubUserExporterCli(), args);
    }

    static CommandLine createCommandLine(GithubUserExporterCli cli, String[] args) {
        MessageResolver messages = MessageResolver.forLanguage(extractLanguageArg(args));
        CommandLine commandLine = new CommandLine(cli);
        commandLine.setResourceBundle(messages.bundle());
        return commandLine;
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
        this.reportExporter.export(contributors, this.owner, this.repo, exportFormat, this.output,
                issuesMode.isEnabled(), messages);
        log.info("{}", messages.get("log.success", contributors.size(), this.output));
    }

    private List<GithubContributor> fetchContributors(IssueIncludeMode issuesMode, MessageResolver messages) {
        try (GithubApiClient client = this.apiClientFactory.get()) {
            return client.fetchContributors(this.owner, this.repo, this.token, issuesMode, messages);
        }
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

}
