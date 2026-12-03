package dev.abacus.api;

import static dev.abacus.api.Api.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.IntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

/** US-03, US-04, US-05 and US-07 through real HTTP against PostgreSQL, as signed-in users. */
@IntegrationTest
class WalletApiIT {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    private Api api;

    @BeforeEach
    void client() {
        api = new Api(port, json);
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private Api.Response topUp(Api.User user, String amount) {
        return api.as(user).post("/api/wallets/" + user.wallet() + "/top-ups", Map.of("amount", amount), key());
    }

    private Api.Response send(Api.User from, String toAlias, String amount, String key) {
        return api.as(from)
                .post(
                        "/api/wallets/" + from.wallet() + "/transfers",
                        Map.of("to", toAlias, "amount", amount, "description", "Pizza"),
                        key);
    }

    private String balance(Api.User user) {
        return api.as(user).get("/api/wallets/" + user.wallet()).text("balance");
    }

    @Test
    void top_up_send_and_read_the_history() {
        var ana = api.signUp("Ana Gomez");
        var bruno = api.signUp("Bruno Diaz");

        var topUp = topUp(ana, "1000.00");
        var transfer = send(ana, bruno.alias(), "250.50", key());

        assertThat(topUp.status()).isEqualTo(201);
        assertThat(transfer.status()).isEqualTo(201);
        assertThat(transfer.header("Idempotent-Replayed")).isEqualTo("false");
        assertThat(transfer.text("amount")).isEqualTo("-250.50");
        assertThat(transfer.text("balanceAfter")).isEqualTo("749.50");
        assertThat(transfer.text("counterparty")).isEqualTo(bruno.alias());
        assertThat(balance(ana)).isEqualTo("749.50");
        assertThat(balance(bruno)).isEqualTo("250.50");

        var history = api.as(ana)
                .get("/api/wallets/" + ana.wallet() + "/movements")
                .json()
                .get("items");
        assertThat(history).hasSize(2);
        assertThat(history.get(0).get("kind").asString()).isEqualTo("TRANSFER");
        assertThat(history.get(0).get("description").asString()).isEqualTo("Pizza");
        assertThat(history.get(1).get("kind").asString()).isEqualTo("TOP_UP");
        assertThat(history.get(1).get("counterparty").isNull()).isTrue();

        var received = api.as(bruno)
                .get("/api/wallets/" + bruno.wallet() + "/movements")
                .json()
                .get("items");
        assertThat(received.get(0).get("amount").asString()).isEqualTo("250.50");
        assertThat(received.get(0).get("counterparty").asString()).isEqualTo(ana.alias());
    }

    @Test
    void a_retry_with_the_same_key_replays_without_moving_money_again() {
        var ana = api.signUp("Ana Gomez");
        var bruno = api.signUp("Bruno Diaz");
        topUp(ana, "100.00");
        var key = key();

        var first = send(ana, bruno.alias(), "40.00", key);
        var retry = send(ana, bruno.alias(), "40.00", key);

        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.header("Idempotent-Replayed")).isEqualTo("true");
        assertThat(retry.text("transactionId")).isEqualTo(first.text("transactionId"));
        assertThat(balance(ana)).isEqualTo("60.00");
    }

    @Test
    void reusing_a_key_for_a_different_request_is_refused() {
        var ana = api.signUp("Ana Gomez");
        var bruno = api.signUp("Bruno Diaz");
        topUp(ana, "100.00");
        var key = key();
        send(ana, bruno.alias(), "40.00", key);

        var reused = send(ana, bruno.alias(), "41.00", key);

        assertProblem(reused, 422, "idempotency-key-reused");
        assertThat(balance(ana)).isEqualTo("60.00");
    }

    @Test
    void refusals_are_problem_details_with_a_stable_code() {
        var ana = api.signUp("Ana Gomez");
        var bruno = api.signUp("Bruno Diaz");
        topUp(ana, "10.00");
        var asAna = api.as(ana);

        assertProblem(send(ana, bruno.alias(), "10.01", key()), 422, "insufficient-funds");
        assertProblem(send(ana, ana.alias(), "1.00", key()), 422, "same-account");
        assertProblem(send(ana, "nobody.here.yet", "1.00", key()), 404, "not-found");
        assertProblem(send(ana, bruno.alias(), "1.005", key()), 400, "invalid-amount");
        assertProblem(send(ana, bruno.alias(), "0", key()), 400, "invalid-amount");
        assertProblem(send(ana, "no", "1.00", key()), 400, "invalid-alias");
        assertProblem(topUp(ana, "1000000.01"), 422, "limit-exceeded");
        assertProblem(
                asAna.post(
                        "/api/wallets/" + ana.wallet() + "/transfers",
                        Map.of("to", bruno.alias(), "amount", "1.00", "description", "x".repeat(141)),
                        key()),
                400,
                "invalid-description");
        assertProblem(
                asAna.post("/api/wallets/" + ana.wallet() + "/top-ups", Map.of("amount", "1.00"), Optional.empty()),
                400,
                "invalid-idempotency-key");
        assertThat(balance(ana)).as("nothing moved").isEqualTo("10.00");
    }

    @Test
    void history_pages_with_a_cursor() {
        var ana = api.signUp("Ana Gomez");
        for (var amount : List.of("1.00", "2.00", "3.00")) {
            topUp(ana, amount);
        }
        var path = "/api/wallets/" + ana.wallet() + "/movements?limit=2";

        var first = api.as(ana).get(path);
        var second = api.as(ana).get(path + "&before=" + first.text("nextCursor"));

        assertThat(first.json().get("items")).hasSize(2);
        assertThat(first.json().get("items").get(0).get("amount").asString()).isEqualTo("3.00");
        assertThat(second.json().get("items")).hasSize(1);
        assertThat(second.json().get("items").get(0).get("amount").asString()).isEqualTo("1.00");
        assertThat(second.text("nextCursor")).isNull();
    }

    @Test
    void publishes_openapi_docs_without_a_token() {
        var docs = api.get("/v3/api-docs");

        assertThat(docs.status()).isEqualTo(200);
        assertThat(docs.json().get("paths").has("/api/wallets/{id}/transfers")).isTrue();
        assertThat(docs.json().get("components").get("securitySchemes").has("bearer"))
                .isTrue();
    }
}
