package dev.abacus.application;

import dev.abacus.domain.DisplayName;
import dev.abacus.domain.Email;
import dev.abacus.domain.PasswordPolicy;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-01 and US-02: a new user, their wallet and a first access token, in one transaction. */
@Service
public class SignUp {

    private final Users users;
    private final OpenWallet openWallet;
    private final PasswordHasher hasher;
    private final TokenIssuer tokens;
    private final Operators operators;
    private final IdGenerator ids;
    private final Clock clock;

    public SignUp(
            Users users,
            OpenWallet openWallet,
            PasswordHasher hasher,
            TokenIssuer tokens,
            Operators operators,
            IdGenerator ids,
            Clock clock) {
        this.operators = operators;
        this.users = users;
        this.openWallet = openWallet;
        this.hasher = hasher;
        this.tokens = tokens;
        this.ids = ids;
        this.clock = clock;
    }

    @Transactional
    public Session signUp(String name, String email, String password) {
        var displayName = new DisplayName(name);
        var address = new Email(email);
        PasswordPolicy.check(password);
        if (users.emailExists(address)) {
            throw new EmailTakenException();
        }
        var wallet = openWallet.open();
        var user = new UserRecord(ids.newUserId(), address, displayName, hasher.hash(password), wallet.id());
        var now = clock.instant();
        users.create(user, now);
        return new Session(user, wallet, tokens.issue(user.id(), wallet.id(), operators.isOperator(address), now));
    }
}
