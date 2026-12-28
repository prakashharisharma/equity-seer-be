package com.equityseer.modal.engine;

import java.time.LocalDate;

/**
 * Overnight price jump large enough to look like an unadjusted split, bonus or consolidation.
 *
 * @param ratio open on {@code date} divided by the previous close
 */
public record SuspectedCorporateAction(LocalDate date, double ratio) {}
