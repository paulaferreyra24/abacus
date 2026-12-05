package dev.abacus.application;

import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Email;
import dev.abacus.domain.Money;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-12: a wallet of one's own, with some history, to try Abacus without an account.
 *
 * <p>Every demo wallet belongs to its visitor alone, so no one can spoil the demo for others,
 * and its history is made with the same top-ups and transfers as any other: the books stay
 * balanced. Demo users have an unguessable password nobody knows; when the token expires the
 * visitor starts a new demo. The ledger cannot be deleted from, so a cap per hour bounds how
 * many demo wallets anyone can make.
 */
@Service
public class TryDemo {

    /** Reserved for documentation (RFC 2606): no real mailbox ends this way. */
    static final String EMAIL_DOMAIN = "demo.abacus.invalid";

    private record Contact(String handle, String name) {
        Email email() {
            return new Email(handle + "@" + EMAIL_DOMAIN);
        }
    }

    private static final Contact LUCIA = new Contact("lucia", "Lucía Fernández");
    private static final Contact MARTIN = new Contact("martin", "Martín Díaz");
    private static final Contact CAFE = new Contact("cafe", "Café Aroma");

    private final SignUp signUp;
    private final MoveMoney moveMoney;
    private final Users users;
    private final Accounts accounts;
    private final Clock clock;
    private final int perHour;
    private final SecureRandom random = new SecureRandom();

    public TryDemo(
            SignUp signUp,
            MoveMoney moveMoney,
            Users users,
            Accounts accounts,
            Clock clock,
            @Value("${abacus.demo.per-hour:60}") int perHour) {
        this.signUp = signUp;
        this.moveMoney = moveMoney;
        this.users = users;
        this.accounts = accounts;
        this.clock = clock;
        this.perHour = perHour;
    }

    @Transactional
    public Session start() {
        var since = clock.instant().minus(Duration.ofHours(1));
        if (users.countCreatedSince(EMAIL_DOMAIN, since) >= perHour) {
            throw new DemoBusyException();
        }
        var visitor = signUp.signUp("Demo visitor", "visitor-" + secret(8) + "@" + EMAIL_DOMAIN, secret(32));
        var me = new Caller(visitor.user().id(), visitor.wallet().id());
        var lucia = contact(LUCIA);
        var martin = contact(MARTIN);
        var cafe = contact(CAFE);

        topUp(me, "5000.00");
        topUp(lucia, "1250.00");
        send(lucia, visitor.wallet().alias(), "1250.00", "Rent, my half");
        send(me, aliasOf(martin), "320.50", "Concert tickets");
        send(martin, visitor.wallet().alias(), "75.00", "Taxi home");
        send(me, aliasOf(cafe), "18.90", "Two flat whites");

        var wallet = accounts.findWallet(visitor.wallet().id()).orElseThrow();
        return new Session(visitor.user(), wallet, visitor.token());
    }

    /** The demo's other people, made the first time a demo needs them. */
    private Caller contact(Contact contact) {
        var user = users.findByEmail(contact.email())
                .orElseGet(() -> signUp.signUp(contact.name(), contact.email().value(), secret(32))
                        .user());
        return new Caller(user.id(), user.wallet());
    }

    private Alias aliasOf(Caller caller) {
        return accounts.findWallet(caller.wallet()).orElseThrow().alias();
    }

    private void topUp(Caller caller, String amount) {
        moveMoney.topUp(caller, caller.wallet(), Money.parse(amount, Currency.ARS), newKey());
    }

    private void send(Caller from, Alias to, String amount, String description) {
        moveMoney.send(from, from.wallet(), to, Money.parse(amount, Currency.ARS), description, newKey());
    }

    private static IdempotencyKey newKey() {
        return new IdempotencyKey("demo-" + UUID.randomUUID());
    }

    private String secret(int bytes) {
        var value = new byte[bytes];
        random.nextBytes(value);
        return HexFormat.of().formatHex(value);
    }
}
