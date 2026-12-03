package dev.abacus.api;

import static dev.abacus.api.Api.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * US-10 through real HTTP. Other test classes write raw rows on purpose (LedgerSchemaIT), so
 * these tests only make claims about the accounts they create.
 */
@IntegrationTest
class ReconciliationApiIT {

    private static final String PASSWORD = "correct horse battery";

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    @Autowired
    JdbcClient jdbc;

    private Api api;
    private Api.User ana;

    @BeforeEach
    void a_wallet_with_history() {
        api = new Api(port, json);
        ana = api.signUp("Ana Gomez");
        var bruno = api.signUp("Bruno Diaz");
        api.as(ana).post("/api/wallets/" + ana.wallet() + "/top-ups", Map.of("amount", "100.00"), key());
        api.as(ana)
                .post(
                        "/api/wallets/" + ana.wallet() + "/transfers",
                        Map.of("to", bruno.alias(), "amount", "40.00"),
                        key());
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    /** The configured operator, signed up once per test context and signed in afterwards. */
    private Api operator() {
        var body = Map.of("name", "Operations", "email", IntegrationTest.OPERATOR, "password", PASSWORD);
        var signUp = api.post("/api/auth/sign-up", body, Optional.empty());
        var session = signUp.status() == 201
                ? signUp
                : api.post(
                        "/api/auth/sign-in",
                        Map.of("email", IntegrationTest.OPERATOR, "password", PASSWORD),
                        Optional.empty());
        return api.as(session.text("accessToken"));
    }

    /** The account a discrepancy is about; empty for a currency-wide one. */
    private static String account(JsonNode discrepancy) {
        var account = discrepancy.get("account");
        return account.isNull() ? "" : account.asString();
    }

    private static boolean mentions(JsonNode report, String account) {
        for (var discrepancy : report.get("discrepancies")) {
            if (account.equals(account(discrepancy))) {
                return true;
            }
        }
        return false;
    }

    @Test
    void an_operator_gets_a_report_with_the_time_it_ran() {
        var response = operator().get("/api/operator/reconciliation");

        assertThat(response.status()).isEqualTo(200);
        var report = response.json();
        assertThat(Instant.parse(report.get("ranAt").asString()))
                .isBetween(
                        Instant.now().minus(Duration.ofMinutes(1)),
                        Instant.now().plus(Duration.ofMinutes(1)));
        assertThat(report.get("accountsChecked").asInt()).isGreaterThanOrEqualTo(3);
        assertThat(report.get("discrepancies").isArray()).isTrue();
        assertThat(mentions(report, ana.wallet())).as("Ana's books add up").isFalse();
    }

    @Test
    void a_balance_changed_behind_the_ledgers_back_is_found() {
        jdbc.sql("UPDATE accounts SET balance = balance + 1 WHERE id = ?::uuid")
                .param(ana.wallet())
                .update();
        try {
            var report = operator().get("/api/operator/reconciliation").json();

            assertThat(report.get("balanced").asBoolean()).isFalse();
            assertThat(report.get("discrepancies"))
                    .filteredOn(d -> ana.wallet().equals(account(d)))
                    .extracting(d -> d.get("code").asString())
                    .containsExactly("balance-mismatch", "last-entry-mismatch");
        } finally {
            jdbc.sql("UPDATE accounts SET balance = balance - 1 WHERE id = ?::uuid")
                    .param(ana.wallet())
                    .update();
        }
    }

    @Test
    void account_holders_are_forbidden_and_anonymous_callers_unauthenticated() {
        assertProblem(api.as(ana).get("/api/operator/reconciliation"), 403, "forbidden");
        assertProblem(api.get("/api/operator/reconciliation"), 401, "unauthenticated");
    }
}
