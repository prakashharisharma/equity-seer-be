package com.equityseer.modal.engine;

import com.equityseer.type.engine.ExitReason;
import java.time.LocalDate;

/**
 * One sell fill.
 *
 * @param gapped true when the session opened through the level and the fill is at the open
 */
public record ExitFill(
    LocalDate date, double price, long quantity, ExitReason reason, boolean gapped) {}
