package dev.abacus.application;

import dev.abacus.domain.Alias;
import dev.abacus.domain.DisplayName;

/** What a sender sees before confirming: whose wallet an alias belongs to (US-02 AC5). */
public record Recipient(Alias alias, DisplayName name) {}
