package com.flagship.orders.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/** Tiny real-HTTP client for integration tests (thread-safe; used from concurrent threads). */
public class TestApi {

    public record Resp(int status, JsonNode body, HttpResponse<String> raw) {
        public String header(String name) {
            return raw.headers().firstValue(name).orElse(null);
        }
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    public static final String PASSWORD = "Password123!";

    private final String baseUrl;

    public TestApi(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String login(String email) {
        Resp r = send("POST", "/api/auth/login", null, Map.of("email", email, "password", PASSWORD), Map.of());
        if (r.status() != 200) {
            throw new IllegalStateException("login failed for " + email + ": " + r.status() + " " + r.body());
        }
        return r.body().get("accessToken").asText();
    }

    public Resp get(String path, String token) {
        return send("GET", path, token, null, Map.of());
    }

    public Resp post(String path, String token, Object body) {
        return send("POST", path, token, body, Map.of());
    }

    public Resp checkout(String token, String key, Object body) {
        return send("POST", "/api/orders/checkout", token, body, key == null ? Map.of() : Map.of("Idempotency-Key", key));
    }

    public Resp send(String method, String path, String token, Object body, Map<String, String> headers) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json");
            if (token != null) {
                b.header("Authorization", "Bearer " + token);
            }
            headers.forEach(b::header);
            HttpRequest.BodyPublisher publisher = body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body instanceof String s ? s : MAPPER.writeValueAsString(body));
            HttpResponse<String> res = CLIENT.send(b.method(method, publisher).build(), HttpResponse.BodyHandlers.ofString());
            JsonNode json = res.body() == null || res.body().isBlank() ? MAPPER.nullNode() : MAPPER.readTree(res.body());
            return new Resp(res.statusCode(), json, res);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
