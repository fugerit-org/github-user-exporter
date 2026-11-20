package org.fugerit.java.github.exporter;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GithubContributor(
        String login,
        long id,
        String name,
        String email,
        String role,
        boolean collaborator,
        String activity,
        int authoredIssuesCount,
        int assignedIssuesCount,
        @JsonProperty("html_url") String htmlUrl,
        String type,
        int contributions) {
}
