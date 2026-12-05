package dev.abacus.application;

import dev.abacus.domain.Account;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.AccountType;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Email;
import dev.abacus.domain.Entry;
import dev.abacus.domain.LedgerTransaction;
import dev.abacus.domain.Money;
import dev.abacus.domain.Posting;
import dev.abacus.domain.Reconciliation;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** An in-memory stand-in for PostgreSQL, implementing every port, for fast use case tests. */
class InMemoryStore
        implements Accounts, LedgerWriter, IdempotencyKeys, Movements, Journal, LedgerAudit, Users, SignInAttempts {

    static final AccountId FUNDING = new AccountId(new UUID(0, 1));

    final Map<AccountId, Account> accounts = new HashMap<>();
    final Map<AccountId, Alias> aliases = new HashMap<>();
    final List<LedgerTransaction> journal = new ArrayList<>();
    final Map<String, StoredKey> keys = new HashMap<>();
    final List<List<AccountId>> lockCalls = new ArrayList<>();
    final Map<UserId, UserRecord> users = new LinkedHashMap<>();
    private final Map<UserId, Instant> usersCreatedAt = new HashMap<>();
    final List<Attempt> attempts = new ArrayList<>();

    record Attempt(Email email, boolean succeeded, Instant at) {}

    private final List<Line> lines = new ArrayList<>();

    private record Line(long id, AccountId account, LedgerTransaction transaction, Entry entry, Money balanceAfter) {}

    InMemoryStore() {
        accounts.put(FUNDING, Account.open(FUNDING, AccountType.SYSTEM, Currency.ARS));
    }

    @Override
    public void create(Account account, Alias alias, Instant createdAt) {
        accounts.put(account.id(), account);
        aliases.put(account.id(), alias);
    }

    @Override
    public boolean aliasExists(Alias alias) {
        return aliases.containsValue(alias);
    }

    @Override
    public void changeAlias(AccountId id, Alias alias) {
        if (aliasExists(alias)) {
            throw new AliasTakenException();
        }
        aliases.put(id, alias);
    }

    @Override
    public Optional<AccountId> findIdByAlias(Alias alias) {
        return aliases.entrySet().stream()
                .filter(e -> e.getValue().equals(alias))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    @Override
    public Optional<Wallet> findWallet(AccountId id) {
        return Optional.ofNullable(aliases.get(id))
                .map(alias -> new Wallet(id, alias, accounts.get(id).balance()));
    }

    @Override
    public AccountId fundingAccount(Currency currency) {
        return FUNDING;
    }

    @Override
    public Map<AccountId, Account> lock(Collection<AccountId> ids) {
        var ordered = ids.stream().distinct().sorted().toList();
        lockCalls.add(ordered);
        var locked = new LinkedHashMap<AccountId, Account>();
        ordered.forEach(id -> Optional.ofNullable(accounts.get(id)).ifPresent(a -> locked.put(id, a)));
        return locked;
    }

    @Override
    public void record(Posting posting) {
        var tx = posting.transaction();
        journal.add(tx);
        for (var entry : tx.entries()) {
            var after = posting.account(entry.account());
            accounts.put(after.id(), after);
            lines.add(new Line(lines.size() + 1, entry.account(), tx, entry, after.balance()));
        }
    }

    @Override
    public Optional<StoredKey> find(AccountId owner, IdempotencyKey key) {
        return Optional.ofNullable(keys.get(owner + "/" + key.value()));
    }

    @Override
    public void save(AccountId owner, IdempotencyKey key, String requestHash, TransactionId transaction, Instant at) {
        if (keys.putIfAbsent(owner + "/" + key.value(), new StoredKey(requestHash, transaction)) != null) {
            throw new IllegalStateException("duplicate key: the primary key would reject this");
        }
    }

    @Override
    public MovementPage list(AccountId account, MovementQuery query) {
        var items = lines.stream()
                .filter(l -> l.account().equals(account))
                .filter(l -> query.before().map(b -> l.id() < b).orElse(true))
                .filter(l -> query.from()
                        .map(f -> !l.transaction().postedAt().isBefore(f))
                        .orElse(true))
                .filter(l -> query.to()
                        .map(t -> l.transaction().postedAt().isBefore(t))
                        .orElse(true))
                .sorted(Comparator.comparingLong(Line::id).reversed())
                .limit(query.limit() + 1L)
                .map(this::movement)
                .toList();
        if (items.size() > query.limit()) {
            var page = items.subList(0, query.limit());
            return new MovementPage(page, Optional.of(page.getLast().cursor()));
        }
        return new MovementPage(items, Optional.empty());
    }

    @Override
    public Optional<Movement> find(AccountId account, TransactionId transaction) {
        return lines.stream()
                .filter(l -> l.account().equals(account) && l.transaction().id().equals(transaction))
                .findFirst()
                .map(this::movement);
    }

    @Override
    public List<Movement> between(AccountId account, Instant from, Instant to) {
        return lines.stream()
                .filter(l -> l.account().equals(account))
                .filter(l -> !l.transaction().postedAt().isBefore(from)
                        && l.transaction().postedAt().isBefore(to))
                .sorted(Comparator.comparingLong(Line::id))
                .map(this::movement)
                .toList();
    }

    @Override
    public Optional<Money> balanceBefore(AccountId account, Instant instant) {
        return lines.stream()
                .filter(l -> l.account().equals(account))
                .filter(l -> l.transaction().postedAt().isBefore(instant))
                .max(Comparator.comparingLong(Line::id))
                .map(Line::balanceAfter);
    }

    @Override
    public Optional<LedgerTransaction> find(TransactionId id) {
        return journal.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    @Override
    public Money refunded(TransactionId transfer, Currency currency) {
        return journal.stream()
                .filter(t -> t.refundOf().equals(Optional.of(transfer)))
                .flatMap(t -> t.entries().stream())
                .map(Entry::amount)
                .filter(Money::isPositive)
                .reduce(Money.zero(currency), Money::plus);
    }

    @Override
    public List<Money> totalsPerCurrency() {
        var totals = new LinkedHashMap<Currency, Money>();
        lines.forEach(l -> totals.merge(l.entry().amount().currency(), l.entry().amount(), Money::plus));
        return List.copyOf(totals.values());
    }

    @Override
    public List<Reconciliation.AccountFacts> accounts() {
        return accounts.values().stream()
                .map(account -> {
                    var own = lines.stream()
                            .filter(l -> l.account().equals(account.id()))
                            .toList();
                    var sum = own.stream()
                            .map(l -> l.entry().amount())
                            .reduce(Money.zero(account.currency()), Money::plus);
                    var last =
                            own.stream().max(Comparator.comparingLong(Line::id)).map(Line::balanceAfter);
                    return new Reconciliation.AccountFacts(account.id(), account.balance(), sum, last);
                })
                .toList();
    }

    private Movement movement(Line line) {
        var other = line.transaction().entries().stream()
                .filter(e -> !e.account().equals(line.account()))
                .findFirst()
                .map(e -> aliases.get(e.account()));
        return new Movement(
                line.transaction().id(),
                line.transaction().kind(),
                line.entry().amount(),
                line.balanceAfter(),
                other,
                line.transaction().description(),
                line.transaction().postedAt(),
                line.id(),
                line.transaction().refundOf());
    }

    @Override
    public boolean emailExists(Email email) {
        return findByEmail(email).isPresent();
    }

    @Override
    public void create(UserRecord user, Instant createdAt) {
        if (emailExists(user.email())) {
            throw new EmailTakenException();
        }
        users.put(user.id(), user);
        usersCreatedAt.put(user.id(), createdAt);
    }

    @Override
    public long countCreatedSince(String emailDomain, Instant since) {
        return users.values().stream()
                .filter(u -> u.email().value().endsWith("@" + emailDomain))
                .filter(u -> !usersCreatedAt.get(u.id()).isBefore(since))
                .count();
    }

    @Override
    public Optional<UserRecord> findByEmail(Email email) {
        return users.values().stream().filter(u -> u.email().equals(email)).findFirst();
    }

    @Override
    public Optional<UserRecord> findById(UserId id) {
        return Optional.ofNullable(users.get(id));
    }

    @Override
    public Optional<Recipient> findRecipient(Alias alias) {
        return findIdByAlias(alias)
                .flatMap(wallet -> users.values().stream()
                        .filter(u -> u.wallet().equals(wallet))
                        .findFirst()
                        .map(u -> new Recipient(alias, u.name())));
    }

    @Override
    public List<Instant> failuresSinceLastSuccess(Email email) {
        var failures = new ArrayList<Instant>();
        for (var attempt : attempts) {
            if (!attempt.email().equals(email)) {
                continue;
            }
            if (attempt.succeeded()) {
                failures.clear();
            } else {
                failures.add(attempt.at());
            }
        }
        return failures;
    }

    @Override
    public void record(Email email, boolean succeeded, Instant at) {
        attempts.add(new Attempt(email, succeeded, at));
    }
}
