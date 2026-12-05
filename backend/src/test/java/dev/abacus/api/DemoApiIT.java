package dev.abacus.api;

import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.IntegrationTest;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** US-12 through real HTTP, with the demo turned on. */
@IntegrationTest
@TestPropertySource(properties = "abacus.demo.enabled=true")
class DemoApiIT {

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    private Api api;

    @BeforeEach
    void client() {
        api = new Api(port, json);
    }

    private Api.Response start() {
        return api.post("/api/demo", Map.of(), Optional.empty());
    }

    private static java.util.List<JsonNode> items(Api.Response response) {
        var items = new ArrayList<JsonNode>();
        response.json().get("items").forEach(items::add);
        return items;
    }

    @Test
    void opens_a_wallet_with_history_that_works_like_any_other() {
        var demo = start();
        assertThat(demo.status()).isEqualTo(201);
        assertThat(demo.text("wallet", "balance")).isEqualTo("5985.60");
        var visitor = api.as(demo.text("accessToken"));
        var wallet = demo.text("wallet", "id");

        var history = items(visitor.get("/api/wallets/" + wallet + "/movements"));
        assertThat(history).hasSize(5);
        assertThat(history)
                .extracting(m -> m.get("description").asString())
                .contains("Rent, my half", "Concert tickets", "Taxi home", "Two flat whites");

        // The visitor can refund what they received and pay the people in their history.
        var taxi = history.stream()
                .filter(m -> m.get("description").asString().equals("Taxi home"))
                .findFirst()
                .orElseThrow();
        var refund = visitor.post(
                "/api/wallets/" + wallet + "/refunds",
                Map.of("transfer", taxi.get("transactionId").asString(), "amount", "75.00"),
                "refund-1");
        assertThat(refund.status()).isEqualTo(201);
        var send = visitor.post(
                "/api/wallets/" + wallet + "/transfers",
                Map.of("to", taxi.get("counterparty").asString(), "amount", "10.00", "description", "Thanks"),
                "send-1");
        assertThat(send.status()).isEqualTo(201);
    }

    @Test
    void gives_each_visitor_their_own_wallet() {
        var first = start();
        var second = start();

        assertThat(second.text("wallet", "id")).isNotEqualTo(first.text("wallet", "id"));
        var other = api.as(second.text("accessToken")).get("/api/wallets/" + first.text("wallet", "id"));
        assertThat(other.status()).isEqualTo(404);
    }
}
