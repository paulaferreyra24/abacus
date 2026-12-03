package dev.abacus.api;

import dev.abacus.application.IdempotencyKey;
import dev.abacus.application.InvalidIdempotencyKeyException;
import dev.abacus.application.ManageWallet;
import dev.abacus.application.MoveMoney;
import dev.abacus.application.MovementQuery;
import dev.abacus.application.MovementResult;
import dev.abacus.application.ReadWallet;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import dev.abacus.domain.TransactionId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller's wallet: balance, history and money movements. Every endpoint passes the caller
 * from the access token to the use case, which refuses any wallet that is not theirs with 404.
 */
@RestController
@RequestMapping("/api/wallets")
@Tag(name = "Wallets")
@SecurityRequirement(name = OpenApiConfiguration.BEARER)
class WalletController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    private final ReadWallet readWallet;
    private final MoveMoney moveMoney;
    private final ManageWallet manageWallet;

    WalletController(ReadWallet readWallet, MoveMoney moveMoney, ManageWallet manageWallet) {
        this.readWallet = readWallet;
        this.moveMoney = moveMoney;
        this.manageWallet = manageWallet;
    }

    record AliasRequest(
            @Schema(example = "paula.ferreyra") @NotNull String alias) {}

    @GetMapping("/{id}")
    @Operation(summary = "Balance and alias")
    WalletResponse wallet(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return WalletResponse.of(readWallet.wallet(Callers.from(jwt), new AccountId(id)));
    }

    @PatchMapping("/{id}/alias")
    @Operation(summary = "Change the alias", description = "6–30 characters: letters, digits and dots.")
    WalletResponse changeAlias(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody AliasRequest request) {
        return WalletResponse.of(manageWallet.changeAlias(Callers.from(jwt), new AccountId(id), request.alias()));
    }

    @GetMapping("/{id}/movements")
    @Operation(summary = "History, newest first", description = "Keyset pagination: pass nextCursor as before.")
    MovementPageResponse movements(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam Optional<Long> before,
            @Parameter(description = "Inclusive, ISO-8601 instant") @RequestParam Optional<Instant> from,
            @Parameter(description = "Exclusive, ISO-8601 instant") @RequestParam Optional<Instant> to,
            @RequestParam(defaultValue = "" + MovementQuery.DEFAULT_LIMIT) int limit) {
        var query = new MovementQuery(before, from, to, Math.clamp(limit, 1, MovementQuery.MAX_LIMIT));
        return MovementPageResponse.of(readWallet.movements(Callers.from(jwt), new AccountId(id), query));
    }

    @PostMapping("/{id}/top-ups")
    @Operation(summary = "Add money from external funding (simulated)")
    ResponseEntity<MovementResponse> topUp(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Parameter(description = "One per intended top-up; reuse it only to retry")
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String key,
            @Valid @RequestBody TopUpRequest request) {
        var result = moveMoney.topUp(
                Callers.from(jwt), new AccountId(id), Money.parse(request.amount(), Currency.ARS), key(key));
        return created(result);
    }

    @PostMapping("/{id}/transfers")
    @Operation(summary = "Send money to another wallet by alias")
    ResponseEntity<MovementResponse> transfer(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Parameter(description = "One per intended transfer; reuse it only to retry")
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String key,
            @Valid @RequestBody TransferRequest request) {
        var result = moveMoney.send(
                Callers.from(jwt),
                new AccountId(id),
                new Alias(request.to()),
                Money.parse(request.amount(), Currency.ARS),
                request.descriptionOrEmpty(),
                key(key));
        return created(result);
    }

    @PostMapping("/{id}/refunds")
    @Operation(
            summary = "Refund a transfer this wallet received, fully or partly",
            description = "Within 30 days; the refunds of a transfer never add up to more than it.")
    ResponseEntity<MovementResponse> refund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Parameter(description = "One per intended refund; reuse it only to retry")
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String key,
            @Valid @RequestBody RefundRequest request) {
        var result = moveMoney.refund(
                Callers.from(jwt),
                new AccountId(id),
                new TransactionId(request.transfer()),
                Money.parse(request.amount(), Currency.ARS),
                request.descriptionOrEmpty(),
                key(key));
        return created(result);
    }

    @GetMapping("/{id}/statements/{month}")
    @Operation(
            summary = "Monthly statement as CSV",
            description = "Month as YYYY-MM, in Buenos Aires time: opening balance, every movement, closing balance.")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = StatementCsv.MEDIA_TYPE))
    ResponseEntity<String> statement(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Parameter(example = "2026-11") @PathVariable String month) {
        var statement = readWallet.statement(Callers.from(jwt), new AccountId(id), StatementCsv.month(month));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(StatementCsv.MEDIA_TYPE))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("abacus-statement-" + statement.month() + ".csv")
                                .build()
                                .toString())
                .body(StatementCsv.write(statement));
    }

    private static IdempotencyKey key(String header) {
        if (header == null) {
            throw new InvalidIdempotencyKeyException("Requests that move money need an " + IDEMPOTENCY_KEY + " header");
        }
        return new IdempotencyKey(header);
    }

    /** 201 the first time; 200 with {@code Idempotent-Replayed: true} for a retry (ADR-0005). */
    private static ResponseEntity<MovementResponse> created(MovementResult result) {
        var status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .header(REPLAYED, String.valueOf(result.replayed()))
                .body(MovementResponse.of(result.movement()));
    }
}
