package org.fugerit.java.github.exporter;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.fugerit.java.core.cfg.ConfigRuntimeException;
import org.fugerit.java.doc.base.process.DocProcessContext;
import org.fugerit.java.doc.freemarker.process.FreemarkerDocProcessConfig;
import org.fugerit.java.doc.freemarker.process.FreemarkerDocProcessConfigFacade;

public class UserReportExporter {

    private static final String CONFIG_PATH = "cl://fm-doc-process-config.xml";
    private static final String CHAIN_ID = "users-report";

    private final FreemarkerDocProcessConfig docConfig;

    public UserReportExporter() {
        this.docConfig = FreemarkerDocProcessConfigFacade.loadConfigSafe(CONFIG_PATH);
    }

    public void export(List<GithubContributor> users, String owner, String repo, ExportFormat format,
            Path outputPath, MessageResolver messages) {
        export(users, owner, repo, format, outputPath, false, messages);
    }

    public void export(List<GithubContributor> users, String owner, String repo, ExportFormat format,
            Path outputPath, boolean includeIssues, MessageResolver messages) {
        try {
            ensureParentDirectory(outputPath);
            DocProcessContext context = buildContext(users, owner, repo, includeIssues, messages);
            try (OutputStream out = Files.newOutputStream(outputPath)) {
                this.docConfig.fullProcess(CHAIN_ID, context, format.handlerId(), out);
            }
        } catch (IOException | ConfigRuntimeException e) {
            throw new ExportException(messages.get("error.export", outputPath, e.getMessage()), e);
        }
    }

    private static DocProcessContext buildContext(List<GithubContributor> users, String owner, String repo,
            boolean includeIssues, MessageResolver messages) {
        return DocProcessContext.newContext()
                .withAtt("users", users)
                .withAtt("labels", messages.tableHeaders())
                .withAtt("includeIssues", includeIssues)
                .withAtt("docTitle", messages.get("doc.title", owner, repo))
                .withAtt("docLanguage", messages.languageTag());
    }

    private static void ensureParentDirectory(Path outputPath) throws IOException {
        Path parent = outputPath.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

}
