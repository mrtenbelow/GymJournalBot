package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.WorkoutSet;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExerciseComparisonTest {

    @Test
    void bestSetPicksHeaviestWeight() {
        ExerciseComparison comparison = comparison(List.of(
                set(new BigDecimal("75"), 10),
                set(new BigDecimal("80"), 8),
                set(new BigDecimal("70"), 12)));

        assertEquals(new BigDecimal("80"), comparison.currentBest().orElseThrow().getWeight());
    }

    @Test
    void bestSetTiesBrokenByRepetitions() {
        ExerciseComparison comparison = comparison(List.of(
                set(new BigDecimal("80"), 8),
                set(new BigDecimal("80"), 10)));

        assertEquals(10, comparison.currentBest().orElseThrow().getRepetitions());
    }

    @Test
    void bestBodyweightSetIsMostRepetitions() {
        ExerciseComparison comparison = comparison(List.of(
                bwSet(8),
                bwSet(12),
                bwSet(10)));

        WorkoutSet best = comparison.currentBest().orElseThrow();
        assertTrue(best.isBodyweight());
        assertEquals(12, best.getRepetitions());
    }

    @Test
    void weightedSetBeatsBodyweightSet() {
        ExerciseComparison comparison = comparison(List.of(bwSet(20), set(new BigDecimal("2.5"), 5)));

        WorkoutSet best = comparison.currentBest().orElseThrow();
        assertFalse(best.isBodyweight());
    }

    @Test
    void noHistoryProducesFirstTrend() {
        ExerciseComparison comparison = new ExerciseComparison("Bench press",
                List.of(set(new BigDecimal("80"), 10)), null, List.of());

        assertFalse(comparison.hasPrevious());
        assertEquals(BestSetTrend.FIRST, comparison.trend());
    }

    @Test
    void heavierWeightIsImprovement() {
        ExerciseComparison comparison = withPrevious(
                List.of(set(new BigDecimal("82.5"), 9)),
                List.of(set(new BigDecimal("80"), 10)));

        assertTrue(comparison.hasPrevious());
        assertEquals(BestSetTrend.IMPROVED, comparison.trend());
    }

    @Test
    void lowerWeightIsRegression() {
        ExerciseComparison comparison = withPrevious(
                List.of(set(new BigDecimal("75"), 10)),
                List.of(set(new BigDecimal("80"), 10)));

        assertEquals(BestSetTrend.REGRESSED, comparison.trend());
    }

    @Test
    void unchangedWeightAndRepetitionsIsUnchanged() {
        ExerciseComparison comparison = withPrevious(
                List.of(set(new BigDecimal("80"), 10)),
                List.of(set(new BigDecimal("80"), 10)));

        assertEquals(BestSetTrend.UNCHANGED, comparison.trend());
    }

    @Test
    void sameWeightMoreRepetitionsIsImprovement() {
        ExerciseComparison comparison = withPrevious(
                List.of(set(new BigDecimal("80"), 12)),
                List.of(set(new BigDecimal("80"), 10)));

        assertEquals(BestSetTrend.IMPROVED, comparison.trend());
    }

    @Test
    void bodyweightImprovementIsDetected() {
        ExerciseComparison comparison = withPrevious(
                List.of(bwSet(12)),
                List.of(bwSet(10)));

        assertEquals(BestSetTrend.IMPROVED, comparison.trend());
    }

    @Test
    void differentNumberOfSetsIsExposed() {
        ExerciseComparison comparison = withPrevious(
                List.of(set(new BigDecimal("80"), 10), set(new BigDecimal("80"), 8)),
                List.of(set(new BigDecimal("80"), 10)));

        assertEquals(2, comparison.currentSets().size());
        assertEquals(1, comparison.previousSets().size());
    }

    private ExerciseComparison comparison(List<WorkoutSet> currentSets) {
        return new ExerciseComparison("Bench press", currentSets, null, List.of());
    }

    private ExerciseComparison withPrevious(List<WorkoutSet> current, List<WorkoutSet> previous) {
        return new ExerciseComparison("Bench press", current, null, previous);
    }

    private WorkoutSet set(BigDecimal weight, int repetitions) {
        return new WorkoutSet(1L, 1L, 0, weight, false, repetitions);
    }

    private WorkoutSet bwSet(int repetitions) {
        return new WorkoutSet(1L, 1L, 0, null, true, repetitions);
    }
}