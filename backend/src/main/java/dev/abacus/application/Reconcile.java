package dev.abacus.application;

import dev.abacus.domain.Reconciliation;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-10: checks that the books balance and every stored balance matches the ledger (ADR-0008).
 * All facts are read in one REPEATABLE READ snapshot, so a movement committing halfway through
 * cannot look like a discrepancy.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class Reconcile {

    private final LedgerAudit audit;
    private final Clock clock;

    public Reconcile(LedgerAudit audit, Clock clock) {
        this.audit = audit;
        this.clock = clock;
    }

    /** On demand, for an operator. */
    public Reconciliation.Report run(Caller caller) {
        caller.requireOperator();
        return check();
    }

    /** For the scheduled run, which acts on behalf of the system rather than a user. */
    public Reconciliation.Report check() {
        var now = clock.instant();
        return Reconciliation.check(audit.totalsPerCurrency(), audit.accounts(), now);
    }
}
