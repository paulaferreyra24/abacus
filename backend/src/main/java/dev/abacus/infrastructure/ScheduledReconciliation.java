package dev.abacus.infrastructure;

import dev.abacus.application.Reconcile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs reconciliation every night (US-10, ADR-0008) and logs an error per discrepancy, so that
 * monitoring finds problems before users do. Set {@code abacus.reconciliation.cron=-} to turn it
 * off.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class ScheduledReconciliation {

    private static final Logger log = LoggerFactory.getLogger(ScheduledReconciliation.class);

    private final Reconcile reconcile;

    ScheduledReconciliation(Reconcile reconcile) {
        this.reconcile = reconcile;
    }

    @Scheduled(cron = "${abacus.reconciliation.cron}", zone = "America/Argentina/Buenos_Aires")
    void nightly() {
        var report = reconcile.check();
        if (report.balanced()) {
            log.info("Reconciliation at {}: {} accounts, books balance", report.ranAt(), report.accountsChecked());
            return;
        }
        for (var discrepancy : report.discrepancies()) {
            log.error("Reconciliation at {}: {} — {}", report.ranAt(), discrepancy.code(), discrepancy.detail());
        }
    }
}
