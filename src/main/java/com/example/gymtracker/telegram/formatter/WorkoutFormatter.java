package com.example.gymtracker.telegram.formatter;

import com.example.gymtracker.workout.domain.ExerciseHistoryEntry;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Converts workout data into Telegram message text.
 */
@Component
public class WorkoutFormatter {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final String TIMES = "x";

    public String formatDate(LocalDateTime dateTime) {
        return DATE.format(dateTime);
    }

    public String formatDateTime(LocalDateTime dateTime) {
        return DATE_TIME.format(dateTime);
    }

    /**
     * Full workout representation, e.g.:
     * <pre>
     * 03.09.2026 14:35
     *
     * Bench press
     * 80 x 10
     * 80 x 8
     *
     * Pull-ups
     * bw x 10
     *
     * # Good workout
     * </pre>
     */
    public String formatFull(WorkoutDetails details) {
        Workout workout = details.workout();
        StringBuilder sb = new StringBuilder();
        sb.append(formatDateTime(workout.getPerformedAt())).append("\n");

        List<WorkoutDetails.ExerciseDetails> exercises = details.exercises();
        for (int i = 0; i < exercises.size(); i++) {
            WorkoutDetails.ExerciseDetails exercise = exercises.get(i);
            sb.append(exercise.name()).append("\n");
            for (WorkoutSet set : exercise.sets()) {
                sb.append(formatSet(set)).append("\n");
            }
            if (i < exercises.size() - 1) {
                sb.append("\n");
            }
        }

        if (workout.getComment() != null && !workout.getComment().isBlank()) {
            sb.append("\n");
            for (String line : workout.getComment().split("\n")) {
                sb.append("# ").append(line).append("\n");
            }
        }
        return sb.toString().strip();
    }

    public String formatSet(WorkoutSet set) {
        if (set.isBodyweight()) {
            return "bw " + TIMES + " " + set.getRepetitions();
        }
        return formatWeight(set.getWeight()) + " " + TIMES + " " + set.getRepetitions();
    }

    public List<String> formatSets(List<WorkoutSet> sets) {
        return sets.stream().map(this::formatSet).toList();
    }

    /**
     * Exercise history, newest first, e.g.:
     * <pre>
     * Bench press — history
     *
     * 03.09.2026
     * 80 x 10
     * 80 x 8
     *
     * 01.09.2026
     * 75 x 10
     * </pre>
     */
    public String formatExerciseHistory(String name, List<ExerciseHistoryEntry> entries) {
        if (entries.isEmpty()) {
            return "No records for \"" + name + "\" yet.";
        }
        StringBuilder sb = new StringBuilder(name).append(" \u2014 history\n\n");
        for (int i = 0; i < entries.size(); i++) {
            ExerciseHistoryEntry entry = entries.get(i);
            sb.append(formatDate(entry.performedAt())).append("\n");
            for (WorkoutSet set : entry.sets()) {
                sb.append(formatSet(set)).append("\n");
            }
            if (i < entries.size() - 1) {
                sb.append("\n");
            }
        }
        return sb.toString().strip();
    }

    private String formatWeight(BigDecimal weight) {
        return weight.stripTrailingZeros().toPlainString();
    }
}