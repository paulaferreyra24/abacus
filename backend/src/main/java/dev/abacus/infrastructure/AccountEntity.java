package dev.abacus.infrastructure;

import dev.abacus.domain.Account;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.AccountType;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code accounts}. Mapped to and from the domain {@link Account}; never leaves this layer. */
@Entity
@Table(name = "accounts")
class AccountEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    @Column(nullable = false)
    private String currency;

    @Column(nullable = false)
    private long balance;

    private String alias;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AccountEntity() {}

    AccountEntity(Account account, String alias, Instant createdAt) {
        this.id = account.id().value();
        this.type = account.type();
        this.currency = account.currency().code();
        this.balance = account.balance().minorUnits();
        this.alias = alias;
        this.createdAt = createdAt;
    }

    Account toDomain() {
        return new Account(new AccountId(id), type, Money.of(balance, Currency.valueOf(currency)));
    }

    void setBalance(Money balance) {
        if (!balance.currency().code().equals(currency)) {
            throw new IllegalArgumentException("Balance in " + balance.currency() + " for a " + currency + " account");
        }
        this.balance = balance.minorUnits();
    }
}
