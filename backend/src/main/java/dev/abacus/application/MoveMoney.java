package dev.abacus.application;

import dev.abacus.domain.Account;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.AccountType;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Ledger;
import dev.abacus.domain.Money;
import dev.abacus.domain.Posting;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-03 to US-06: top-ups and transfers, exactly once and safe under concurrency.
 *
 * <p>Every movement follows the same steps inside one database transaction: look up the
 * idempotency key, lock the accounts in id order, look the key up again under the lock, let the
 * domain decide, then write the posting and the key together (ADR-0004, ADR-0005).
 */
@Service
public class MoveMoney {

    private final Accounts accounts;
    private final LedgerWriter ledger;
    private final IdempotencyKeys keys;
    private final Movements movements;
    private final IdGenerator ids;
    private final Clock clock;

    public MoveMoney(
            Accounts accounts,
            LedgerWriter ledger,
            IdempotencyKeys keys,
            Movements movements,
            IdGenerator ids,
            Clock clock) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.keys = keys;
        this.movements = movements;
        this.ids = ids;
        this.clock = clock;
    }

    /** Adds money to a wallet from external funding. */
    @Transactional
    public MovementResult topUp(Caller caller, AccountId wallet, Money amount, IdempotencyKey key) {
        caller.requireOwns(wallet);
        var hash = hash("top-up", amount.toString());
        return idempotent(
                wallet,
                key,
                hash,
                () -> accounts.fundingAccount(amount.currency()),
                (locked, funding) -> Ledger.topUp(
                        ids.newTransactionId(), locked.get(funding), locked.get(wallet), amount, clock.instant()));
    }

    /** Sends money from one wallet to the wallet with the given alias. */
    @Transactional
    public MovementResult send(
            Caller caller, AccountId from, Alias to, Money amount, String description, IdempotencyKey key) {
        caller.requireOwns(from);
        var hash = hash("transfer", to.value(), amount.toString(), description.strip());
        return idempotent(
                from,
                key,
                hash,
                () -> accounts.findIdByAlias(to).orElseThrow(() -> new NotFoundException("No wallet with alias " + to)),
                (locked, recipient) -> Ledger.transfer(
                        ids.newTransactionId(),
                        locked.get(from),
                        locked.get(recipient),
                        amount,
                        description,
                        clock.instant()));
    }

    private MovementResult idempotent(
            AccountId owner,
            IdempotencyKey key,
            String requestHash,
            Supplier<AccountId> counterparty,
            BiFunction<Map<AccountId, Account>, AccountId, Posting> decide) {
        // Fast path: a retry of something that already happened needs no locks.
        var replay = replay(owner, key, requestHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        // Resolved after the fast path, so a replay never depends on the counterparty still existing.
        var other = counterparty.get();
        var locked = accounts.lock(List.of(owner, other));
        var account = locked.get(owner);
        if (account == null || account.type() != AccountType.USER) {
            throw ReadWallet.walletNotFound(owner);
        }

        // Under the lock: an identical request may have committed while we waited.
        replay = replay(owner, key, requestHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        var posting = decide.apply(locked, other);
        ledger.record(posting);
        var transaction = posting.transaction().id();
        keys.save(owner, key, requestHash, transaction, clock.instant());
        return new MovementResult(movements.find(owner, transaction).orElseThrow(), false);
    }

    private Optional<MovementResult> replay(AccountId owner, IdempotencyKey key, String requestHash) {
        return keys.find(owner, key).map(stored -> {
            if (!stored.requestHash().equals(requestHash)) {
                throw new IdempotencyKeyReusedException();
            }
            return new MovementResult(
                    movements.find(owner, stored.transaction()).orElseThrow(), true);
        });
    }

    /** SHA-256 of the fields that define the request, so a reused key with other data is caught. */
    static String hash(String... fields) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (var field : fields) {
                digest.update(field.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
