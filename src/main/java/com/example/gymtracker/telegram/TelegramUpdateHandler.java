package com.example.gymtracker.telegram;

import com.example.gymtracker.comparison.ComparisonResult;
import com.example.gymtracker.comparison.WorkoutComparisonService;
import com.example.gymtracker.config.TelegramAccessService;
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
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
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
            🏋️ Gym Tracker Bot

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
    private final TelegramAccessService telegramAccessService;
    private final TelegramGateway gateway;
    private final Clock clock;

    public TelegramUpdateHandler(WorkoutParser parser,
                                 WorkoutService workoutService,
                                 WorkoutComparisonService comparisonService,
                                 WorkoutFormatter workoutFormatter,
                                 ComparisonFormatter comparisonFormatter,
                                 EditSessionStore editSessionStore,
                                 List<CommandHandler> commandHandlers,
                                 TelegramAccessService telegramAccessService,
                                 TelegramGateway gateway,
                                 Clock clock) {
        this.parser = parser;
        this.workoutService = workoutService;
        this.comparisonService = comparisonService;
        this.workoutFormatter = workoutFormatter;
        this.comparisonFormatter = comparisonFormatter;
        this.editSessionStore = editSessionStore;
        this.commandHandlers = commandHandlers;
        this.telegramAccessService = telegramAccessService;
        this.gateway = gateway;
        this.clock = clock;
    }

    public void handle(Update update) {
        try {
            if (update == null) {
                return;
            }

            Long telegramUserId = extractTelegramUserId(update);
            if (telegramUserId == null) {
                log.warn("Update has no sender; ignoring");
                return;
            }

            if (!telegramAccessService.isAllowed(telegramUserId)) {
                log.info("Ignoring update from unauthorized Telegram user {}", telegramUserId);
                return;
            }

            if (update.hasCallbackQuery()) {
                handleCallback(update.getCallbackQuery(), telegramUserId);
            } else if (update.hasMessage()) {
                Message message = update.getMessage();
                if (message != null && message.getText() != null) {
                    handleMessage(message, telegramUserId);
                }
            }
        } catch (Exception e) {
            log.error("Unhandled error while processing update", e);
        }
    }

    private Long extractTelegramUserId(Update update) {
        if (update.hasMessage() && update.getMessage() != null && update.getMessage().getFrom() != null) {
            return update.getMessage().getFrom().getId();
        }
        if (update.hasCallbackQuery() && update.getCallbackQuery().getFrom() != null) {
            return update.getCallbackQuery().getFrom().getId();
        }
        return null;
    }

    private void handleMessage(Message message, long telegramUserId) {
        if (!"private".equals(message.getChat().getType())) {
            return;
        }
        long chatId = message.getChat().getId();
        try {
            String text = message.getText();
            if (text.startsWith("/")) {
                handleCommand(message, telegramUserId);
            } else {
                handleWorkoutText(message, chatId, telegramUserId, text);
            }
        } catch (WorkoutParseException e) {
            gateway.sendText(chatId, e.getMessage());
        } catch (Exception e) {
            log.error("Error while processing message from chat {}", chatId, e);
            gateway.sendText(chatId, "Something went wrong. Please try again.");
        }
    }

    private void handleWorkoutText(Message message, long chatId, long telegramUserId, String text) {
        ParsedWorkout parsed = parser.parse(text);
        Optional<Long> pendingEdit = editSessionStore.get(chatId, telegramUserId);

        if (pendingEdit.isPresent()) {
            WorkoutDetails updated = workoutService.update(telegramUserId, pendingEdit.get(), parsed);
            editSessionStore.clear(chatId, telegramUserId);
            ComparisonResult comparison = comparisonService.compare(telegramUserId, updated);
            gateway.sendText(chatId, comparisonFormatter.formatEdited(updated, comparison));
            return;
        }

        LocalDate workoutDate = parsed.workoutDate();
        if (workoutDate != null) {
            workoutDate = workoutDate.atStartOfDay().atZone(ZoneId.systemDefault()).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        WorkoutDetails created = workoutService.create(telegramUserId, parsed, workoutDate);
        ComparisonResult comparison = comparisonService.compare(telegramUserId, created);
        gateway.sendText(chatId, comparisonFormatter.formatSaved(created, comparison));
    }

    private void handleCommand(Message message, long telegramUserId) {
        long chatId = message.getChat().getId();
        String text = message.getText();
        String[] parts = text.split("\\s+", 2);
        String command = stripBotSuffix(parts[0]);
        String arguments = parts.length > 1 ? parts[1] : "";

        log.info("Command: '{}', arguments: '{}', handlers count: {}",
                command, arguments, commandHandlers.size());

        editSessionStore.clear(chatId, telegramUserId);

        if ("/start".equals(command) || "/help".equals(command)) {
            gateway.sendText(chatId, HELP_TEXT);
            return;
        }
        if ("/cancel".equals(command)) {
            boolean wasActive = editSessionStore.clear(chatId, telegramUserId);
            gateway.sendText(chatId, wasActive ? "Editing cancelled." : "No active editing session.");
            return;
        }
        for (CommandHandler handler : commandHandlers) {
            if (handler.supports(command)) {
                handler.handle(message, arguments.strip(), telegramUserId);
                return;
            }
        }
        gateway.sendText(chatId, "Unknown command.\n\n" + HELP_TEXT);
    }

    private void handleCallback(CallbackQuery callbackQuery, long telegramUserId) {
        try {
            if (!"private".equals(callbackQuery.getMessage().getChat().getType())) {
                return;
            }
        } catch (Exception e) {
            return;
        }
        long chatId = callbackChatId(callbackQuery);
        answerCallback(callbackQuery);

        String data = callbackQuery.getData();
        if (data == null) {
            return;
        }

        CallbackData parsed = parseCallbackData(data);
        if (parsed == null) {
            return;
        }

        try {
            switch (parsed.action()) {
                case "open" -> handleOpen(chatId, telegramUserId, parsed.workoutId());
                case "edit" -> handleEdit(chatId, telegramUserId, parsed.workoutId());
                case "delete" -> handleDelete(chatId, telegramUserId, parsed.workoutId());
                case "confirm_delete" -> handleConfirmDelete(chatId, telegramUserId, parsed.workoutId());
                case "cancel_delete" -> gateway.sendText(chatId, "Deletion cancelled.");
                default -> log.warn("Unknown callback action {}", parsed.action());
            }
        } catch (WorkoutNotFoundException e) {
            gateway.sendText(chatId, "Workout not found (it may have been deleted).");
        } catch (Exception e) {
            log.error("Error while processing callback from chat {}", chatId, e);
            gateway.sendText(chatId, "Something went wrong. Please try again.");
        }
    }

    private void handleOpen(long chatId, long telegramUserId, long workoutId) {
        Optional<WorkoutDetails> details = workoutService.findById(telegramUserId, workoutId);
        if (details.isEmpty()) {
            gateway.sendText(chatId, "Workout not found (it may have been deleted).");
            return;
        }
        List<List<InlineButton>> buttons = List.of(List.of(
                new InlineButton("Edit", "edit:" + workoutId),
                new InlineButton("Delete", "delete:" + workoutId)));
        gateway.sendTextWithKeyboard(chatId, workoutFormatter.formatFull(details.get()), buttons);
    }

    private void handleEdit(long chatId, long telegramUserId, long workoutId) {
        WorkoutDetails details = workoutService.findById(telegramUserId, workoutId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        editSessionStore.start(chatId, telegramUserId, workoutId);
        gateway.sendText(chatId, "Send the corrected workout in the same format.\n"
                + "The original date ("
                + workoutFormatter.formatDate(details.workout().getPerformedAt())
                + ") will be preserved.");
    }

    private void handleDelete(long chatId, long telegramUserId, long workoutId) {
        WorkoutDetails details = workoutService.findById(telegramUserId, workoutId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        String date = workoutFormatter.formatDate(details.workout().getPerformedAt());
        List<List<InlineButton>> buttons = List.of(List.of(
                new InlineButton("Yes, delete", "confirm_delete:" + workoutId),
                new InlineButton("Cancel", "cancel_delete:" + workoutId)));
        gateway.sendTextWithKeyboard(chatId, "Delete workout from " + date + "?", buttons);
    }

    private void handleConfirmDelete(long chatId, long telegramUserId, long workoutId) {
        WorkoutDetails details = workoutService.findById(telegramUserId, workoutId)
                .orElseThrow(() -> new WorkoutNotFoundException(workoutId));
        String date = workoutFormatter.formatDate(details.workout().getPerformedAt());
        workoutService.delete(telegramUserId, workoutId);
        gateway.sendText(chatId, "Workout from " + date + " deleted.");
    }

    private void answerCallback(CallbackQuery callbackQuery) {
        try {
            gateway.answerCallbackQuery(callbackQuery.getId());
        } catch (Exception e) {
            log.warn("Failed to answer callback query {}", callbackQuery.getId(), e);
        }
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

    /**
     * Parses callback data in the format "action:workoutId".
     * Returns null if the format is invalid.
     */
    private CallbackData parseCallbackData(String data) {
        if (data == null) return null;
        String[] parts = data.split(":", 2);
        if (parts.length < 2) return null;

        String action = parts[0];
        long workoutId;
        try {
            workoutId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            log.warn("Invalid workoutId in callback data: {}", data);
            return null;
        }
        if (workoutId <= 0) {
            log.warn("Negative workoutId in callback data: {}", data);
            return null;
        }
        return new CallbackData(action, workoutId);
    }

    private record CallbackData(String action, long workoutId) {}
}
