package org.fugerit.java.github.exporter;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

public class GithubApiClient implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(GithubApiClient.class);

    private static final String DEFAULT_API_BASE_URL = "https://api.github.com";
    private static final String ACCEPT_HEADER = "application/vnd.github+json";
    private static final String API_VERSION_HEADER = "X-GitHub-Api-Version";
    private static final String API_VERSION = "2022-11-28";
    private static final String USER_AGENT = "github-user-exporter/1.0.0";
    private static final String RATE_LIMIT_REMAINING = "X-RateLimit-Remaining";
    private static final int PER_PAGE = 100;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final Pattern NEXT_LINK_PATTERN = Pattern.compile("<([^>]+)>;\\s*rel=\"next\"");
    private static final UserProfile EMPTY_PROFILE = new UserProfile(null, null);

    private static final TypeReference<List<ApiUser>> USER_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<ApiIssue>> ISSUE_LIST_TYPE = new TypeReference<>() {
    };

    private final HttpClient httpClient;
    private final String apiBaseUrl;
    private final ObjectMapper objectMapper;

    public GithubApiClient() {
        this(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(), DEFAULT_API_BASE_URL);
    }

    public GithubApiClient(HttpClient httpClient, String apiBaseUrl) {
        this.httpClient = httpClient;
        this.apiBaseUrl = stripTrailingSlash(apiBaseUrl);
        this.objectMapper = new ObjectMapper();
    }

    public List<GithubContributor> fetchContributors(String owner, String repo, String token,
            MessageResolver messages) {
        return fetchContributors(owner, repo, token, IssueIncludeMode.NONE, messages);
    }

    public List<GithubContributor> fetchContributors(String owner, String repo, String token,
            IssueIncludeMode issuesMode, MessageResolver messages) {
        IssueIncludeMode effectiveMode = issuesMode != null ? issuesMode : IssueIncludeMode.NONE;
        List<ApiUser> committers = fetchPaginated(
                buildRepoUri(owner, repo, "contributors?per_page=" + PER_PAGE + "&page=1"),
                "contributors", USER_LIST_TYPE, owner, repo, token, messages, false);
        List<ApiUser> collaborators = fetchCollaborators(owner, repo, token, messages);

        Map<String, ApiUser> uniqueUsers = new LinkedHashMap<>();
        mergeUsers(uniqueUsers, committers);
        Map<String, IssueStats> issueStats = fetchAndCollectIssueUsers(
                owner, repo, token, effectiveMode, uniqueUsers, messages);
        mergeUsers(uniqueUsers, collaborators);

        Set<String> collaboratorLogins = collectLogins(collaborators);
        return enrichUsers(uniqueUsers.values(), collaboratorLogins, issueStats, token, messages);
    }

    private Map<String, IssueStats> fetchAndCollectIssueUsers(String owner, String repo, String token,
            IssueIncludeMode mode, Map<String, ApiUser> uniqueUsers, MessageResolver messages) {
        Map<String, IssueStats> issueStats = new HashMap<>();
        if (!mode.isEnabled()) {
            return issueStats;
        }
        List<ApiIssue> issues = fetchPaginated(
                buildRepoUri(owner, repo, "issues?state=all&per_page=" + PER_PAGE + "&page=1"),
                "issues", ISSUE_LIST_TYPE, owner, repo, token, messages, true);
        collectIssueUsers(issues, mode, uniqueUsers, issueStats);
        log.info("{}", messages.get("log.loadedIssueUsers", issueStats.size(), mode.name()));
        return issueStats;
    }

    private static void collectIssueUsers(List<ApiIssue> issues, IssueIncludeMode mode,
            Map<String, ApiUser> uniqueUsers, Map<String, IssueStats> issueStats) {
        for (ApiIssue issue : issues) {
            if (issue == null) {
                continue;
            }
            if (mode.includeAuthors()) {
                collectIssueAuthor(issue, uniqueUsers, issueStats);
            }
            if (mode.includeAssignees()) {
                collectIssueAssignees(issue, uniqueUsers, issueStats);
            }
        }
    }

    private static void collectIssueAuthor(ApiIssue issue, Map<String, ApiUser> uniqueUsers,
            Map<String, IssueStats> issueStats) {
        ApiUser author = issue.user();
        if (hasLogin(author)) {
            String key = normalizeLogin(author.login());
            uniqueUsers.putIfAbsent(key, author);
            issueStats.computeIfAbsent(key, k -> new IssueStats()).recordAuthor();
        }
    }

    private static void collectIssueAssignees(ApiIssue issue, Map<String, ApiUser> uniqueUsers,
            Map<String, IssueStats> issueStats) {
        Map<String, ApiUser> issueAssignees = extractUniqueAssignees(issue);
        for (Map.Entry<String, ApiUser> entry : issueAssignees.entrySet()) {
            uniqueUsers.putIfAbsent(entry.getKey(), entry.getValue());
            issueStats.computeIfAbsent(entry.getKey(), k -> new IssueStats()).recordAssignee();
        }
    }

    private static Map<String, ApiUser> extractUniqueAssignees(ApiIssue issue) {
        Map<String, ApiUser> assignees = new LinkedHashMap<>();
        addIfValid(assignees, issue.assignee());
        if (issue.assignees() != null) {
            for (ApiUser assignee : issue.assignees()) {
                addIfValid(assignees, assignee);
            }
        }
        return assignees;
    }

    private static void addIfValid(Map<String, ApiUser> target, ApiUser user) {
        if (hasLogin(user)) {
            target.putIfAbsent(normalizeLogin(user.login()), user);
        }
    }

    private static boolean hasLogin(ApiUser user) {
        return user != null && user.login() != null && !user.login().isBlank();
    }

    private List<ApiUser> fetchCollaborators(String owner, String repo, String token, MessageResolver messages) {
        if (token == null || token.isBlank()) {
            log.info("{}", messages.get("log.collaboratorsSkipped"));
            return List.of();
        }
        URI initialUri = buildRepoUri(owner, repo, "collaborators?per_page=" + PER_PAGE + "&page=1");
        return fetchCollaboratorPages(initialUri, owner, repo, token, messages);
    }

    private List<ApiUser> fetchCollaboratorPages(URI initialUri, String owner, String repo, String token,
            MessageResolver messages) {
        List<ApiUser> results = new ArrayList<>();
        Set<URI> visited = new HashSet<>();
        URI nextUri = initialUri;
        int page = 1;
        while (nextUri != null && visited.add(nextUri)) {
            PageResult<ApiUser> result = fetchCollaboratorPage(nextUri, owner, repo, token, page, messages);
            results.addAll(result.items());
            nextUri = result.nextUri().orElse(null);
            page++;
        }
        return results;
    }

    private PageResult<ApiUser> fetchCollaboratorPage(URI uri, String owner, String repo, String token, int page,
            MessageResolver messages) {
        log.info("{}", messages.get("log.fetching", "collaborators", owner, repo, page));
        HttpResponse<InputStream> response = sendRequest(buildRequest(uri, token), messages);
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status == 401 || status == 403) {
                log.warn("{}", messages.get("log.collaboratorsUnauthorized", owner, repo, status));
                return new PageResult<>(List.of(), Optional.empty());
            }
            return handleResponse(response, body, USER_LIST_TYPE, owner, repo, messages, false);
        } catch (IOException e) {
            throw new ExportException(messages.get("error.io", e.getMessage()), e);
        }
    }

    private <T> List<T> fetchPaginated(URI initialUri, String resourceLabel, TypeReference<List<T>> typeRef,
            String owner, String repo, String token, MessageResolver messages, boolean allowGone) {
        List<T> items = new ArrayList<>();
        Set<URI> visited = new HashSet<>();
        URI nextUri = initialUri;
        int page = 1;
        while (nextUri != null && visited.add(nextUri)) {
            PageResult<T> result = fetchPage(nextUri, resourceLabel, typeRef, owner, repo, token, page, messages,
                    allowGone);
            items.addAll(result.items());
            nextUri = result.nextUri().orElse(null);
            page++;
        }
        return items;
    }

    private <T> PageResult<T> fetchPage(URI uri, String resourceLabel, TypeReference<List<T>> typeRef, String owner,
            String repo, String token, int page, MessageResolver messages, boolean allowGone) {
        log.info("{}", messages.get("log.fetching", resourceLabel, owner, repo, page));
        HttpResponse<InputStream> response = sendRequest(buildRequest(uri, token), messages);
        try (InputStream body = response.body()) {
            return handleResponse(response, body, typeRef, owner, repo, messages, allowGone);
        } catch (IOException e) {
            throw new ExportException(messages.get("error.io", e.getMessage()), e);
        }
    }

    private <T> PageResult<T> handleResponse(HttpResponse<InputStream> response, InputStream body,
            TypeReference<List<T>> typeRef, String owner, String repo, MessageResolver messages, boolean allowGone)
            throws IOException {
        int status = response.statusCode();
        if (status == 200) {
            List<T> pageItems = this.objectMapper.readValue(body, typeRef);
            return new PageResult<>(pageItems, extractNextUri(response.headers()));
        }
        if (status == 204 || (allowGone && status == 410)) {
            return new PageResult<>(List.of(), Optional.empty());
        }
        throw buildStatusException(response, owner, repo, messages);
    }

    private static void mergeUsers(Map<String, ApiUser> target, List<ApiUser> users) {
        for (ApiUser user : users) {
            addIfValid(target, user);
        }
    }

    private static Set<String> collectLogins(List<ApiUser> users) {
        return users.stream()
                .map(ApiUser::login)
                .filter(login -> login != null && !login.isBlank())
                .map(GithubApiClient::normalizeLogin)
                .collect(Collectors.toSet());
    }

    private List<GithubContributor> enrichUsers(Collection<ApiUser> users, Set<String> collaboratorLogins,
            Map<String, IssueStats> issueStats, String token, MessageResolver messages) {
        Map<String, UserProfile> profileCache = new HashMap<>();
        List<GithubContributor> enriched = new ArrayList<>(users.size());
        for (ApiUser user : users) {
            enriched.add(toEnrichedContributor(user, collaboratorLogins, issueStats, token, profileCache, messages));
        }
        return List.copyOf(enriched);
    }

    private GithubContributor toEnrichedContributor(ApiUser user, Set<String> collaboratorLogins,
            Map<String, IssueStats> issueStats, String token, Map<String, UserProfile> profileCache,
            MessageResolver messages) {
        String key = normalizeLogin(user.login());
        boolean isCollaborator = collaboratorLogins.contains(key);
        UserProfile profile = fetchUserProfile(user.login(), token, profileCache, messages);
        IssueStats stats = issueStats.get(key);
        String activity = formatActivity(stats, messages);
        int authoredIssuesCount = stats != null ? stats.authoredCount : 0;
        int assignedIssuesCount = stats != null ? stats.assignedCount : 0;
        return new GithubContributor(
                user.login(),
                user.id(),
                profile.name(),
                profile.email(),
                messages.roleLabel(isCollaborator),
                isCollaborator,
                activity,
                authoredIssuesCount,
                assignedIssuesCount,
                user.htmlUrl(),
                user.type(),
                user.contributions());
    }

    private static String formatActivity(IssueStats stats, MessageResolver messages) {
        if (stats == null || stats.activities.isEmpty()) {
            return "-";
        }
        return stats.activities.stream()
                .map(activity -> messages.get(activity.messageKey()))
                .collect(Collectors.joining(", "));
    }

    private UserProfile fetchUserProfile(String login, String token, Map<String, UserProfile> cache,
            MessageResolver messages) {
        String key = normalizeLogin(login);
        UserProfile cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        UserProfile loaded = loadUserProfile(login, token, messages);
        cache.put(key, loaded);
        return loaded;
    }

    private UserProfile loadUserProfile(String login, String token, MessageResolver messages) {
        log.info("{}", messages.get("log.enriching", login));
        URI profileUri = URI.create(String.format("%s/users/%s", this.apiBaseUrl, encodeSegment(login)));
        HttpResponse<InputStream> response = sendRequest(buildRequest(profileUri, token), messages);
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status == 200) {
                return this.objectMapper.readValue(body, UserProfile.class);
            }
            log.warn("{}", messages.get("log.enrichFailed", login, status));
            return EMPTY_PROFILE;
        } catch (IOException e) {
            throw new ExportException(messages.get("error.io", e.getMessage()), e);
        }
    }

    private HttpResponse<InputStream> sendRequest(HttpRequest request, MessageResolver messages) {
        try {
            return this.httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new ExportException(messages.get("error.io", e.getMessage()), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ExportException(messages.get("error.interrupted"), e);
        }
    }

    private ExportException buildStatusException(HttpResponse<InputStream> response, String owner, String repo,
            MessageResolver messages) {
        int status = response.statusCode();
        return switch (status) {
            case 401 -> new ExportException(messages.get("error.unauthorized"));
            case 403 -> isRateLimited(response.headers())
                    ? new ExportException(messages.get("error.rateLimited"))
                    : new ExportException(messages.get("error.forbidden", owner, repo));
            case 404 -> new ExportException(messages.get("error.notFound", owner, repo));
            default -> new ExportException(messages.get("error.httpStatus", status));
        };
    }

    private HttpRequest buildRequest(URI uri, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", ACCEPT_HEADER)
                .header(API_VERSION_HEADER, API_VERSION)
                .header("User-Agent", USER_AGENT)
                .GET();
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token.trim());
        }
        return builder.build();
    }

    private URI buildRepoUri(String owner, String repo, String resourcePath) {
        return URI.create(String.format("%s/repos/%s/%s/%s",
                this.apiBaseUrl, encodeSegment(owner), encodeSegment(repo), resourcePath));
    }

    private static Optional<URI> extractNextUri(HttpHeaders headers) {
        for (String linkHeader : headers.allValues("Link")) {
            Matcher matcher = NEXT_LINK_PATTERN.matcher(linkHeader);
            if (matcher.find()) {
                return Optional.of(URI.create(matcher.group(1)));
            }
        }
        return Optional.empty();
    }

    private static boolean isRateLimited(HttpHeaders headers) {
        return headers.firstValue(RATE_LIMIT_REMAINING).map("0"::equals).orElse(false);
    }

    private static String normalizeLogin(String login) {
        return login.toLowerCase(Locale.ROOT);
    }

    private static String encodeSegment(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @Override
    public void close() {
        this.httpClient.close();
    }

    private enum IssueActivity {
        AUTHOR("activity.issueAuthor"),
        ASSIGNEE("activity.assignee");

        private final String messageKey;

        IssueActivity(String messageKey) {
            this.messageKey = messageKey;
        }

        String messageKey() {
            return this.messageKey;
        }
    }

    private static final class IssueStats {
        private final Set<IssueActivity> activities = EnumSet.noneOf(IssueActivity.class);
        private int authoredCount;
        private int assignedCount;

        void recordAuthor() {
            this.activities.add(IssueActivity.AUTHOR);
            this.authoredCount++;
        }

        void recordAssignee() {
            this.activities.add(IssueActivity.ASSIGNEE);
            this.assignedCount++;
        }
    }

    private record PageResult<T>(List<T> items, Optional<URI> nextUri) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ApiUser(
            String login,
            long id,
            @JsonProperty("html_url") String htmlUrl,
            String type,
            int contributions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ApiIssue(ApiUser user, ApiUser assignee, List<ApiUser> assignees) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record UserProfile(String name, String email) {
    }

}
