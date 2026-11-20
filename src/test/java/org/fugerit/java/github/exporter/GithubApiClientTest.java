package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class GithubApiClientTest {

    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress(0), 0);
        this.server.start();
        this.baseUrl = "http://localhost:" + this.server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        this.server.stop(0);
    }

    @Test
    void testFetchIssuesAllModeCountsCollaboratorsAndEnrichment() {
        AtomicReference<String> authHeader = new AtomicReference<>();
        Map<String, AtomicInteger> profileHits = new ConcurrentHashMap<>();

        this.server.createContext("/repos/fugerit-org/fj-doc/contributors", exchange -> {
            authHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String query = exchange.getRequestURI().getQuery();
            if (query != null && query.endsWith("&page=1")) {
                String nextLink = "<" + this.baseUrl
                        + "/repos/fugerit-org/fj-doc/contributors?per_page=100&page=2>; rel=\"next\"";
                exchange.getResponseHeaders().add("Link", nextLink);
                sendJson(exchange, 200,
                        "[{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\",\"contributions\":50}]");
            } else {
                sendJson(exchange, 200,
                        "[{\"login\":\"bob\",\"id\":2,\"html_url\":\"https://github.com/bob\",\"type\":\"User\",\"contributions\":10}]");
            }
        });
        this.server.createContext("/repos/fugerit-org/fj-doc/issues", exchange -> sendJson(exchange, 200,
                "[{\"user\":{\"login\":\"carol\",\"id\":3,\"html_url\":\"https://github.com/carol\",\"type\":\"User\"},"
                        + "\"assignee\":{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\"},"
                        + "\"assignees\":[{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\"},"
                        + "{\"login\":\"dave\",\"id\":4,\"html_url\":\"https://github.com/dave\",\"type\":\"User\"}]},"
                        + "{\"user\":{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\"},"
                        + "\"assignee\":{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\"},"
                        + "\"assignees\":[]},"
                        + "{\"user\":{\"login\":\"carol\",\"id\":3,\"html_url\":\"https://github.com/carol\",\"type\":\"User\"},"
                        + "\"assignee\":null,\"assignees\":[]}]"));
        this.server.createContext("/repos/fugerit-org/fj-doc/collaborators", exchange -> sendJson(exchange, 200,
                "[{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\"}]"));
        this.server.createContext("/users/", exchange -> {
            String login = exchange.getRequestURI().getPath().substring("/users/".length());
            profileHits.computeIfAbsent(login, k -> new AtomicInteger()).incrementAndGet();
            if ("alice".equals(login)) {
                sendJson(exchange, 200, "{\"name\":\"Alice Smith\",\"email\":\"alice@example.org\"}");
            } else if ("dave".equals(login)) {
                sendJson(exchange, 404, "{\"message\":\"Not Found\"}");
            } else {
                sendJson(exchange, 200, "{\"name\":null,\"email\":null}");
            }
        });

        try (GithubApiClient client = new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl)) {
            List<GithubContributor> users = client.fetchContributors("fugerit-org", "fj-doc", "test-token",
                    IssueIncludeMode.ALL, MessageResolver.forLanguage("en"));
            assertEquals(4, users.size());
            assertEquals("Bearer test-token", authHeader.get());

            GithubContributor alice = users.get(0);
            assertEquals("alice", alice.login());
            assertEquals("Alice Smith", alice.name());
            assertEquals("alice@example.org", alice.email());
            assertTrue(alice.collaborator());
            assertEquals("Collaborator", alice.role());
            assertEquals("Issue Author, Assignee", alice.activity());
            assertEquals(1, alice.authoredIssuesCount());
            assertEquals(2, alice.assignedIssuesCount());
            assertEquals(50, alice.contributions());

            GithubContributor bob = users.get(1);
            assertEquals("bob", bob.login());
            assertFalse(bob.collaborator());
            assertEquals("Contributor", bob.role());
            assertEquals("-", bob.activity());
            assertEquals(0, bob.authoredIssuesCount());
            assertEquals(0, bob.assignedIssuesCount());
            assertEquals(10, bob.contributions());

            GithubContributor carol = users.get(2);
            assertEquals("carol", carol.login());
            assertEquals("Issue Author", carol.activity());
            assertEquals(2, carol.authoredIssuesCount());
            assertEquals(0, carol.assignedIssuesCount());
            assertEquals(0, carol.contributions());

            GithubContributor dave = users.get(3);
            assertEquals("dave", dave.login());
            assertEquals("Assignee", dave.activity());
            assertEquals(0, dave.authoredIssuesCount());
            assertEquals(1, dave.assignedIssuesCount());
            assertNull(dave.name());
            assertNull(dave.email());

            assertEquals(1, profileHits.get("alice").get());
            assertEquals(1, profileHits.get("bob").get());
        }
    }

    @Test
    void testSelectiveIssueModesNoneAuthorAssignee() {
        AtomicInteger issueHits = new AtomicInteger();
        this.server.createContext("/repos/fugerit-org/modes/contributors", exchange -> sendJson(exchange, 200,
                "[{\"login\":\"committer\",\"id\":1,\"html_url\":\"https://github.com/committer\",\"type\":\"User\",\"contributions\":3}]"));
        this.server.createContext("/repos/fugerit-org/modes/issues", exchange -> {
            issueHits.incrementAndGet();
            sendJson(exchange, 200,
                    "[{\"user\":{\"login\":\"authorOnly\",\"id\":2,\"html_url\":\"https://github.com/authorOnly\",\"type\":\"User\"},"
                            + "\"assignee\":{\"login\":\"assigneeOne\",\"id\":3,\"html_url\":\"https://github.com/assigneeOne\",\"type\":\"User\"},"
                            + "\"assignees\":[{\"login\":\"assigneeTwo\",\"id\":4,\"html_url\":\"https://github.com/assigneeTwo\",\"type\":\"User\"}]}]");
        });
        this.server.createContext("/users/",
                exchange -> sendJson(exchange, 200, "{\"name\":\"User\",\"email\":null}"));

        MessageResolver en = MessageResolver.forLanguage("en");
        try (GithubApiClient client = new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl)) {
            List<GithubContributor> noneUsers = client.fetchContributors("fugerit-org", "modes", null,
                    IssueIncludeMode.NONE, en);
            assertEquals(1, noneUsers.size());
            assertEquals(0, noneUsers.get(0).authoredIssuesCount());
            assertEquals(0, noneUsers.get(0).assignedIssuesCount());
            assertEquals(0, issueHits.get());

            List<GithubContributor> authorUsers = client.fetchContributors("fugerit-org", "modes", null,
                    IssueIncludeMode.AUTHOR, en);
            assertEquals(2, authorUsers.size());
            assertEquals("authorOnly", authorUsers.get(1).login());
            assertEquals("Issue Author", authorUsers.get(1).activity());
            assertEquals(1, authorUsers.get(1).authoredIssuesCount());
            assertEquals(0, authorUsers.get(1).assignedIssuesCount());

            List<GithubContributor> assigneeUsers = client.fetchContributors("fugerit-org", "modes", null,
                    IssueIncludeMode.ASSIGNEE, en);
            assertEquals(3, assigneeUsers.size());
            assertEquals("assigneeOne", assigneeUsers.get(1).login());
            assertEquals(0, assigneeUsers.get(1).authoredIssuesCount());
            assertEquals(1, assigneeUsers.get(1).assignedIssuesCount());
            assertEquals("assigneeTwo", assigneeUsers.get(2).login());
            assertEquals(0, assigneeUsers.get(2).authoredIssuesCount());
            assertEquals(1, assigneeUsers.get(2).assignedIssuesCount());
        }
    }

    @Test
    void testCollaboratorsFallbackWhenUnauthorized() {
        this.server.createContext("/repos/fugerit-org/pub/contributors", exchange -> sendJson(exchange, 200,
                "[{\"login\":\"alice\",\"id\":1,\"html_url\":\"https://github.com/alice\",\"type\":\"User\",\"contributions\":5}]"));
        this.server.createContext("/repos/fugerit-org/pub/issues",
                exchange -> sendJson(exchange, 410, "{\"message\":\"Issues are disabled\"}"));
        this.server.createContext("/repos/fugerit-org/pub/collaborators",
                exchange -> sendJson(exchange, 403, "{\"message\":\"Must have push access\"}"));
        this.server.createContext("/users/alice",
                exchange -> sendJson(exchange, 200, "{\"name\":\"Alice\",\"email\":null}"));

        try (GithubApiClient client = new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl)) {
            List<GithubContributor> users = client.fetchContributors("fugerit-org", "pub", "read-only-token",
                    IssueIncludeMode.ALL, MessageResolver.forLanguage("it"));
            assertEquals(1, users.size());
            assertFalse(users.get(0).collaborator());
            assertEquals("Contributore", users.get(0).role());
            assertEquals("Alice", users.get(0).name());
            assertEquals(0, users.get(0).authoredIssuesCount());
            assertEquals(0, users.get(0).assignedIssuesCount());
        }
    }

    @Test
    void testNoContentReturnsEmptyList() {
        this.server.createContext("/repos/fugerit-org/empty/contributors", exchange -> {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });

        try (GithubApiClient client = new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl)) {
            List<GithubContributor> users = client.fetchContributors("fugerit-org", "empty", null,
                    MessageResolver.forLanguage("en"));
            assertTrue(users.isEmpty());
        }
    }

    @Test
    void testErrorStatusCodes() {
        this.server.createContext("/repos/fugerit-org/not-found/contributors",
                exchange -> sendJson(exchange, 404, "{\"message\":\"Not Found\"}"));
        this.server.createContext("/repos/fugerit-org/unauthorized/contributors",
                exchange -> sendJson(exchange, 401, "{\"message\":\"Bad credentials\"}"));
        this.server.createContext("/repos/fugerit-org/rate-limited/contributors", exchange -> {
            exchange.getResponseHeaders().add("X-RateLimit-Remaining", "0");
            sendJson(exchange, 403, "{\"message\":\"API rate limit exceeded\"}");
        });
        this.server.createContext("/repos/fugerit-org/forbidden/contributors",
                exchange -> sendJson(exchange, 403, "{\"message\":\"Forbidden\"}"));
        this.server.createContext("/repos/fugerit-org/server-err/contributors",
                exchange -> sendJson(exchange, 500, "{\"message\":\"Error\"}"));

        MessageResolver it = MessageResolver.forLanguage("it");
        try (GithubApiClient client = new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl)) {
            ExportException e404 = assertThrows(ExportException.class,
                    () -> client.fetchContributors("fugerit-org", "not-found", null, it));
            assertTrue(e404.getMessage().contains("404"));

            ExportException e401 = assertThrows(ExportException.class,
                    () -> client.fetchContributors("fugerit-org", "unauthorized", null, it));
            assertTrue(e401.getMessage().contains("401"));

            ExportException eRate = assertThrows(ExportException.class,
                    () -> client.fetchContributors("fugerit-org", "rate-limited", null, it));
            assertTrue(eRate.getMessage().contains("--token"));

            ExportException eForbidden = assertThrows(ExportException.class,
                    () -> client.fetchContributors("fugerit-org", "forbidden", null, it));
            assertTrue(eForbidden.getMessage().contains("Accesso negato"));

            ExportException e500 = assertThrows(ExportException.class,
                    () -> client.fetchContributors("fugerit-org", "server-err", null, it));
            assertTrue(e500.getMessage().contains("500"));
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

}
