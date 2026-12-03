package dev.abacus.domain;

import static dev.abacus.domain.Fixtures.NOW;
import static dev.abacus.domain.Fixtures.transactionId;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Tries to break the books with thousands of random top-ups, transfers and refunds, many of them
 * invalid.
 * After every step the guarantees of docs/vision.md must still hold. Seeds are fixed so that a
 * failure can be replayed.
 */
class LedgerInvariantsTest {

    private static final int WALLETS = 8;
    private static final int STEPS = 5_000;

    @ParameterizedTest
    @ValueSource(longs = {1, 42, 2026, 9_999})
    void books_balance_and_no_wallet_goes_negative_whatever_happens(long seed) {
        var random = new Random(seed);
        var accounts = new HashMap<AccountId, Account>();
        var funding = Fixtures.funding();
        accounts.put(funding.id(), funding);
        var wallets = new ArrayList<AccountId>();
        for (int i = 0; i < WALLETS; i++) {
            var wallet = Account.open(Fixtures.accountId(), AccountType.USER, Currency.ARS);
            accounts.put(wallet.id(), wallet);
            wallets.add(wallet.id());
        }
        var journal = new ArrayList<LedgerTransaction>();
        int applied = 0;
        int refused = 0;

        for (int step = 0; step < STEPS; step++) {
            // Amounts from -1.00 to 1,500.00 so that some are invalid and some overdraw.
            var amount = Money.of(random.nextLong(-100, 150_001), Currency.ARS);
            var to = accounts.get(wallets.get(random.nextInt(WALLETS)));
            var before = Map.copyOf(accounts);
            try {
                var choice = random.nextInt(8);
                Posting posting;
                if (choice < 2) {
                    posting = Ledger.topUp(transactionId(), accounts.get(funding.id()), to, amount, NOW);
                } else if (choice == 2 && !journal.isEmpty()) {
                    // Any earlier transaction, refunded by any of its accounts: most are not refundable.
                    var original = journal.get(random.nextInt(journal.size()));
                    var entries = original.entries();
                    var payer = entries.get(random.nextInt(entries.size())).account();
                    var payee = entries.stream()
                            .filter(e -> e.amount().isNegative())
                            .findFirst()
                            .orElseThrow()
                            .account();
                    posting = Ledger.refund(
                            transactionId(),
                            original,
                            refunded(journal, original),
                            accounts.get(payer),
                            accounts.get(payee),
                            amount,
                            "",
                            NOW);
                } else {
                    posting = Ledger.transfer(
                            transactionId(),
                            accounts.get(wallets.get(random.nextInt(WALLETS))),
                            to,
                            amount,
                            "step " + step,
                            NOW);
                }
                posting.accounts().forEach(a -> accounts.put(a.id(), a));
                journal.add(posting.transaction());
                applied++;
            } catch (DomainException e) {
                assertThat(accounts).as("a refused operation changes nothing").isEqualTo(before);
                refused++;
            }

            assertThat(sum(accounts.values().stream().map(Account::balance).toList()))
                    .as("sum of all balances after step %d", step)
                    .isEqualTo(Money.zero(Currency.ARS));
            assertThat(wallets)
                    .as("no wallet below zero after step %d", step)
                    .allSatisfy(id ->
                            assertThat(accounts.get(id).balance().isNegative()).isFalse());
        }

        assertThat(applied).as("the run exercised successful operations").isGreaterThan(STEPS / 4);
        assertThat(refused).as("the run exercised refusals").isGreaterThan(STEPS / 20);
        assertThat(journal.stream().filter(t -> t.kind() == TransactionKind.REFUND))
                .as("the run exercised refunds")
                .isNotEmpty();
        assertThat(journal.stream().filter(t -> t.kind() == TransactionKind.TRANSFER))
                .as("no transfer was refunded for more than it moved")
                .allSatisfy(transfer -> assertThat(refunded(journal, transfer)
                                .isGreaterThan(transfer.entries().stream()
                                        .filter(e -> e.amount().isPositive())
                                        .findFirst()
                                        .orElseThrow()
                                        .amount()))
                        .isFalse());
        var rebuilt = rebuildFromJournal(journal);
        assertThat(accounts.values())
                .as("every balance can be rebuilt from the ledger alone")
                .allSatisfy(account -> assertThat(rebuilt.getOrDefault(account.id(), Money.zero(Currency.ARS)))
                        .isEqualTo(account.balance()));
    }

    private static Map<AccountId, Money> rebuildFromJournal(List<LedgerTransaction> journal) {
        var rebuilt = new HashMap<AccountId, Money>();
        for (var transaction : journal) {
            for (var entry : transaction.entries()) {
                rebuilt.merge(entry.account(), entry.amount(), Money::plus);
            }
        }
        return rebuilt;
    }

    /** What has been refunded of {@code original} so far, as the database would tell. */
    private static Money refunded(List<LedgerTransaction> journal, LedgerTransaction original) {
        return journal.stream()
                .filter(t -> t.refundOf().equals(java.util.Optional.of(original.id())))
                .flatMap(t -> t.entries().stream())
                .map(Entry::amount)
                .filter(Money::isPositive)
                .reduce(Money.zero(Currency.ARS), Money::plus);
    }

    private static Money sum(List<Money> amounts) {
        return amounts.stream().reduce(Money.zero(Currency.ARS), Money::plus);
    }
}
