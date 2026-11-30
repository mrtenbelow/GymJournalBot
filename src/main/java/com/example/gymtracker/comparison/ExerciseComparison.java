package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.WorkoutSet;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Comparison of the current execution of an exercise with its previous occurrence.
 *
 * @param name                exercise name
 * @param currentSets         sets of the current workout, in input order
 * @param previousPerformedAt date of the workout where the exercise was last done, or {@code null}
 * @param previousSets        sets of the previous occurrence, or an empty list
 */
public record ExerciseComparison(String name,
                                 List<WorkoutSet> currentSets,
                                 LocalDateTime previousPerformedAt,
                                 List<WorkoutSet> previousSets) {

    /**
     * {@code true} when a previous occurrence of this exercise exists.
     */
    public boolean hasPrevious() {
        return previousSets != null && !previousSets.isEmpty();
    }

    /**
     * The strongest set of the current execution (heaviest weight, ties broken by reps;
     * bodyweight sets are ranked among themselves by reps).
     */
    public Optional<WorkoutSet> currentBest() {
        return best(currentSets);
    }

    public Optional<WorkoutSet> previousBest() {
        return best(previousSets);
    }

    public BestSetTrend trend() {
        Optional<WorkoutSet> current = currentBest();
        Optional<WorkoutSet> previous = previousBest();
        if (!hasPrevious() || previous.isEmpty()) {
            return BestSetTrend.FIRST;
        }
        if (current.isEmpty()) {
            return BestSetTrend.REGRESSED;
        }
        int result = compare(current.get(), previous.get());
        if (result > 0) {
            return BestSetTrend.IMPROVED;
        }
        if (result < 0) {
            return BestSetTrend.REGRESSED;
        }
        return BestSetTrend.UNCHANGED;
    }

    static Optional<WorkoutSet> best(Collection<WorkoutSet> sets) {
        return sets.stream().reduce((a, b) -> compare(a, b) >= 0 ? a : b);
    }

    /**
     * Ordering between two sets:
     * <ul>
     *   <li>a weighted set always beats a bodyweight set;</li>
     *   <li>weighted sets: higher weight wins, repetitions break ties;</li>
     *   <li>bodyweight sets: more repetitions wins.</li>
     * </ul>
     */
    static int compare(WorkoutSet a, WorkoutSet b) {
        if (a.isBodyweight() != b.isBodyweight()) {
            return a.isBodyweight() ? -1 : 1;
        }
        if (!a.isBodyweight()) {
            int byWeight = a.getWeight().compareTo(b.getWeight());
            if (byWeight != 0) {
                return byWeight;
            }
        }
        return Integer.compare(a.getRepetitions(), b.getRepetitions());
    }
}