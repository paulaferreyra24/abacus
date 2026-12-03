package dev.abacus.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record TopUpRequest(@Schema(example = "1500.00") @NotBlank String amount) {}
