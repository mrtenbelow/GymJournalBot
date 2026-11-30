package com.example.gymtracker.parser;

import java.math.BigDecimal;
import java.util.List;

/**
 * A {@code bw} set inside a parsed workout.
 *
 * @param weight      the weight in kg, or {@code null} for a bodyweight set
 * @param bodyweight  {@code true} when the line was written with {@code bw}
 * @param repetitions number of repetitions
 */
public record ParsedSet(BigDecimal weight, boolean bodyweight, int repetitions) {

    public String display() {
        if (bodyweight) {
            return "bw x " + repetitions;
        }
        return weight.stripTrailingZeros().toPlainString() + " x " + repetitions;
    }
}