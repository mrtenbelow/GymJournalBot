package com.example.gymtracker.comparison;

/**
 * Direction of progress of the best set compared with the previous occurrence.
 */
public enum BestSetTrend {
    /** The exercise has never been recorded before. */
    FIRST,
    /** The current best set is stronger than the previous one. */
    IMPROVED,
    /** The current best set matches the previous one. */
    UNCHANGED,
    /** The current best set is weaker than the previous one. */
    REGRESSED
}