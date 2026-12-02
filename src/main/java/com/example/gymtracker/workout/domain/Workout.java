package com.example.gymtracker.workout.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

/**
 * One workout. Kept independent of Telegram.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table("workout")
public class Workout {

    @Id
    private Long id;

    /** Telegram user ID that owns this workout. */
    private Long telegramUserId;

    /** Date/time the workout was actually done. */
    private LocalDateTime performedAt;

    /** Optional workout comment, {@code null} when absent. */
    private String comment;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
