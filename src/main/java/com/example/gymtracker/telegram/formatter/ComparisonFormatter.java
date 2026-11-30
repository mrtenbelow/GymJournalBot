package com.example.gymtracker.telegram.formatter;

import com.example.gymtracker.comparison.ComparisonResult;
import com.example.gymtracker.comparison.ExerciseComparison;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Converts a saved workout plus its comparison into the Telegram response.
 */
@Component
public class ComparisonFormatter {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final WorkoutFormatter workoutFormatter;

    public ComparisonFormatter(WorkoutFormatter workoutFormatter) {
        this.workoutFormatter = workoutFormatter;
    }

    public String formatSaved(WorkoutDetails workout, ComparisonResult comparison) {
        return build("Workout saved.", workout, comparison);
    }

    public String formatEdited(WorkoutDetails workout, ComparisonResult comparison) {
        return build("Workout updated.", workout, comparison);
    }

    private String build(String title, WorkoutDetails workout, ComparisonResult comparison) {
        StringBuilder sb = new StringBuilder(title).append("\n\n");
        sb.append(workoutFormatter.formatFull(workout)).append("\n\n");
        sb.append(buildComparisons(comparison));
        return sb.toString().strip();
    }

    private String buildComparisons(ComparisonResult comparison) {
        StringBuilder sb = new StringBuilder();
        for (ExerciseComparison exerciseComparison : comparison.comparisons()) {
            if (!exerciseComparison.hasPrevious()) {
                sb.append(exerciseComparison.name())
                        .append("\nNo previous records for this exercise.\n");
            } else {
                appendComparison(sb, exerciseComparison);
            }
            sb.append("\n");
        }
        return sb.toString().stripTrailing();
    }

    private void appendComparison(StringBuilder sb, ExerciseComparison exerciseComparison) {
        sb.append(exerciseComparison.name())
                .append(" \u2014 previous ")
                .append(formatDate(exerciseComparison.previousPerformedAt()))
                .append("\n");

        List<String> previousSets = exerciseComparison.previousSets().stream()
                .map(workoutFormatter::formatSet)
                .collect(Collectors.toList());
        sb.append("Previous: ").append(String.join(", ", previousSets)).append("\n");

        exerciseComparison.currentBest().ifPresent(currentBest -> {
            sb.append("Best set: ").append(workoutFormatter.formatSet(currentBest));
            exerciseComparison.previousBest().ifPresentOrElse(previousBest -> {
                boolean improved = exerciseComparison.trend() == com.example.gymtracker.comparison.BestSetTrend.IMPROVED;
                boolean regressed = exerciseComparison.trend() == com.example.gymtracker.comparison.BestSetTrend.REGRESSED;
                if (improved) {
                    sb.append(" \u2191 (was ").append(workoutFormatter.formatSet(previousBest)).append(")");
                } else if (regressed) {
                    sb.append(" \u2193 (was ").append(workoutFormatter.formatSet(previousBest)).append(")");
                } else {
                    sb.append(" (same as before)");
                }
            }, () -> sb.append(" (first with this weight)"));
            sb.append("\n");
        });

        if (exerciseComparison.currentSets().size() != exerciseComparison.previousSets().size()) {
            sb.append("Sets: ").append(exerciseComparison.currentSets().size())
                    .append(" vs ").append(exerciseComparison.previousSets().size())
                    .append("\n");
        }
    }

    private String formatDate(LocalDateTime dateTime) {
        return dateTime == null ? "?" : DATE.format(dateTime);
    }
}