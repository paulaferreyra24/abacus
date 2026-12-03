package dev.abacus.api;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A tiny HTTP client for the integration tests: real requests, real JSON, no framework magic. */
final class Api {

    record Response(int status, HttpResponse<String> raw, JsonNode json) {

        String body() {
            return raw.body();
        }

        String header(String name) {
            return raw.headers().firstValue(name).orElse(null);
        }

        String text(String field) {
            var node = json.get(field);
            return node == null || node.isNull() ? null : node.asString();
        }

        String text(String object, String field) {
            var node = json.get(object);
            return node == null ? null : node.get(field).asString();
        }
    }

    /** A signed-up user as the tests use them. */
    record User(String token, String id, String wallet, String alias, String email) {}

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    private final String base;
    private final JsonMapper json;
    private final Optional<String> token;

    Api(int port, JsonMapper json) {
        this("http://localhost:" + port, json, Optional.empty());
    }

    private Api(String base, JsonMapper json, Optional<String> token) {
        this.base = base;
        this.json = json;
        this.token = token;
    }

    /** The same client, sending {@code Authorization: Bearer <token>}. */
    Api as(String bearer) {
        return new Api(base, json, Optional.of(bearer));
    }

    Api as(User user) {
        return as(user.token());
    }

    Api anonymous() {
        return new Api(base, json, Optional.empty());
    }

    /** Signs up a new user with a unique email and returns their token and wallet. */
    User signUp(String name) {
        var email = name.toLowerCase().replace(' ', '.') + "." + UUID.randomUUID() + "@example.com";
        var response = anonymous()
                .post(
                        "/api/auth/sign-up",
                        Map.of("name", name, "email", email, "password", "correct horse battery"),
                        Optional.empty());
        if (response.status() != 201) {
            throw new IllegalStateException("sign-up failed: " + response.raw().body());
        }
        return new User(
                response.text("accessToken"),
                response.text("user", "id"),
                response.text("wallet", "id"),
                response.text("wallet", "alias"),
                email);
    }

    Response get(String path) {
        return send(HttpRequest.newBuilder(URI.create(base + path)).GET());
    }

    Response post(String path, Object body, Optional<String> idempotencyKey) {
        var request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        idempotencyKey.ifPresent(key -> request.header("Idempotency-Key", key));
        return send(request);
    }

    Response post(String path, Object body, String idempotencyKey) {
        return post(path, body, Optional.of(idempotencyKey));
    }

    Response patch(String path, Object body) {
        return send(HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))));
    }

    private Response send(HttpRequest.Builder request) {
        token.ifPresent(t -> request.header("Authorization", "Bearer " + t));
        try {
            var response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());
            var isJson = response.headers()
                    .firstValue("Content-Type")
                    .map(type -> type.contains("json"))
                    .orElse(false);
            var body = isJson && !response.body().isBlank() ? json.readTree(response.body()) : json.nullNode();
            return new Response(response.statusCode(), response, body);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    static void assertProblem(Response response, int status, String code) {
        org.assertj.core.api.Assertions.assertThat(response.status())
                .as(response.raw().body())
                .isEqualTo(status);
        org.assertj.core.api.Assertions.assertThat(response.header("Content-Type"))
                .startsWith("application/problem+json");
        org.assertj.core.api.Assertions.assertThat(response.text("code")).isEqualTo(code);
        org.assertj.core.api.Assertions.assertThat(response.text("type")).isEqualTo("urn:abacus:problem:" + code);
    }
}
