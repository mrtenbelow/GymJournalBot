package com.example.gymtracker.telegram.command;

import com.example.gymtracker.telegram.TelegramGateway;
import com.example.gymtracker.telegram.formatter.WorkoutFormatter;
import com.example.gymtracker.workout.application.WorkoutService;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.message.Message;


/**
 * Handles {@code /exercise <name>} — shows all recorded executions of an exercise,
 * newest first.
 */
@Component
public class ExerciseCommandHandler implements CommandHandler {

    static final String COMMAND = "/exercise";

    private final WorkoutService workoutService;
    private final WorkoutFormatter workoutFormatter;
    private final TelegramGateway gateway;

    public ExerciseCommandHandler(WorkoutService workoutService,
                                  WorkoutFormatter workoutFormatter,
                                  TelegramGateway gateway) {
        this.workoutService = workoutService;
        this.workoutFormatter = workoutFormatter;
        this.gateway = gateway;
    }

    @Override
    public boolean supports(String command) {
        return COMMAND.equals(command);
    }

    @Override
    public void handle(Message message, String arguments) {
        long chatId = message.getChat().getId();
        String name = arguments == null ? "" : arguments.strip();



        if (name.isEmpty()) {
            gateway.sendText(chatId, "Usage:\n/exercise <name>\n\nExample:\n/exercise Bench press");
            return;
        }
        gateway.sendText(chatId, workoutFormatter.formatExerciseHistory(name, workoutService.exerciseHistory(name)));
    }
}