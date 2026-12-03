package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Money;
import dev.abacus.domain.Statement;
import java.time.Clock;
import java.time.YearMonth;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** US-07 and US-08: balance, history and monthly statements. */
@Service
@Transactional(readOnly = true)
public class ReadWallet {

    private final Accounts accounts;
    private final Movements movements;
    private final Clock clock;

    public ReadWallet(Accounts accounts, Movements movements, Clock clock) {
        this.accounts = accounts;
        this.movements = movements;
        this.clock = clock;
    }

    public Wallet wallet(Caller caller, AccountId id) {
        caller.requireOwns(id);
        return accounts.findWallet(id).orElseThrow(() -> walletNotFound(id));
    }

    public MovementPage movements(Caller caller, AccountId id, MovementQuery query) {
        wallet(caller, id);
        return movements.list(id, query);
    }

    /**
     * One calendar month in Buenos Aires (ADR-0008). Both reads see one snapshot, so a movement
     * committing at the month boundary is either in the opening balance and the lines, or in
     * neither.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Statement statement(Caller caller, AccountId id, YearMonth month) {
        var wallet = wallet(caller, id);
        var now = clock.instant();
        var period = Statement.Period.of(month, now);
        var opening = movements
                .balanceBefore(id, period.start())
                .orElse(Money.zero(wallet.balance().currency()));
        var lines = movements.between(id, period.start(), period.end()).stream()
                .map(m -> new Statement.Line(
                        m.transaction(),
                        m.kind(),
                        m.postedAt(),
                        m.counterparty(),
                        m.description(),
                        m.amount(),
                        m.balanceAfter()))
                .toList();
        return Statement.of(period, opening, lines, now);
    }

    static NotFoundException walletNotFound(AccountId id) {
        return new NotFoundException("No wallet with id " + id);
    }
}
