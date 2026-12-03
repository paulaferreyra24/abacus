package dev.abacus.api;

import dev.abacus.application.IdempotencyKey;
import dev.abacus.application.InvalidIdempotencyKeyException;
import dev.abacus.application.MoveMoney;
import dev.abacus.application.MovementQuery;
import dev.abacus.application.MovementResult;
import dev.abacus.application.OpenWallet;
import dev.abacus.application.ReadWallet;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Wallets, money movements and history. No authentication until M3: callers name the wallet
 * in the path, so this API must not be exposed publicly yet.
 */
@RestController
@RequestMapping("/api/wallets")
@Tag(name = "Wallets")
class WalletController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED = "Idempotent-Replayed";

    private final OpenWallet openWallet;
    private final ReadWallet readWallet;
    private final MoveMoney moveMoney;

    WalletController(OpenWallet openWallet, ReadWallet readWallet, MoveMoney moveMoney) {
        this.openWallet = openWallet;
        this.readWallet = readWallet;
        this.moveMoney = moveMoney;
    }

    @PostMapping
    @Operation(summary = "Open a wallet", description = "A new ARS wallet with balance 0.00 and a random alias.")
    ResponseEntity<WalletResponse> open() {
        var wallet = openWallet.open();
        return ResponseEntity.created(URI.create("/api/wallets/" + wallet.id())).body(WalletResponse.of(wallet));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Balance and alias")
    WalletResponse wallet(@PathVariable UUID id) {
        return WalletResponse.of(readWallet.wallet(new AccountId(id)));
    }

    @GetMapping("/{id}/movements")
    @Operation(summary = "History, newest first", description = "Keyset pagination: pass nextCursor as before.")
    MovementPageResponse movements(
            @PathVariable UUID id,
            @RequestParam Optional<Long> before,
            @Parameter(description = "Inclusive, ISO-8601 instant") @RequestParam Optional<Instant> from,
            @Parameter(description = "Exclusive, ISO-8601 instant") @RequestParam Optional<Instant> to,
            @RequestParam(defaultValue = "" + MovementQuery.DEFAULT_LIMIT) int limit) {
        var query = new MovementQuery(before, from, to, Math.clamp(limit, 1, MovementQuery.MAX_LIMIT));
        return MovementPageResponse.of(readWallet.movements(new AccountId(id), query));
    }

    @PostMapping("/{id}/top-ups")
    @Operation(summary = "Add money from external funding (simulated)")
    ResponseEntity<MovementResponse> topUp(
            @PathVariable UUID id,
            @Parameter(description = "One per intended top-up; reuse it only to retry")
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String key,
            @Valid @RequestBody TopUpRequest request) {
        var result = moveMoney.topUp(new AccountId(id), Money.parse(request.amount(), Currency.ARS), key(key));
        return created(result);
    }

    @PostMapping("/{id}/transfers")
    @Operation(summary = "Send money to another wallet by alias")
    ResponseEntity<MovementResponse> transfer(
            @PathVariable UUID id,
            @Parameter(description = "One per intended transfer; reuse it only to retry")
                    @RequestHeader(name = IDEMPOTENCY_KEY, required = false)
                    String key,
            @Valid @RequestBody TransferRequest request) {
        var result = moveMoney.send(
                new AccountId(id),
                new Alias(request.to()),
                Money.parse(request.amount(), Currency.ARS),
                request.descriptionOrEmpty(),
                key(key));
        return created(result);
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
