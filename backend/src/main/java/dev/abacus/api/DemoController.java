package dev.abacus.api;

import dev.abacus.application.TryDemo;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** US-12: only exists where {@code abacus.demo.enabled=true} (ABACUS_DEMO); elsewhere 404. */
@RestController
@ConditionalOnProperty(name = "abacus.demo.enabled", havingValue = "true")
class DemoController {

    private final TryDemo tryDemo;

    DemoController(TryDemo tryDemo) {
        this.tryDemo = tryDemo;
    }

    @PostMapping("/api/demo")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Open a demo wallet",
            description = "A wallet of your own with some history and an access token, without an account."
                    + " At most abacus.demo.per-hour demo wallets are opened per hour.")
    AuthController.SessionResponse start() {
        return AuthController.SessionResponse.of(tryDemo.start());
    }
}
