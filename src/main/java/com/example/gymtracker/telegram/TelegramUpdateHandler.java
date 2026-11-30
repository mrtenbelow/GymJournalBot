package com.example.gymtracker.telegram;

import com.example.gymtracker.comparison.ComparisonResult;
import com.example.gymtracker.comparison.WorkoutComparisonService;
import com.example.gymtracker.config.TelegramProperties;
import com.example.gymtracker.parser.ParsedWorkout;
import com.example.gymtracker.parser.WorkoutParseException;
import com.example.gymtracker.parser.WorkoutParser;
import com.example.gymtracker.telegram.command.CommandHandler;
import com.example.gymtracker.telegram.formatter.ComparisonFormatter;
import com.example.gymtracker.telegram.formatter.WorkoutFormatter;
import com.example.gymtracker.workout.application.WorkoutNotFoundException;
import com.example.gymtracker.workout.application.WorkoutService;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Routes Telegram updates to the right flow:
 * <ul>
 *   <li>ordinary text -&gt; parse &amp; save workout (or finish a pending edit)</li>
 *   <li>commands ({@code /start}, {@code /training}, {@code /exercise}) -&gt; command handlers</li>
 *   <li>inline-button callbacks -&gt; open / edit / delete flows</li>
 * </ul>
 *
 * <p>There is no Telegram API wiring here; everything goes through the
 * {@link TelegramGateway} abstraction, which keeps this class fully unit-testable.
 */
public class TelegramUpdateHandler {

    private static final Logger log = LoggerFactory.getLogger(TelegramUpdateHandler.class);

    private static final String HELP_TEXT = """
            \uD83C\uDFCB\uFE0F Gym Tracker Bot

            Send a workout as plain text and it is saved automatically:

            Bench press
            80 x 10
            80 x 8

            Pull-ups
            bw x 10

            # optional comment

            Commands:
            /training       — recent workouts
            /exercise NAME  — history of an exercise
            /help           — this message
            """;

    private final WorkoutParser parser;
    private final WorkoutService workoutService;
    private final WorkoutComparisonService comparisonService;
    private final WorkoutFormatter workoutFormatter;
    private final ComparisonFormatter comparisonFormatter;
    private final EditSessionStore editSessionStore;
    private final List<CommandHandler> commandHandlers;
    private final TelegramProperties properties;
    private final TelegramGateway gateway;
    private final Clock clock;

    public TelegramUpdateHandler(WorkoutParser parser,
                                 WorkoutService workoutService,
                                 WorkoutComparisonService comparisonService,
                                 WorkoutFormatter workoutFormatter,
                                 ComparisonFormatter comparisonFormatter,
                                 EditSessionStore editSessionStore,
                                 List<CommandHandler> commandHandlers,
                                 TelegramProperties properties,
                                 TelegramGateway gateway,
                                 Clock clock) {
        this.parser = parser;
        this.workoutService = workoutService;
        this.comparisonService = comparisonService;
        this.workoutFormatter = workoutFormatter;
        this.comparisonFormatter = comparisonFormatter;
        this.editSessionStore = editSessionStore;
        this.commandHandlers = commandHandlers;
        this.properties = properties;
        this.gateway = gateway;
        this.clock = clock;
    }
public void handle(Update update) {
        try {
            if (update == null) {
                return;
            }
            if (update.hasCallbackQuery()) {
                handleCallback(update.getCallbackQuery());
            } else if (update.hasMessage()) {
                Message message = update.getMessage();
                if (message != null && message.getText() != null) {
                    handleMessage(message);
                }
            }
        } catch (Exception e) {
            log.error("Unhandled error while processing update", e);
        }
    }

    private void handleMessage(Message message) {
        Long chatId = message.getChat().getId();
        if (!isAllowed(message)) {
            log.info("Ignoring message from blocked user {}",
                    message.getFrom() == null ? "?" : message.getFrom().getId());
            return;
        }
        try {
            String text = message.getText();
            if (text.startsWith("/")) {
                handleCommand(message);
            } else {
                handleWorkoutText(message, chatId, text);
            }
        } catch (WorkoutParseException e) {
            gateway.sendText(chatId, e.getMessage());
        } catch (Exception e) {
            log.error("Error while processing message from chat {}", chatId, e);
            gateway.sendText(chatId, "Something went wrong. Please try again.");
        }
    }

    private void handleWorkoutText(Message message, long chatId, String text) {
        ParsedWorkout parsed = parser.parse(text);
        Optional<Long> pendingEdit = editSessionStore.get(chatId);

        if (pendingEdit.isPresent()) {
            WorkoutDetails updated = workoutService.update(pendingEdit.get(), parsed);
            editSessionStore.clear(chatId);
            ComparisonResult comparison = comparisonService.compare(updated);
            gateway.sendText(chatId, comparisonFormatter.formatEdited(updated, comparison));
            return;
        }

        Instant performedAt = message.getDate() != null
                ? Instant.ofEpochSecond(message.getDate())
                : Instant.now(clock);
        WorkoutDetails created = workoutService.create(parsed, performedAt);
        ComparisonResult comparison = comparisonService.compare(created);
        gateway.sendText(chatId, comparisonFormatter.formatSaved(created, comparison));
    }

    private void handleCommand(Message message) {
        long chatId = message.getChat().getId();
        String text = message.getText();
        String[] parts = text.split("\\s+", 2);
        String command = stripBotSuffix(parts[0]);
        String arguments = parts.length > 1 ? parts[1] : "";

        log.info("Command: '{}', arguments: '{}', handlers count: {}",
                command, arguments, commandHandlers.size());


        editSessionStore.clear(chatId);

        if ("/start".equals(command) || "/help".equals(command)) {
            gateway.sendText(chatId, HELP_TEXT);
            return;
        }
        for (CommandHandler handler : commandHandlers) {
            if (handler.supports(command)) {
                handler.handle(message, arguments.strip());
                return;
            }
        }
        gateway.sendText(chatId, "Unknown command.\n\n" + HELP_TEXT);
    }
private void handleCallback(CallbackQuery callbackQuery) {
        long chatId = callbackChatId(callbackQuery);
        answerCallback(callbackQuery);

        String data = callbackQuery.getData();
        if (data == null) {
            return;
        }
        String[] parts = data.split(":", 3);
        String action = parts[0];
        long workoutId = parts.length > 1 ? parseLong(parts[1], -1) : -1;
        if (workoutId >= 0 && parts.length > 2) {
            chatId = parseLong(parts[2], chatId);
        }

        try {
            switch (action) {
                case "open" -> handleOpen(chatId, workoutId);
                case "edit" -> handleEdit(chatId, workoutId);
                case "delete" -> handleDelete(chatId, workoutId);
                case "confirm_delete" -> handleConfirmDelete(chatId, workoutId);
                case "cancel_delete" -> gateway.sendText(chatId, "Deletion cancelled.");
                default -> log.warn("Unknown callback action {}", action);
            }
        } catch (WorkoutNotFoundException e) {
            gateway.sendText(chatId, "Workout not found (it may have been deleted).");
        } catch (Exception e) {
            log.error("Error while processing callback from chat {}", chatId, e);
            gateway.sendText(chatId, "Something went wrong. Please try again.");
        }
    }

    private void handleOpen(long chatId, long workoutId) {
        Optional<WorkoutDetails> details = workoutService.findById(workoutId);
        if (details.isEmpty()) {
            gateway.sendText(chatId, "Workout not found (it may have been deleted).");
            return;
        }
        List<List<InlineButton>> buttons = List.of(List.of(
                new InlineButton("Edit", "edit:" + workoutId + ":" + chatId),
                new InlineButton("Delete", "delete:" + workoutId + ":" + chatId)));
        gateway.sendTextWithKeyboard(chatId, workoutFormatter.formatFull(details.get()), buttons);
    }

    private void handleEdit(long chatId, long workoutId) {
        WorkoutDetails details = workoutService.findById(workoutId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        editSessionStore.start(chatId, workoutId);
        gateway.sendText(chatId, "Send the corrected workout in the same format.\n"
                + "The original date ("
                + workoutFormatter.formatDate(details.workout().getPerformedAt())
                + ") will be preserved.");
    }

    private void handleDelete(long chatId, long workoutId) {
        WorkoutDetails details = workoutService.findById(workoutId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        String date = workoutFormatter.formatDate(details.workout().getPerformedAt());
        List<List<InlineButton>> buttons = List.of(List.of(
                new InlineButton("Yes, delete", "confirm_delete:" + workoutId + ":" + chatId),
                new InlineButton("Cancel", "cancel_delete:" + workoutId + ":" + chatId)));
        gateway.sendTextWithKeyboard(chatId, "Delete workout from " + date + "?", buttons);
    }

    private void handleConfirmDelete(long chatId, long workoutId) {
        WorkoutDetails details = workoutService.findById(workoutId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        String date = workoutFormatter.formatDate(details.workout().getPerformedAt());
        workoutService.delete(workoutId);
        gateway.sendText(chatId, "Workout from " + date + " deleted.");
    }

    private void answerCallback(CallbackQuery callbackQuery) {
        try {
            gateway.answerCallbackQuery(callbackQuery.getId());
        } catch (Exception e) {
            log.warn("Failed to answer callback query {}", callbackQuery.getId(), e);
        }
    }

    private boolean isAllowed(Message message) {
        Long allowed = properties.getAllowedUserId();
        if (allowed == null) {
            return true;
        }
        return message.getFrom() != null && allowed.equals(message.getFrom().getId());
    }

    private String stripBotSuffix(String command) {
        int atIndex = command.indexOf('@');
        return atIndex > 0 ? command.substring(0, atIndex) : command;
    }

    private long callbackChatId(CallbackQuery callbackQuery) {
        try {
            return callbackQuery.getMessage().getChat().getId();
        } catch (Exception e) {
            return -1;
        }
    }

    private long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}