package com.example.gymtracker.telegram;

import com.example.gymtracker.comparison.ComparisonResult;
import com.example.gymtracker.comparison.ExerciseComparison;
import com.example.gymtracker.comparison.WorkoutComparisonService;
import com.example.gymtracker.config.TelegramAccessService;
import com.example.gymtracker.config.TelegramProperties;
import com.example.gymtracker.parser.ParsedWorkout;
import com.example.gymtracker.parser.WorkoutParser;
import com.example.gymtracker.telegram.command.CommandHandler;
import com.example.gymtracker.telegram.command.ExerciseCommandHandler;
import com.example.gymtracker.telegram.command.TrainingCommandHandler;
import com.example.gymtracker.telegram.formatter.ComparisonFormatter;
import com.example.gymtracker.telegram.formatter.WorkoutFormatter;
import com.example.gymtracker.workout.application.WorkoutService;
import com.example.gymtracker.workout.domain.ExerciseHistoryEntry;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.domain.WorkoutSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.chat.Chat;
import org.telegram.telegrambots.meta.api.objects.message.Message;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelegramUpdateHandlerTest {

    private static final long CHAT_ID = 100L;
    private static final long USER_ID = 42L;
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 9, 3, 14, 0);

    private WorkoutService workoutService;
    private WorkoutComparisonService comparisonService;
    private TelegramGateway gateway;
    private TelegramUpdateHandler handler;

    private final WorkoutParser parser = new WorkoutParser();
    private final WorkoutFormatter workoutFormatter = new WorkoutFormatter();
    private final ComparisonFormatter comparisonFormatter = new ComparisonFormatter(workoutFormatter);

    @BeforeEach
    void setUp() {
        workoutService = mock(WorkoutService.class);
        comparisonService = mock(WorkoutComparisonService.class);
        gateway = mock(TelegramGateway.class);
        TelegramProperties properties = new TelegramProperties();
        properties.setAllowedUserIds(List.of(42L, 99L));
        TelegramAccessService accessService = new TelegramAccessService(properties);
        Clock clock = Clock.fixed(Instant.parse("2026-09-03T10:00:00Z"), ZoneOffset.UTC);

        List<CommandHandler> commandHandlers = List.of(
                new TrainingCommandHandler(workoutService, workoutFormatter, gateway),
                new ExerciseCommandHandler(workoutService, workoutFormatter, gateway));

        handler = new TelegramUpdateHandler(parser, workoutService, comparisonService,
                workoutFormatter, comparisonFormatter, new EditSessionStore(clock), commandHandlers,
                accessService, gateway, clock);
    }

    @Test
    void ordinaryTextIsParsedSavedAndAnswered() {
        WorkoutDetails details = details(DATE);
        when(workoutService.create(anyLong(), any(ParsedWorkout.class), any())).thenReturn(details);
        when(comparisonService.compare(anyLong(), any())).thenReturn(comparison(details));

        handler.handle(updateWithMessage("Bench press\n80 x 10", 1_756_310_000));

        verify(workoutService).create(eq(USER_ID), any(ParsedWorkout.class), any());
        verify(gateway).sendText(eq(CHAT_ID), argThat(text -> text.contains("Workout saved.")
                && text.contains("Bench press") && text.contains("80 x 10")));
    }

    @Test
    void invalidTextIsReturnedAndNothingIsSaved() {
        handler.handle(updateWithMessage("Bench press\n80 x alien", 1));

        verify(workoutService, never()).create(anyLong(), any(), any());
        verify(gateway).sendText(eq(CHAT_ID), argThat(text -> text.contains("Could not parse set")));
    }

    @Test
    void startCommandShowsHelp() {
        handler.handle(updateWithMessage("/start", 1));

        verify(gateway).sendText(eq(CHAT_ID), argThat(text -> text.contains("Gym Tracker Bot")));
    }

    @Test
    void trainingShowsRecentWorkoutsAsButtons() {
        when(workoutService.listRecent(eq(USER_ID), anyInt())).thenReturn(List.of(
                new WorkoutSummary(3L, DATE, List.of("Bench press", "Pull-ups"))));

        handler.handle(updateWithMessage("/training", 1));

        verify(gateway).sendTextWithKeyboard(eq(CHAT_ID),
                argThat(text -> text.contains("03.09.2026") && text.contains("Bench press")),
                argThat(buttons -> buttons.size() == 1
                        && buttons.get(0).get(0).callbackData().equals("open:3")));
    }

    @Test
    void exerciseCommandShowsHistory() {
        when(workoutService.exerciseHistory(eq(USER_ID), anyString())).thenReturn(List.of(
                new ExerciseHistoryEntry(DATE, List.of(set(new BigDecimal("80"), 10)))));

        handler.handle(updateWithMessage("/exercise Bench", 1));

        verify(gateway).sendText(eq(CHAT_ID),
                argThat(text -> text.contains("Bench") && text.contains("history")));
    }

    @Test
    void openCallbackShowsWorkoutWithEditAndDeleteButtons() {
        when(workoutService.findById(eq(USER_ID), anyLong())).thenReturn(Optional.of(details(DATE)));

        handler.handle(callbackUpdate("cq1", "open:5"));

        verify(gateway).answerCallbackQuery("cq1");
        verify(gateway).sendTextWithKeyboard(eq(CHAT_ID),
                argThat(text -> text.contains("Bench press")),
                argThat(buttons -> {
                    List<InlineButton> row = buttons.get(0);
                    return row.get(0).text().equals("Edit") && row.get(1).text().equals("Delete");
                }));
    }

    @Test
    void editCallbackStartsEditFlowAndNextTextReplacesWorkout() {
        WorkoutDetails details = details(DATE);
        when(workoutService.findById(eq(USER_ID), anyLong())).thenReturn(Optional.of(details));

        handler.handle(callbackUpdate("cq2", "edit:2"));

        verify(gateway).sendText(eq(CHAT_ID),
                argThat(text -> text.contains("Send the corrected workout")
                        && text.contains("03.09.2026")));

        WorkoutDetails updated = details(LocalDateTime.of(2026, 9, 4, 10, 0));
        when(workoutService.update(eq(USER_ID), eq(2L), any(ParsedWorkout.class))).thenReturn(updated);
        when(comparisonService.compare(eq(USER_ID), any())).thenReturn(comparison(updated));

        handler.handle(updateWithMessage("Incline press\n60 x 8", 2_000_000_000));

        verify(workoutService).update(eq(USER_ID), eq(2L), any(ParsedWorkout.class));
        verify(gateway).sendText(eq(CHAT_ID), argThat(text -> text.contains("Workout updated.")));
    }

    @Test
    void deleteCallbackAsksForConfirmationAndConfirmDeletes() {
        WorkoutDetails details = details(DATE);
        when(workoutService.findById(eq(USER_ID), anyLong())).thenReturn(Optional.of(details));

        handler.handle(callbackUpdate("cq3", "delete:2"));

        verify(gateway).sendTextWithKeyboard(eq(CHAT_ID),
                argThat(text -> text.contains("Delete workout from 03.09.2026?")),
                argThat(buttons -> buttons.get(0).get(0).callbackData().equals("confirm_delete:2")));

        handler.handle(callbackUpdate("cq4", "confirm_delete:2"));

        verify(workoutService).delete(eq(USER_ID), eq(2L));
        verify(gateway).sendText(eq(CHAT_ID), argThat(text -> text.contains("deleted")));
    }

    @Test
    void cancelDeleteDoesNotDelete() {
        handler.handle(callbackUpdate("cq5", "cancel_delete:2"));

        verify(workoutService, never()).delete(anyLong(), anyLong());
        verify(gateway).sendText(eq(CHAT_ID), argThat(text -> text.contains("Deletion cancelled.")));
    }

    @Test
    void callbacksAreAlwaysAnswered() {
        when(workoutService.findById(eq(USER_ID), anyLong())).thenReturn(Optional.of(details(DATE)));

        handler.handle(callbackUpdate("cq6", "edit:2"));
        handler.handle(callbackUpdate("cq7", "delete:2"));

        verify(gateway, times(2)).answerCallbackQuery(anyString());
    }

    @Test
    void unauthorizedUserIsIgnored() {
        TelegramProperties properties = new TelegramProperties();
        properties.setAllowedUserIds(List.of(42L, 99L));
        TelegramAccessService accessService = new TelegramAccessService(properties);
        TelegramUpdateHandler restricted = new TelegramUpdateHandler(parser, workoutService,
                comparisonService, workoutFormatter, comparisonFormatter,
                new EditSessionStore(Clock.systemDefaultZone()),
                List.of(), accessService, gateway, Clock.systemDefaultZone());

        Update update = new Update();
        update.setMessage(message(CHAT_ID, 999L, "Bench press\n80 x 10", 1));
        restricted.handle(update);

        verify(workoutService, never()).create(anyLong(), any(), any());
        verify(gateway, never()).sendText(anyLong(), anyString());
    }

    @Test
    void whitelistedUserIsProcessedNormally() {
        TelegramProperties properties = new TelegramProperties();
        properties.setAllowedUserIds(List.of(42L, 99L));
        TelegramAccessService accessService = new TelegramAccessService(properties);
        TelegramUpdateHandler restricted = new TelegramUpdateHandler(parser, workoutService,
                comparisonService, workoutFormatter, comparisonFormatter,
                new EditSessionStore(Clock.systemDefaultZone()),
                List.of(), accessService, gateway, Clock.systemDefaultZone());

        WorkoutDetails details = details(DATE);
        when(workoutService.create(anyLong(), any(), any())).thenReturn(details);
        when(comparisonService.compare(anyLong(), any())).thenReturn(comparison(details));

        restricted.handle(updateWithMessage("Bench press\n80 x 10", 1));

        verify(workoutService).create(anyLong(), any(), any());
    }

    private Update updateWithMessage(String text, int date) {
        Update update = new Update();
        update.setMessage(message(CHAT_ID, USER_ID, text, date));
        return update;
    }

    private Update callbackUpdate(String callbackId, String data) {
        Update update = new Update();
        CallbackQuery query = new CallbackQuery();
        query.setId(callbackId);
        query.setData(data);
        query.setFrom(User.builder().id(USER_ID).firstName("tester").isBot(false).build());
        query.setMessage(message(CHAT_ID, USER_ID, "", 1));
        update.setCallbackQuery(query);
        return update;
    }

    private Message message(long chatId, long userId, String text, Integer date) {
        Message message = new Message();
        message.setMessageId(1);
        Chat chat = Chat.builder().id(chatId).type("private").build();
        message.setChat(chat);
        User user = User.builder().id(userId).firstName("tester").isBot(false).build();
        message.setFrom(user);
        message.setText(text);
        message.setDate(date);
        return message;
    }

    private WorkoutDetails details(LocalDateTime date) {
        Workout workout = new Workout(1L, USER_ID, date, "# test", date, date);
        return new WorkoutDetails(workout, List.of(
                new WorkoutDetails.ExerciseDetails("Bench press",
                        List.of(set(new BigDecimal("80"), 10)))));
    }

    private ComparisonResult comparison(WorkoutDetails details) {
        return new ComparisonResult(details, List.of(
                new ExerciseComparison("Bench press",
                        details.exercises().get(0).sets(), null, List.of())));
    }

    private WorkoutSet set(BigDecimal weight, int reps) {
        return new WorkoutSet(1L, 1L, 0, weight, false, reps);
    }
}
