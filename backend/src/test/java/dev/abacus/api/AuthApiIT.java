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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import tools.jackson.databind.json.JsonMapper;

/** US-01 and US-02 through real HTTP: tokens, ownership, throttling and aliases. */
@IntegrationTest
class AuthApiIT {

    private static final String PASSWORD = "correct horse battery";

    @LocalServerPort
    int port;

    @Autowired
    JsonMapper json;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    JdbcClient jdbc;

    private Api api;

    @BeforeEach
    void client() {
        api = new Api(port, json);
    }

    private Api.Response signIn(String email, String password) {
        return api.post("/api/auth/sign-in", Map.of("email", email, "password", password), Optional.empty());
    }

    @Nested
    class SigningUpAndIn {

        @Test
        void the_demo_does_not_exist_unless_turned_on() {
            assertThat(api.post("/api/demo", Map.of(), Optional.empty()).status())
                    .isEqualTo(404);
        }

        @Test
        void sign_up_creates_an_empty_wallet_and_returns_a_working_token() {
            var email = "paula." + UUID.randomUUID() + "@example.com";

            var response = api.post(
                    "/api/auth/sign-up",
                    Map.of("name", "Paula Ferreyra", "email", email, "password", PASSWORD),
                    Optional.empty());

            assertThat(response.status()).isEqualTo(201);
            assertThat(response.text("tokenType")).isEqualTo("Bearer");
            assertThat(response.text("wallet", "balance")).isEqualTo("0.00");
            assertThat(response.text("wallet", "alias")).matches("[a-z]+\\.[a-z]+\\.[a-z]+");
            var me = api.as(response.text("accessToken")).get("/api/me");
            assertThat(me.status()).isEqualTo(200);
            assertThat(me.text("user", "email")).isEqualTo(email);
            assertThat(me.text("user", "name")).isEqualTo("Paula Ferreyra");
        }

        @Test
        void the_password_is_stored_as_an_argon2id_hash() {
            var user = api.signUp("Paula Ferreyra");

            var hash = jdbc.sql("SELECT password_hash FROM users WHERE id = ?::uuid")
                    .param(user.id())
                    .query(String.class)
                    .single();

            assertThat(hash).startsWith("$argon2id$").doesNotContain(PASSWORD);
        }

        @Test
        void sign_up_refuses_a_taken_email_and_weak_input() {
            var user = api.signUp("Paula Ferreyra");

            assertProblem(
                    api.post(
                            "/api/auth/sign-up",
                            Map.of("name", "Other", "email", user.email().toUpperCase(), "password", PASSWORD),
                            Optional.empty()),
                    409,
                    "email-taken");
            assertProblem(
                    api.post(
                            "/api/auth/sign-up",
                            Map.of("name", "Paula", "email", "new." + user.email(), "password", "short"),
                            Optional.empty()),
                    400,
                    "weak-password");
            assertProblem(
                    api.post(
                            "/api/auth/sign-up",
                            Map.of("name", "Paula", "email", "nope", "password", PASSWORD),
                            Optional.empty()),
                    400,
                    "invalid-email");
        }

        @Test
        void sign_in_returns_a_token_for_the_same_wallet() {
            var user = api.signUp("Paula Ferreyra");

            var response = signIn(user.email(), PASSWORD);

            assertThat(response.status()).isEqualTo(200);
            assertThat(response.text("wallet", "id")).isEqualTo(user.wallet());
            assertThat(api.as(response.text("accessToken"))
                            .get("/api/wallets/" + user.wallet())
                            .status())
                    .isEqualTo(200);
        }

        @Test
        void a_wrong_password_and_an_unknown_email_get_the_same_answer() {
            var user = api.signUp("Paula Ferreyra");

            var wrongPassword = signIn(user.email(), "not my password");
            var unknownEmail = signIn("nobody." + UUID.randomUUID() + "@example.com", PASSWORD);

            assertProblem(wrongPassword, 401, "invalid-credentials");
            assertProblem(unknownEmail, 401, "invalid-credentials");
            assertThat(unknownEmail.text("detail")).isEqualTo(wrongPassword.text("detail"));
        }

        @Test
        void five_failures_lock_the_email_with_retry_after() {
            var user = api.signUp("Paula Ferreyra");
            for (int i = 0; i < 5; i++) {
                assertProblem(signIn(user.email(), "not my password"), 401, "invalid-credentials");
            }

            var locked = signIn(user.email(), PASSWORD);

            assertProblem(locked, 429, "sign-in-locked");
            assertThat(Long.parseLong(locked.header("Retry-After"))).isBetween(1L, 15 * 60L);
        }
    }

    @Nested
    class Tokens {

        private String token(String subject, String wallet, Instant issuedAt, Duration ttl, String issuer) {
            var claims = JwtClaimsSet.builder()
                    .issuer(issuer)
                    .subject(subject)
                    .claim("wallet", wallet)
                    .issuedAt(issuedAt)
                    .expiresAt(issuedAt.plus(ttl))
                    .build();
            return jwtEncoder
                    .encode(JwtEncoderParameters.from(
                            JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                    .getTokenValue();
        }

        @Test
        void every_money_endpoint_needs_a_token() {
            var user = api.signUp("Paula Ferreyra");
            var wallet = "/api/wallets/" + user.wallet();

            for (var response : new Api.Response[] {
                api.get(wallet),
                api.get(wallet + "/movements"),
                api.post(wallet + "/top-ups", Map.of("amount", "1.00"), "k"),
                api.post(wallet + "/transfers", Map.of("to", "some.alias", "amount", "1.00"), "k"),
                api.patch(wallet + "/alias", Map.of("alias", "new.alias")),
                api.get("/api/me"),
                api.get("/api/recipients/" + user.alias())
            }) {
                assertProblem(response, 401, "unauthenticated");
                assertThat(response.header("WWW-Authenticate")).startsWith("Bearer");
            }
        }

        @Test
        void a_tampered_token_is_rejected() {
            var user = api.signUp("Paula Ferreyra");
            var parts = user.token().split("\\.");
            var forged = parts[0] + "." + parts[1] + "." + new StringBuilder(parts[2]).reverse();

            assertProblem(api.as(forged).get("/api/wallets/" + user.wallet()), 401, "unauthenticated");
        }

        @Test
        void an_expired_token_is_rejected() {
            var user = api.signUp("Paula Ferreyra");
            var expired = token(
                    user.id(), user.wallet(), Instant.now().minus(Duration.ofHours(3)), Duration.ofHours(1), "abacus");

            assertProblem(api.as(expired).get("/api/wallets/" + user.wallet()), 401, "unauthenticated");
        }

        @Test
        void a_token_from_another_issuer_is_rejected() {
            var user = api.signUp("Paula Ferreyra");
            var foreign = token(user.id(), user.wallet(), Instant.now(), Duration.ofHours(1), "someone-else");

            assertProblem(api.as(foreign).get("/api/wallets/" + user.wallet()), 401, "unauthenticated");
        }
    }

    @Nested
    class Ownership {

        @Test
        void another_users_wallet_looks_like_it_does_not_exist() {
            var ana = api.signUp("Ana Gomez");
            var bruno = api.signUp("Bruno Diaz");
            api.as(ana).post("/api/wallets/" + ana.wallet() + "/top-ups", Map.of("amount", "100.00"), "seed");
            var anaWallet = "/api/wallets/" + ana.wallet();
            var asBruno = api.as(bruno);

            assertProblem(asBruno.get(anaWallet), 404, "not-found");
            assertProblem(asBruno.get(anaWallet + "/movements"), 404, "not-found");
            assertProblem(asBruno.post(anaWallet + "/top-ups", Map.of("amount", "1.00"), "k1"), 404, "not-found");
            assertProblem(
                    asBruno.post(anaWallet + "/transfers", Map.of("to", bruno.alias(), "amount", "50.00"), "k2"),
                    404,
                    "not-found");
            assertProblem(asBruno.patch(anaWallet + "/alias", Map.of("alias", "stolen.alias")), 404, "not-found");
            assertProblem(asBruno.get("/api/wallets/" + UUID.randomUUID()), 404, "not-found");
            assertThat(api.as(ana).get(anaWallet).text("balance")).isEqualTo("100.00");
        }
    }

    @Nested
    class Aliases {

        @Test
        void can_be_changed_to_a_free_one_and_are_then_used_for_transfers() {
            var ana = api.signUp("Ana Gomez");
            var bruno = api.signUp("Bruno Diaz");
            var wanted = "bruno." + UUID.randomUUID().toString().substring(0, 8);

            var changed = api.as(bruno).patch("/api/wallets/" + bruno.wallet() + "/alias", Map.of("alias", wanted));
            api.as(ana).post("/api/wallets/" + ana.wallet() + "/top-ups", Map.of("amount", "10.00"), "seed");
            var sent = api.as(ana)
                    .post(
                            "/api/wallets/" + ana.wallet() + "/transfers",
                            Map.of("to", wanted, "amount", "5.00"),
                            "send-1");

            assertThat(changed.status()).isEqualTo(200);
            assertThat(changed.text("alias")).isEqualTo(wanted);
            assertThat(sent.status()).isEqualTo(201);
            assertThat(sent.text("counterparty")).isEqualTo(wanted);
        }

        @Test
        void a_taken_alias_is_refused() {
            var ana = api.signUp("Ana Gomez");
            var bruno = api.signUp("Bruno Diaz");

            assertProblem(
                    api.as(bruno).patch("/api/wallets/" + bruno.wallet() + "/alias", Map.of("alias", ana.alias())),
                    409,
                    "alias-taken");
        }

        @Test
        void the_owner_name_can_be_checked_before_sending() {
            var ana = api.signUp("Ana Gomez");
            var bruno = api.signUp("Bruno Diaz");

            var recipient = api.as(ana).get("/api/recipients/" + bruno.alias());

            assertThat(recipient.status()).isEqualTo(200);
            assertThat(recipient.text("name")).isEqualTo("Bruno Diaz");
            assertProblem(api.as(ana).get("/api/recipients/nobody.here.yet"), 404, "not-found");
        }
    }
}
