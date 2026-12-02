package com.example.gymtracker.telegram.command;

import com.example.gymtracker.telegram.InlineButton;
import com.example.gymtracker.telegram.TelegramGateway;
import com.example.gymtracker.telegram.formatter.WorkoutFormatter;
import com.example.gymtracker.workout.application.WorkoutService;
import com.example.gymtracker.workout.domain.WorkoutSummary;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.message.Message;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Handles {@code /training} — lists recent workouts as selectable inline buttons.
 */
@Component
public class TrainingCommandHandler implements CommandHandler {

    static final String COMMAND = "/training";
    private static final int RECENT_LIMIT = 10;

    private final WorkoutService workoutService;
    private final WorkoutFormatter workoutFormatter;
    private final TelegramGateway gateway;

    public TrainingCommandHandler(WorkoutService workoutService,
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
    public void handle(Message message, String arguments, long telegramUserId) {
        long chatId = message.getChat().getId();
        List<WorkoutSummary> recent = workoutService.listRecent(telegramUserId, RECENT_LIMIT);
        if (recent.isEmpty()) {
            gateway.sendText(chatId, "No workouts yet.\n\nSend your first workout as plain text, e.g.:\n\n"
                    + "Bench press\n80 x 10\n80 x 8");
            return;
        }

        String text = "Recent workouts:\n\n" + recent.stream()
                .map(summary -> "\u2022 " + workoutFormatter.formatDate(summary.performedAt())
                        + " \u2014 " + String.join(", ", summary.exerciseNames()))
                .collect(Collectors.joining("\n"));

        List<List<InlineButton>> buttons = recent.stream()
                .map(summary -> List.of(new InlineButton(
                        workoutFormatter.formatDate(summary.performedAt()) + " \u2014 "
                                + firstExercise(summary),
                        "open:" + summary.id())))
                .toList();

        gateway.sendTextWithKeyboard(chatId, text, buttons);
    }

    private String firstExercise(WorkoutSummary summary) {
        List<String> names = summary.exerciseNames();
        if (names.isEmpty()) {
            return "?";
        }
        String joined = String.join(", ", names);
        return joined.length() <= 40 ? joined : joined.substring(0, 37) + "...";
    }
}
