package dev.abacus.api;

import dev.abacus.application.Reconcile;
import dev.abacus.domain.Reconciliation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tasks for operators only (ADR-0008). Account holders get 403. */
@RestController
@RequestMapping("/api/operator")
@Tag(name = "Operator")
@SecurityRequirement(name = OpenApiConfiguration.BEARER)
class OperatorController {

    private final Reconcile reconcile;

    OperatorController(Reconcile reconcile) {
        this.reconcile = reconcile;
    }

    /** @param account the account concerned, or null for a currency-wide imbalance */
    record DiscrepancyResponse(String code, String account, String detail) {

        static DiscrepancyResponse of(Reconciliation.Discrepancy discrepancy) {
            var account = switch (discrepancy) {
                case Reconciliation.CurrencyImbalance _ -> null;
                case Reconciliation.BalanceMismatch mismatch ->
                    mismatch.account().toString();
                case Reconciliation.LastEntryMismatch mismatch ->
                    mismatch.account().toString();
            };
            return new DiscrepancyResponse(discrepancy.code(), account, discrepancy.detail());
        }
    }

    record ReconciliationResponse(
            String ranAt, boolean balanced, int accountsChecked, List<DiscrepancyResponse> discrepancies) {

        static ReconciliationResponse of(Reconciliation.Report report) {
            return new ReconciliationResponse(
                    report.ranAt().toString(),
                    report.balanced(),
                    report.accountsChecked(),
                    report.discrepancies().stream().map(DiscrepancyResponse::of).toList());
        }
    }

    @GetMapping("/reconciliation")
    @Operation(
            summary = "Check that the books balance",
            description = "Per currency, all entries sum to zero; per account, the stored balance matches the ledger.")
    ReconciliationResponse reconciliation(@AuthenticationPrincipal Jwt jwt) {
        return ReconciliationResponse.of(reconcile.run(Callers.from(jwt)));
    }
}
