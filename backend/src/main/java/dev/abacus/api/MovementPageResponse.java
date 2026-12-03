package dev.abacus.api;

import dev.abacus.application.MovementPage;
import java.util.List;

/** A page of history; pass {@code nextCursor} as {@code before} to get the next one. */
record MovementPageResponse(List<MovementResponse> items, String nextCursor) {

    static MovementPageResponse of(MovementPage page) {
        return new MovementPageResponse(
                page.items().stream().map(MovementResponse::of).toList(),
                page.nextCursor().map(String::valueOf).orElse(null));
    }
}
