package org.fugerit.java.github.exporter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
    void testFetchContributorsPaginatedWithToken() {
        AtomicReference<String> authHeader = new AtomicReference<>();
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

        try (GithubApiClient client = new GithubApiClient(HttpClient.newHttpClient(), this.baseUrl)) {
            List<GithubContributor> users = client.fetchContributors("fugerit-org", "fj-doc", "test-token",
                    MessageResolver.forLanguage("en"));
            assertEquals(2, users.size());
            assertEquals("alice", users.get(0).login());
            assertEquals("bob", users.get(1).login());
            assertEquals("Bearer test-token", authHeader.get());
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
