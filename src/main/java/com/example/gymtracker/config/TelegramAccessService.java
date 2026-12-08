package com.example.gymtracker.config;

import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Checks whether a Telegram user ID is in the configured allowlist.
 *
 * <p>This is a pure function component with no business logic, database access,
 * or username-based lookups. It only holds an immutable set of allowed numeric IDs.
 */
@Component
public class TelegramAccessService {

    private final Set<Long> allowedUserIds;

    public TelegramAccessService(TelegramProperties properties) {
        this.allowedUserIds = properties.getAllowedUserIdsSet();
    }

    /**
     * Returns {@code true} if the given Telegram user ID is in the allowlist.
     */
    public boolean isAllowed(long telegramUserId) {
        return allowedUserIds.contains(telegramUserId);
    }

    /**
     * Returns the number of allowed users (useful for validation assertions).
     */
    public int size() {
        return allowedUserIds.size();
    }
}
