package dev.abacus.application;

/** The movement a request produced, and whether it was replayed from an earlier identical request. */
public record MovementResult(Movement movement, boolean replayed) {}
