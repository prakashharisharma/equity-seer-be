package com.equityseer.modal.engine;

/** Component scores in [0, 1] behind a zone's weighted strength score. */
public record ZoneScore(
    double touches, double rejection, double timeframe, double volume, double recency) {}
