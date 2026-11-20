package org.fugerit.java.github.exporter;

import java.util.Locale;

public enum IssueIncludeMode {

    NONE,
    AUTHOR,
    ASSIGNEE,
    ALL;

    public boolean isEnabled() {
        return this != NONE;
    }

    public boolean includeAuthors() {
        return this == AUTHOR || this == ALL;
    }

    public boolean includeAssignees() {
        return this == ASSIGNEE || this == ALL;
    }

    public static IssueIncludeMode parse(String value, MessageResolver messages) {
        if (value == null || value.isBlank()) {
            return NONE;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "NONE" -> NONE;
            case "AUTHOR" -> AUTHOR;
            case "ASSIGNEE" -> ASSIGNEE;
            case "ALL", "BOTH" -> ALL;
            default -> throw new IllegalArgumentException(messages.get("error.invalidIssuesMode", value));
        };
    }

}
