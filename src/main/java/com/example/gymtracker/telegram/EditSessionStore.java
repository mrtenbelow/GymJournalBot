package com.example.gymtracker.telegram;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks pending "edit workout" sessions with a composite key of chat ID + Telegram user ID.
 *
 * <p>Kept in memory — for a single-user bot it survives only until the application restarts,
 * which is acceptable for an editing flow.
 */
@Component
public class EditSessionStore {

    private final Map<EditSessionKey, Long> pendingEdits = new ConcurrentHashMap<>();

    public void start(long chatId, long telegramUserId, long workoutId) {
        pendingEdits.put(new EditSessionKey(chatId, telegramUserId), workoutId);
    }

    public Optional<Long> get(long chatId, long telegramUserId) {
        return Optional.ofNullable(pendingEdits.get(new EditSessionKey(chatId, telegramUserId)));
    }

    public void clear(long chatId, long telegramUserId) {
        pendingEdits.remove(new EditSessionKey(chatId, telegramUserId));
    }

    public record EditSessionKey(long chatId, long telegramUserId) {}
}
