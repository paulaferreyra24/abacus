package dev.abacus.api;

import dev.abacus.application.ManageWallet;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Whose wallet an alias is, to confirm before sending (US-02 AC5). Signed-in users only. */
@RestController
@Tag(name = "Wallets")
@SecurityRequirement(name = OpenApiConfiguration.BEARER)
class RecipientController {

    private final ManageWallet manageWallet;

    RecipientController(ManageWallet manageWallet) {
        this.manageWallet = manageWallet;
    }

    record RecipientResponse(String alias, String name) {}

    @GetMapping("/api/recipients/{alias}")
    @Operation(summary = "Look up the owner of an alias before sending")
    RecipientResponse recipient(@PathVariable String alias) {
        var recipient = manageWallet.recipient(alias);
        return new RecipientResponse(recipient.alias().value(), recipient.name().value());
    }
}
