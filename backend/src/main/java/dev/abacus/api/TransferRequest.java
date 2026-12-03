package dev.abacus.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** {@code description} is optional; the domain checks its length and characters. */
record TransferRequest(
        @Schema(example = "river.lamp.seven") @NotBlank String to,
        @Schema(example = "250.00") @NotBlank String amount,
        @Schema(example = "Pizza", nullable = true) String description) {

    String descriptionOrEmpty() {
        return description == null ? "" : description;
    }
}
