package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.workout.domain.WorkoutSet;
import org.springframework.data.repository.CrudRepository;

import java.util.List;

public interface WorkoutSetRepository extends CrudRepository<WorkoutSet, Long> {

    List<WorkoutSet> findByExerciseIdOrderByPositionAsc(Long exerciseId);
}