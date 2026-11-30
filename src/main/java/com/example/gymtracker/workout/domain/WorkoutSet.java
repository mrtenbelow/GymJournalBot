package com.example.gymtracker.workout.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;

/**
 * One set of an exercise.
 *
 * <p>{@code bw} input is stored as {@code bodyweight = true, weight = null} — the keyword
 * {@code bw} is only a user-input representation, not a weight type.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table("workout_set")
public class WorkoutSet {

    @Id
    private Long id;

    private Long exerciseId;

    private int position;

    /** Weight in kg, {@code null} for bodyweight sets. */
    private BigDecimal weight;

    private boolean bodyweight;

    private int repetitions;
}