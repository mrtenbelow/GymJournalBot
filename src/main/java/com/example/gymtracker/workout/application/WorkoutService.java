package com.example.gymtracker.workout.application;

import com.example.gymtracker.parser.ParsedExercise;
import com.example.gymtracker.parser.ParsedSet;
import com.example.gymtracker.parser.ParsedWorkout;
import com.example.gymtracker.workout.domain.Exercise;
import com.example.gymtracker.workout.domain.ExerciseHistoryEntry;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.domain.WorkoutSummary;
import com.example.gymtracker.workout.persistence.ExerciseRepository;
import com.example.gymtracker.workout.persistence.WorkoutRepository;
import com.example.gymtracker.workout.persistence.WorkoutSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Business operations around workouts. Owns the workout -> exercises -> sets consistency.
 */
@Service
public class WorkoutService {

    private final WorkoutRepository workoutRepository;
    private final ExerciseRepository exerciseRepository;
    private final WorkoutSetRepository workoutSetRepository;
    private final Clock clock;

    public WorkoutService(WorkoutRepository workoutRepository,
                          ExerciseRepository exerciseRepository,
                          WorkoutSetRepository workoutSetRepository,
                          Clock clock) {
        this.workoutRepository = workoutRepository;
        this.exerciseRepository = exerciseRepository;
        this.workoutSetRepository = workoutSetRepository;
        this.clock = clock;
    }

    /**
     * Persists a new workout. The whole workout (exercises + sets) is saved atomically,
     * so an invalid workout never results in a partially saved state.
     *
     * @param performedAt the message date, used as the workout date
     */
    @Transactional
    public WorkoutDetails create(ParsedWorkout parsed, Instant performedAt) {
        LocalDateTime now = LocalDateTime.now(clock);
        Workout workout = new Workout(null,
                LocalDateTime.ofInstant(performedAt, ZoneId.systemDefault()),
                parsed.comment(), now, now);
        workout = workoutRepository.save(workout);
        insertExercises(parsed, workout);
        return requireDetails(workout.getId());
    }

    @Transactional(readOnly = true)
    public Optional<WorkoutDetails> findById(long id) {
        return findDetailsInternal(id);
    }

    @Transactional(readOnly = true)
    public List<WorkoutSummary> listRecent(int limit) {
        return workoutRepository.findAllByOrderByPerformedAtDescIdDesc().stream()
                .limit(limit)
                .map(workout -> {
                    List<String> names = exerciseRepository
                            .findByWorkoutIdOrderByPositionAsc(workout.getId())
                            .stream().map(Exercise::getName).toList();
                    return new WorkoutSummary(workout.getId(), workout.getPerformedAt(), names);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExerciseHistoryEntry> exerciseHistory(String name) {
        String pattern = name == null ? "" : name.trim();
        return exerciseRepository.findByNameContainingIgnoreCase(pattern).stream()
                .map(exercise -> {
                    Workout workout = workoutRepository.findById(exercise.getWorkoutId())
                            .orElseThrow(() -> new WorkoutNotFoundException(exercise.getWorkoutId()));
                    List<WorkoutSet> sets = workoutSetRepository
                            .findByExerciseIdOrderByPositionAsc(exercise.getId());
                    return new ExerciseHistoryEntry(workout.getPerformedAt(), sets);
                })
                .sorted((a, b) -> b.performedAt().compareTo(a.performedAt()))
                .toList();
    }
/**
     * Replaces an existing workout with a new one, preserving the original workout date.
     * After the edit the comparison can simply be recalculated via the comparison service.
     */
    @Transactional
    public WorkoutDetails update(long id, ParsedWorkout parsed) {
        Workout workout = workoutRepository.findById(id)
                .orElseThrow(() -> new WorkoutNotFoundException(id));
        workout.setComment(parsed.comment());
        workout.setUpdatedAt(LocalDateTime.now(clock));
        workoutRepository.save(workout);

        for (Exercise exercise : exerciseRepository.findByWorkoutId(id)) {
            List<WorkoutSet> sets = workoutSetRepository.findByExerciseIdOrderByPositionAsc(exercise.getId());
            workoutSetRepository.deleteAll(sets);
            exerciseRepository.deleteById(exercise.getId());
        }
        insertExercises(parsed, workout);
        return requireDetails(id);
    }

    /**
     * Deletes a workout and all of its exercises and sets.
     */
    @Transactional
    public void delete(long id) {
        Workout workout = workoutRepository.findById(id)
                .orElseThrow(() -> new WorkoutNotFoundException(id));
        for (Exercise exercise : exerciseRepository.findByWorkoutId(workout.getId())) {
            List<WorkoutSet> sets = workoutSetRepository.findByExerciseIdOrderByPositionAsc(exercise.getId());
            workoutSetRepository.deleteAll(sets);
            exerciseRepository.deleteById(exercise.getId());
        }
        workoutRepository.deleteById(workout.getId());
    }

    private void insertExercises(ParsedWorkout parsed, Workout workout) {
        int exercisePosition = 0;
        for (ParsedExercise parsedExercise : parsed.exercises()) {
            Exercise exercise = new Exercise(null, workout.getId(), parsedExercise.name(), exercisePosition++);
            exercise = exerciseRepository.save(exercise);

            int setPosition = 0;
            for (ParsedSet set : parsedExercise.sets()) {
                WorkoutSet workoutSet = new WorkoutSet(null, exercise.getId(), setPosition++,
                        set.weight(), set.bodyweight(), set.repetitions());
                workoutSetRepository.save(workoutSet);
            }
        }
    }

    private Optional<WorkoutDetails> findDetailsInternal(long id) {
        return workoutRepository.findById(id).map(workout -> {
            List<Exercise> exercises = exerciseRepository.findByWorkoutIdOrderByPositionAsc(id);
            List<WorkoutDetails.ExerciseDetails> details = exercises.stream()
                    .map(exercise -> new WorkoutDetails.ExerciseDetails(
                            exercise.getName(),
                            List.copyOf(workoutSetRepository.findByExerciseIdOrderByPositionAsc(exercise.getId()))))
                    .toList();
            return new WorkoutDetails(workout, details);
        });
    }

    private WorkoutDetails requireDetails(long id) {
        return findDetailsInternal(id).orElseThrow(() -> new WorkoutNotFoundException(id));
    }
}