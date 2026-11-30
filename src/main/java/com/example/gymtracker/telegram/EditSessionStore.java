package com.example.gymtracker.telegram;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks pending "edit workout" sessions: chat id -> id of the workout being edited.
 *
 * <p>Kept in memory — for a single-user bot it survives only until the application restarts,
 * which is acceptable for an editing flow.
 */
@Component
public class EditSessionStore {

    private final Map<Long, Long> pendingEdits = new ConcurrentHashMap<>();

    public void start(long chatId, long workoutId) {
        pendingEdits.put(chatId, workoutId);
    }

    public Optional<Long> get(long chatId) {
        return Optional.ofNullable(pendingEdits.get(chatId));
    }

    public void clear(long chatId) {
        pendingEdits.remove(chatId);
    }
}