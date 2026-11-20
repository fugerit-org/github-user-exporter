package org.fugerit.java.github.exporter;

import java.util.Locale;

public enum ExportFormat {

    CSV("csv"),
    XLSX("xlsx");

    private final String handlerId;

    ExportFormat(String handlerId) {
        this.handlerId = handlerId;
    }

    public String handlerId() {
        return this.handlerId;
    }

    public static ExportFormat parse(String value, MessageResolver messages) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(messages.get("error.invalidFormat", String.valueOf(value)));
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (ExportFormat format : values()) {
            if (format.handlerId.equals(normalized)) {
                return format;
            }
        }
        throw new IllegalArgumentException(messages.get("error.invalidFormat", value));
    }

}
