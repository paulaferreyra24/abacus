package dev.abacus.application;

import java.util.List;
import java.util.Optional;

/** A page of history and where the next one starts, if there is one. */
public record MovementPage(List<Movement> items, Optional<Long> nextCursor) {

    public MovementPage {
        items = List.copyOf(items);
    }
}
