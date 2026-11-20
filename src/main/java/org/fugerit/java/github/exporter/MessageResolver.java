package org.fugerit.java.github.exporter;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MessageResolver {

    private static final Logger log = LoggerFactory.getLogger(MessageResolver.class);

    private static final String BUNDLE_NAME = "messages";
    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("en", "it");

    private final Locale locale;
    private final ResourceBundle bundle;

    private MessageResolver(Locale locale) {
        this.locale = locale;
        this.bundle = ResourceBundle.getBundle(BUNDLE_NAME, locale);
    }

    public static MessageResolver forLanguage(String langTag) {
        if (langTag == null || langTag.isBlank()) {
            return new MessageResolver(Locale.ENGLISH);
        }
        String normalized = Locale.forLanguageTag(langTag.trim()).getLanguage().toLowerCase(Locale.ROOT);
        if (SUPPORTED_LANGUAGES.contains(normalized)) {
            return new MessageResolver(Locale.forLanguageTag(normalized));
        }
        MessageResolver fallback = new MessageResolver(Locale.ENGLISH);
        log.warn("{}", fallback.get("log.unsupportedLang", langTag));
        return fallback;
    }

    public String get(String key, Object... args) {
        String pattern = this.bundle.getString(key);
        if (args == null || args.length == 0) {
            return pattern;
        }
        return new MessageFormat(pattern, this.locale).format(args);
    }

    public Map<String, String> tableHeaders() {
        return Map.ofEntries(
                Map.entry("login", this.get("table.header.login")),
                Map.entry("id", this.get("table.header.id")),
                Map.entry("name", this.get("table.header.name")),
                Map.entry("email", this.get("table.header.email")),
                Map.entry("role", this.get("table.header.role")),
                Map.entry("activity", this.get("table.header.activity")),
                Map.entry("authoredIssues", this.get("header.issues.authored")),
                Map.entry("assignedIssues", this.get("header.issues.assigned")),
                Map.entry("htmlUrl", this.get("table.header.htmlUrl")),
                Map.entry("type", this.get("table.header.type")),
                Map.entry("contributions", this.get("table.header.contributions")));
    }

    public String roleLabel(boolean collaborator) {
        return this.get(collaborator ? "role.collaborator" : "role.contributor");
    }

    public String languageTag() {
        return this.locale.getLanguage();
    }

    public ResourceBundle bundle() {
        return this.bundle;
    }

}
