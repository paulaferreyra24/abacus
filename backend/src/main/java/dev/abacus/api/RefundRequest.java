package dev.abacus.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * @param transfer the transactionId of the transfer to refund, as history shows it
 * @param description optional; blank means "Refund"
 */
record RefundRequest(
        @NotNull UUID transfer,
        @Schema(example = "30.00") @NotBlank String amount,
        @Schema(example = "Wrong pizza", nullable = true) String description) {

    String descriptionOrEmpty() {
        return description == null ? "" : description;
    }
}
