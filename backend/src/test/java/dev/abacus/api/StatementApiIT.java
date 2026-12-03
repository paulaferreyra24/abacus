package dev.abacus.api;

import static dev.abacus.api.Api.assertProblem;
import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.IntegrationTest;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import dev.abacus.domain.Statement;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

/** US-08 through real HTTP: the CSV a person downloads and opens in a spreadsheet. */
@IntegrationTest
class StatementApiIT {

    /** A description that would run as a formula if a spreadsheet trusted it. */
    private static final String SNEAKY = "=HYPERLINK(\"http://evil.example\", \"click\")";

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    private Api api;
    private Api.User ana;
    private Api.User bruno;
    private String thisMonth;

    @BeforeEach
    void some_movements() {
        api = new Api(port, json);
        ana = api.signUp("Ana Gomez");
        bruno = api.signUp("Bruno Diaz");
        thisMonth = YearMonth.from(Instant.now().atZone(Statement.ZONE)).toString();
        var asAna = api.as(ana);
        asAna.post("/api/wallets/" + ana.wallet() + "/top-ups", Map.of("amount", "100.00"), key());
        asAna.post(
                "/api/wallets/" + ana.wallet() + "/transfers",
                Map.of("to", bruno.alias(), "amount", "20.50", "description", SNEAKY),
                key());
        api.as(bruno)
                .post(
                        "/api/wallets/" + bruno.wallet() + "/transfers",
                        Map.of("to", ana.alias(), "amount", "5.00", "description", "Change, thanks"),
                        key());
    }

    private static String key() {
        return UUID.randomUUID().toString();
    }

    private Api.Response statement(Api.User as, String wallet, String month) {
        return api.as(as).get("/api/wallets/" + wallet + "/statements/" + month);
    }

    @Test
    void the_csv_has_the_opening_balance_every_movement_and_the_closing_balance() {
        var response = statement(ana, ana.wallet(), thisMonth);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.header("Content-Type")).startsWith("text/csv");
        assertThat(response.header("Content-Disposition"))
                .isEqualTo("attachment; filename=\"abacus-statement-" + thisMonth + ".csv\"");
        var rows = parse(response.body());
        assertThat(rows.getFirst())
                .containsExactly(
                        "date", "kind", "counterparty", "description", "amount", "balance_after", "transaction_id");
        assertThat(rows)
                .extracting(row -> row.get(1))
                .containsExactly("kind", "OPENING_BALANCE", "TOP_UP", "TRANSFER", "TRANSFER", "CLOSING_BALANCE");
        assertThat(rows.get(1).get(5)).isEqualTo("0.00");
        assertThat(rows.get(3)).containsSubsequence(bruno.alias(), "'" + SNEAKY, "-20.50", "79.50");
        assertThat(rows.get(4)).containsSubsequence(bruno.alias(), "Change, thanks", "5.00", "84.50");
        assertThat(rows.getLast().get(5)).isEqualTo("84.50");
        assertThat(rows.get(2).getFirst()).as("Buenos Aires time").endsWith("-03:00");
    }

    @Test
    void opening_plus_movements_is_the_closing_balance() {
        var rows = parse(statement(ana, ana.wallet(), thisMonth).body());

        var opening = ars(rows.get(1).get(5));
        var movements = rows.subList(2, rows.size() - 1).stream()
                .map(row -> ars(row.get(4)))
                .reduce(Money.zero(Currency.ARS), Money::plus);
        var closing = ars(rows.getLast().get(5));

        assertThat(opening.plus(movements)).isEqualTo(closing);
    }

    @Test
    void a_text_cell_cannot_break_out_of_its_quotes() {
        var body = statement(ana, ana.wallet(), thisMonth).body();

        assertThat(body).contains("\"'=HYPERLINK(\"\"http://evil.example\"\", \"\"click\"\")\"");
        assertThat(body).contains("\"Change, thanks\"");
    }

    @Test
    void refuses_future_and_malformed_months_and_other_peoples_wallets() {
        var next = YearMonth.parse(thisMonth).plusMonths(1).toString();

        assertProblem(statement(ana, ana.wallet(), next), 400, "invalid-period");
        assertProblem(statement(ana, ana.wallet(), "2026-13"), 400, "invalid-period");
        assertProblem(statement(bruno, ana.wallet(), thisMonth), 404, "not-found");
        assertProblem(api.get("/api/wallets/" + ana.wallet() + "/statements/" + thisMonth), 401, "unauthenticated");
    }

    private static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    /** A strict RFC 4180 reader, so the test does not trust the code it checks. */
    private static List<List<String>> parse(String csv) {
        var rows = new ArrayList<List<String>>();
        var row = new ArrayList<String>();
        var cell = new StringBuilder();
        var quoted = false;
        for (int i = 0; i < csv.length(); i++) {
            var c = csv.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(List.copyOf(row));
                row.clear();
                i++;
            } else {
                cell.append(c);
            }
        }
        assertThat(cell).as("the file ends with CRLF").isEmpty();
        return rows;
    }
}
