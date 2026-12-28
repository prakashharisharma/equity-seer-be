package com.equityseer.modal.engine;

import com.equityseer.type.engine.EntryStrategy;
import java.time.LocalDate;

/** A signal that was not executed and why. */
public record SkippedSignal(
    LocalDate date, String symbol, EntryStrategy strategy, double score, String reason) {}
