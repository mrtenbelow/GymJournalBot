package com.example.gymtracker.workout.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * One exercise inside a workout. {@code position} preserves the input order.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table("workout_exercise")
public class Exercise {

    @Id
    private Long id;

    private Long workoutId;

    private String name;

    private int position;
}