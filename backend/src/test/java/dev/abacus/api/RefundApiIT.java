package dev.abacus.api;

import static dev.abacus.api.Api.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.IntegrationTest;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

/** US-09 through real HTTP against PostgreSQL. The 30-day window is covered by unit tests. */
@IntegrationTest
class RefundApiIT {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    private Api api;
    private Api.User ana;
    private Api.User bruno;
    private String pizza;

    @BeforeEach
    void ana_pays_bruno_fifty() {
        api = new Api(port, json);
        ana = api.signUp("Ana Gomez");
        bruno = api.signUp("Bruno Diaz");
        api.as(ana).post("/api/wallets/" + ana.wallet() + "/top-ups", Map.of("amount", "100.00"), key());
        pizza = api.as(ana)
                .post(
                        "/api/wallets/" + ana.wallet() + "/transfers",
                        Map.of("to", bruno.alias(), "amount", "50.00", "description", "Pizza"),
                        key())
                .text("transactionId");
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private Api.Response refund(Api.User by, String transfer, String amount, String key) {
        return api.as(by)
                .post(
                        "/api/wallets/" + by.wallet() + "/refunds",
                        Map.of("transfer", transfer, "amount", amount, "description", "Wrong order"),
                        key);
    }

    private String balance(Api.User user) {
        return api.as(user).get("/api/wallets/" + user.wallet()).text("balance");
    }

    @Test
    void the_recipient_refunds_in_parts_and_never_more_than_the_transfer() {
        var first = refund(bruno, pizza, "20.00", key());
        var second = refund(bruno, pizza, "30.00", key());
        var third = refund(bruno, pizza, "0.01", key());

        assertThat(first.status()).isEqualTo(201);
        assertThat(first.text("kind")).isEqualTo("REFUND");
        assertThat(first.text("amount")).isEqualTo("-20.00");
        assertThat(first.text("refundOf")).isEqualTo(pizza);
        assertThat(first.text("counterparty")).isEqualTo(ana.alias());
        assertThat(second.text("balanceAfter")).isEqualTo("0.00");
        assertProblem(third, 422, "refund-exceeds-transfer");
        assertThat(balance(ana)).isEqualTo("100.00");
        assertThat(balance(bruno)).isEqualTo("0.00");
    }

    @Test
    void both_histories_show_the_refund_linked_to_the_untouched_transfer() {
        refund(bruno, pizza, "20.00", key());

        var history = api.as(ana)
                .get("/api/wallets/" + ana.wallet() + "/movements")
                .json()
                .get("items");

        assertThat(history.get(0).get("kind").asString()).isEqualTo("REFUND");
        assertThat(history.get(0).get("amount").asString()).isEqualTo("20.00");
        assertThat(history.get(0).get("refundOf").asString()).isEqualTo(pizza);
        assertThat(history.get(0).get("description").asString()).isEqualTo("Wrong order");
        assertThat(history.get(1).get("kind").asString()).isEqualTo("TRANSFER");
        assertThat(history.get(1).get("amount").asString()).as("the original").isEqualTo("-50.00");
        assertThat(history.get(1).get("refundOf").isNull()).isTrue();
    }

    @Test
    void a_retry_with_the_same_key_refunds_once() {
        var key = key();

        var first = refund(bruno, pizza, "10.00", key);
        var retry = refund(bruno, pizza, "10.00", key);

        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.header("Idempotent-Replayed")).isEqualTo("true");
        assertThat(retry.text("transactionId")).isEqualTo(first.text("transactionId"));
        assertThat(balance(bruno)).isEqualTo("40.00");
    }

    @Test
    void only_the_recipient_of_a_transfer_can_refund_it() {
        var carla = api.signUp("Carla Ruiz");
        var topUp = api.as(ana)
                .get("/api/wallets/" + ana.wallet() + "/movements")
                .json()
                .get("items")
                .get(1)
                .get("transactionId")
                .asString();

        assertProblem(refund(ana, pizza, "1.00", key()), 422, "not-refundable");
        assertProblem(refund(ana, topUp, "1.00", key()), 422, "not-refundable");
        assertProblem(refund(carla, pizza, "1.00", key()), 404, "not-found");
        assertProblem(refund(bruno, UUID.randomUUID().toString(), "1.00", key()), 404, "not-found");
        assertProblem(
                api.as(bruno)
                        .post(
                                "/api/wallets/" + ana.wallet() + "/refunds",
                                Map.of("transfer", pizza, "amount", "1.00"),
                                key()),
                404,
                "not-found");
        assertProblem(
                api.as(bruno)
                        .post(
                                "/api/wallets/" + bruno.wallet() + "/refunds",
                                Map.of("transfer", pizza, "amount", "1.00"),
                                Optional.empty()),
                400,
                "invalid-idempotency-key");
        assertThat(balance(bruno)).as("nothing moved").isEqualTo("50.00");
    }

    @Test
    void the_recipient_needs_the_money_to_refund_it() {
        api.as(bruno)
                .post(
                        "/api/wallets/" + bruno.wallet() + "/transfers",
                        Map.of("to", ana.alias(), "amount", "45.00"),
                        key());

        assertProblem(refund(bruno, pizza, "10.00", key()), 422, "insufficient-funds");
    }
}
