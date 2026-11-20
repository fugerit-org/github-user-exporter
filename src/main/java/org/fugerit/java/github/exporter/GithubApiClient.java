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
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    private static final TypeReference<List<GithubContributor>> CONTRIBUTOR_LIST_TYPE = new TypeReference<>() {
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
        List<GithubContributor> contributors = new ArrayList<>();
        Set<URI> visited = new HashSet<>();
        URI nextUri = buildContributorsUri(owner, repo);
        int page = 1;
        while (nextUri != null && visited.add(nextUri)) {
            PageResult result = fetchPage(nextUri, owner, repo, token, page, messages);
            contributors.addAll(result.contributors());
            nextUri = result.nextUri().orElse(null);
            page++;
        }
        return List.copyOf(contributors);
    }

    private PageResult fetchPage(URI uri, String owner, String repo, String token, int page,
            MessageResolver messages) {
        log.info("{}", messages.get("log.fetching", owner, repo, page));
        HttpRequest request = buildRequest(uri, token);
        HttpResponse<InputStream> response = sendRequest(request, messages);
        try (InputStream body = response.body()) {
            return handleResponse(response, body, owner, repo, messages);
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

    private PageResult handleResponse(HttpResponse<InputStream> response, InputStream body, String owner, String repo,
            MessageResolver messages) throws IOException {
        int status = response.statusCode();
        if (status == 200) {
            List<GithubContributor> pageItems = this.objectMapper.readValue(body, CONTRIBUTOR_LIST_TYPE);
            return new PageResult(pageItems, extractNextUri(response.headers()));
        }
        if (status == 204) {
            return new PageResult(List.of(), Optional.empty());
        }
        throw buildStatusException(response, owner, repo, messages);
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

    private URI buildContributorsUri(String owner, String repo) {
        String encodedOwner = encodeSegment(owner);
        String encodedRepo = encodeSegment(repo);
        return URI.create(String.format("%s/repos/%s/%s/contributors?per_page=%d&page=1",
                this.apiBaseUrl, encodedOwner, encodedRepo, PER_PAGE));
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

    private record PageResult(List<GithubContributor> contributors, Optional<URI> nextUri) {
    }

}
