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
import java.time.LocalDate;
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
     * Creates a new workout for the given user.
     *
     * @param telegramUserId the owner of this workout
     * @param parsed the parsed workout data
     * @param workoutDate the explicit workout date (may be null — defaults to today)
     * @return the saved workout with full details
     */
    @Transactional
    public WorkoutDetails create(long telegramUserId, ParsedWorkout parsed, LocalDate workoutDate) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime performedAt = resolvePerformedAt(workoutDate, now);
        Workout workout = new Workout(null, telegramUserId, performedAt, parsed.comment(), now, now);
        workout = workoutRepository.save(workout);
        insertExercises(parsed, workout);
        return requireDetails(telegramUserId, workout.getId());
    }

    @Transactional(readOnly = true)
    public Optional<WorkoutDetails> findById(long telegramUserId, long workoutId) {
        return workoutRepository.findByIdAndTelegramUserId(workoutId, telegramUserId)
                .flatMap(w -> buildDetails(w, telegramUserId));
    }

    @Transactional(readOnly = true)
    public List<WorkoutSummary> listRecent(long telegramUserId, int limit) {
        return workoutRepository.findByTelegramUserIdOrderByPerformedAtDescIdDesc(telegramUserId, limit)
                .stream()
                .map(workout -> {
                    List<String> names = exerciseRepository
                            .findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(workout.getId(), telegramUserId)
                            .stream().map(Exercise::getName).toList();
                    return new WorkoutSummary(workout.getId(), workout.getPerformedAt(), names);
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ExerciseHistoryEntry> exerciseHistory(long telegramUserId, String name) {
        String pattern = name == null ? "" : name.trim();
        List<Exercise> exercises = exerciseRepository.findByNameContainingIgnoreCaseAndTelegramUserId(pattern, telegramUserId);

        // Group exercises by workoutId, preserving duplicates
        java.util.LinkedHashMap<Long, List<Exercise>> workoutExercises = new java.util.LinkedHashMap<>();
        for (Exercise ex : exercises) {
            workoutExercises.computeIfAbsent(ex.getWorkoutId(), k -> new java.util.ArrayList<>()).add(ex);
        }

        // Get workout dates for sorting, with id as tie-breaker
        List<Workout> workouts = workoutExercises.values().stream()
                .flatMap(list -> workoutRepository.findByIdAndTelegramUserId(list.get(0).getWorkoutId(), telegramUserId).stream())
                .sorted((a, b) -> {
                    int cmp = b.getPerformedAt().compareTo(a.getPerformedAt());
                    return cmp != 0 ? cmp : Long.compare(a.getId(), b.getId());
                })
                .toList();

        return workouts.stream()
                .map(workout -> {
                    List<Exercise> exerciseList = workoutExercises.get(workout.getId());
                    List<WorkoutSet> allSets = new java.util.ArrayList<>();
                    for (Exercise ex : exerciseList) {
                        allSets.addAll(workoutSetRepository
                                .findByExerciseIdAndTelegramUserIdOrderByPositionAsc(ex.getId(), telegramUserId));
                    }
                    return new ExerciseHistoryEntry(workout.getPerformedAt(), allSets);
                })
                .toList();
    }

    /**
     * Replaces an existing workout with a new one.
     * If parsed.workoutDate is null, the original date is preserved.
     */
    @Transactional
    public WorkoutDetails update(long telegramUserId, long workoutId, ParsedWorkout parsed) {
        Workout workout = workoutRepository.findByIdAndTelegramUserId(workoutId, telegramUserId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));

        LocalDateTime newPerformedAt = workout.getPerformedAt();
        if (parsed.workoutDate() != null) {
            newPerformedAt = parsed.workoutDate().atStartOfDay();
        }

        workout.setPerformedAt(newPerformedAt);
        workout.setComment(parsed.comment());
        workout.setUpdatedAt(LocalDateTime.now(clock));
        workoutRepository.save(workout);

        // Delete existing exercises (FK cascade removes sets)
        for (Exercise exercise : exerciseRepository.findByWorkoutIdAndTelegramUserId(workoutId, telegramUserId)) {
            workoutSetRepository.deleteAll(workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(exercise.getId(), telegramUserId));
            exerciseRepository.deleteById(exercise.getId());
        }
        insertExercises(parsed, workout);
        return requireDetails(telegramUserId, workoutId);
    }

    /**
     * Deletes a workout and all of its exercises and sets.
     */
    @Transactional
    public void delete(long telegramUserId, long workoutId) {
        Workout workout = workoutRepository.findByIdAndTelegramUserId(workoutId, telegramUserId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        // FK cascade handles exercises and sets, but be explicit
        for (Exercise exercise : exerciseRepository.findByWorkoutIdAndTelegramUserId(workout.getId(), telegramUserId)) {
            List<WorkoutSet> sets = workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(exercise.getId(), telegramUserId);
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

    private LocalDateTime resolvePerformedAt(LocalDate workoutDate, LocalDateTime now) {
        if (workoutDate != null) {
            // User explicitly provided a date — use start of day
            return workoutDate.atStartOfDay();
        }
        // No date provided — use current clock time
        return now;
    }

    private Optional<WorkoutDetails> buildDetails(Workout workout, long telegramUserId) {
        List<Exercise> exercises = exerciseRepository
                .findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(workout.getId(), telegramUserId);
        List<WorkoutDetails.ExerciseDetails> details = exercises.stream()
                .map(exercise -> new WorkoutDetails.ExerciseDetails(
                        exercise.getName(),
                        List.copyOf(workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(exercise.getId(), telegramUserId))))
                .toList();
        return Optional.of(new WorkoutDetails(workout, details));
    }

    private WorkoutDetails requireDetails(long telegramUserId, long id) {
        return buildDetailsInternal(telegramUserId, id).orElseThrow(() -> new WorkoutNotFoundException(id));
    }

    private Optional<WorkoutDetails> buildDetailsInternal(long telegramUserId, long id) {
        return workoutRepository.findByIdAndTelegramUserId(id, telegramUserId)
                .flatMap(w -> buildDetails(w, telegramUserId));
    }
}
