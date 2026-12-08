package com.example.gymtracker.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.bind.BindResult;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates Telegram configuration at startup and ensures fail-fast behavior.
 *
 * <p>Exactly two positive, unique Telegram user IDs must be configured.
 * An empty, missing, malformed, or duplicate list causes the application to fail to start.
 */
@Configuration
public class TelegramConfigValidator {

    private static final Logger log = LoggerFactory.getLogger(TelegramConfigValidator.class);

    private final TelegramProperties telegramProperties;

    public TelegramConfigValidator(TelegramProperties telegramProperties) {
        this.telegramProperties = telegramProperties;
    }

    @PostConstruct
    public void validate() {
        List<Long> allowedUserIds = telegramProperties.getAllowedUserIds();

        if (allowedUserIds == null || allowedUserIds.isEmpty()) {
            throw new IllegalStateException(
                    "Telegram configuration error: 'telegram.allowed-user-ids' must contain exactly 2 user IDs. " +
                            "Set TELEGRAM_ALLOWED_USER_IDS=111111111,222222222 environment variable.");
        }

        if (allowedUserIds.size() != 2) {
            throw new IllegalStateException(
                    "Telegram configuration error: 'telegram.allowed-user-ids' must contain exactly 2 user IDs, got " +
                            allowedUserIds.size() + ". Set TELEGRAM_ALLOWED_USER_IDS=111111111,222222222 environment variable.");
        }

        Set<Long> uniqueIds = allowedUserIds.stream().collect(Collectors.toSet());
        if (uniqueIds.size() != 2) {
            throw new IllegalStateException(
                    "Telegram configuration error: 'telegram.allowed-user-ids' must contain 2 unique IDs, got duplicates: " +
                            allowedUserIds);
        }

        for (Long id : allowedUserIds) {
            if (id == null || id <= 0) {
                throw new IllegalStateException(
                        "Telegram configuration error: all allowed user IDs must be positive integers, got: " + id);
            }
        }

        log.info("Telegram allowlist validated: {} allowed user IDs configured", allowedUserIds);
    }

    @Bean
    public MethodValidationPostProcessor methodValidationPostProcessor() {
        return new MethodValidationPostProcessor();
    }
}
