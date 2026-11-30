package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.workout.domain.Workout;
import org.springframework.data.repository.CrudRepository;

import java.util.List;

public interface WorkoutRepository extends CrudRepository<Workout, Long> {

    List<Workout> findAllByOrderByPerformedAtDescIdDesc();
}