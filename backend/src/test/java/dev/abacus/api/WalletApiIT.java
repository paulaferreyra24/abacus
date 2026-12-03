package dev.abacus.api;

import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.IntegrationTest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

/** US-03, US-04, US-05 and US-07 through real HTTP against PostgreSQL. */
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

    @AfterEach
    void close() {
        api.close();
    }

    private Api.Response open() {
        return api.post("/api/wallets", Map.of(), Optional.empty());
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private Api.Response topUp(String wallet, String amount) {
        return api.post("/api/wallets/" + wallet + "/top-ups", Map.of("amount", amount), key());
    }

    private Api.Response send(String from, String toAlias, String amount, String key) {
        return api.post(
                "/api/wallets/" + from + "/transfers",
                Map.of("to", toAlias, "amount", amount, "description", "Pizza"),
                key);
    }

    private String balance(String wallet) {
        return api.get("/api/wallets/" + wallet).text("balance");
    }

    @Test
    void opens_a_wallet_with_zero_balance_and_an_alias() {
        var response = open();

        assertThat(response.status()).isEqualTo(201);
        assertThat(response.header("Location")).isEqualTo("/api/wallets/" + response.text("id"));
        assertThat(response.text("balance")).isEqualTo("0.00");
        assertThat(response.text("currency")).isEqualTo("ARS");
        assertThat(response.text("alias")).matches("[a-z]+\\.[a-z]+\\.[a-z]+");
    }

    @Test
    void top_up_send_and_read_the_history() {
        var ana = open();
        var bruno = open();

        var topUp = topUp(ana.text("id"), "1000.00");
        var transfer = send(ana.text("id"), bruno.text("alias"), "250.50", key());

        assertThat(topUp.status()).isEqualTo(201);
        assertThat(transfer.status()).isEqualTo(201);
        assertThat(transfer.header("Idempotent-Replayed")).isEqualTo("false");
        assertThat(transfer.text("amount")).isEqualTo("-250.50");
        assertThat(transfer.text("balanceAfter")).isEqualTo("749.50");
        assertThat(transfer.text("counterparty")).isEqualTo(bruno.text("alias"));
        assertThat(balance(ana.text("id"))).isEqualTo("749.50");
        assertThat(balance(bruno.text("id"))).isEqualTo("250.50");

        var history =
                api.get("/api/wallets/" + ana.text("id") + "/movements").json().get("items");
        assertThat(history).hasSize(2);
        assertThat(history.get(0).get("kind").asString()).isEqualTo("TRANSFER");
        assertThat(history.get(0).get("description").asString()).isEqualTo("Pizza");
        assertThat(history.get(1).get("kind").asString()).isEqualTo("TOP_UP");
        assertThat(history.get(1).get("counterparty").isNull()).isTrue();

        var received = api.get("/api/wallets/" + bruno.text("id") + "/movements")
                .json()
                .get("items");
        assertThat(received.get(0).get("amount").asString()).isEqualTo("250.50");
        assertThat(received.get(0).get("counterparty").asString()).isEqualTo(ana.text("alias"));
    }

    @Test
    void a_retry_with_the_same_key_replays_without_moving_money_again() {
        var ana = open();
        var bruno = open();
        topUp(ana.text("id"), "100.00");
        var key = key();

        var first = send(ana.text("id"), bruno.text("alias"), "40.00", key);
        var retry = send(ana.text("id"), bruno.text("alias"), "40.00", key);

        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.header("Idempotent-Replayed")).isEqualTo("true");
        assertThat(retry.text("transactionId")).isEqualTo(first.text("transactionId"));
        assertThat(balance(ana.text("id"))).isEqualTo("60.00");
    }

    @Test
    void reusing_a_key_for_a_different_request_is_refused() {
        var ana = open();
        var bruno = open();
        topUp(ana.text("id"), "100.00");
        var key = key();
        send(ana.text("id"), bruno.text("alias"), "40.00", key);

        var reused = send(ana.text("id"), bruno.text("alias"), "41.00", key);

        assertProblem(reused, 422, "idempotency-key-reused");
        assertThat(balance(ana.text("id"))).isEqualTo("60.00");
    }

    @Test
    void refusals_are_problem_details_with_a_stable_code() {
        var ana = open();
        var bruno = open();
        topUp(ana.text("id"), "10.00");
        var from = ana.text("id");

        assertProblem(send(from, bruno.text("alias"), "10.01", key()), 422, "insufficient-funds");
        assertProblem(send(from, ana.text("alias"), "1.00", key()), 422, "same-account");
        assertProblem(send(from, "nobody.here.yet", "1.00", key()), 404, "not-found");
        assertProblem(send(from, bruno.text("alias"), "1.005", key()), 400, "invalid-amount");
        assertProblem(send(from, bruno.text("alias"), "0", key()), 400, "invalid-amount");
        assertProblem(send(from, "no", "1.00", key()), 400, "invalid-alias");
        assertProblem(topUp(from, "1000000.01"), 422, "limit-exceeded");
        assertProblem(
                api.post(
                        "/api/wallets/" + from + "/transfers",
                        Map.of("to", bruno.text("alias"), "amount", "1.00", "description", "x".repeat(141)),
                        key()),
                400,
                "invalid-description");
        assertProblem(
                api.post("/api/wallets/" + from + "/top-ups", Map.of("amount", "1.00"), Optional.empty()),
                400,
                "invalid-idempotency-key");
        assertProblem(api.get("/api/wallets/" + UUID.randomUUID()), 404, "not-found");
        assertThat(balance(from)).as("nothing moved").isEqualTo("10.00");
    }

    @Test
    void the_funding_account_is_not_a_wallet() {
        var funding = "00000000-0000-0000-0000-000000000001";

        assertProblem(api.get("/api/wallets/" + funding), 404, "not-found");
        assertProblem(topUp(funding, "1.00"), 404, "not-found");
    }

    @Test
    void history_pages_with_a_cursor() {
        var ana = open();
        for (var amount : List.of("1.00", "2.00", "3.00")) {
            topUp(ana.text("id"), amount);
        }
        var path = "/api/wallets/" + ana.text("id") + "/movements?limit=2";

        var first = api.get(path);
        var second = api.get(path + "&before=" + first.text("nextCursor"));

        assertThat(first.json().get("items")).hasSize(2);
        assertThat(first.json().get("items").get(0).get("amount").asString()).isEqualTo("3.00");
        assertThat(second.json().get("items")).hasSize(1);
        assertThat(second.json().get("items").get(0).get("amount").asString()).isEqualTo("1.00");
        assertThat(second.text("nextCursor")).isNull();
    }

    @Test
    void publishes_openapi_docs() {
        var docs = api.get("/v3/api-docs");

        assertThat(docs.status()).isEqualTo(200);
        assertThat(docs.json().get("paths").has("/api/wallets/{id}/transfers")).isTrue();
    }

    private static void assertProblem(Api.Response response, int status, String code) {
        assertThat(response.status()).as(response.raw().body()).isEqualTo(status);
        assertThat(response.header("Content-Type")).startsWith("application/problem+json");
        assertThat(response.text("code")).isEqualTo(code);
        assertThat(response.text("type")).isEqualTo("urn:abacus:problem:" + code);
    }
}
