package com.example.gymtracker.config;

import com.example.gymtracker.comparison.WorkoutComparisonService;
import com.example.gymtracker.parser.WorkoutParser;
import com.example.gymtracker.telegram.*;
import com.example.gymtracker.telegram.command.CommandHandler;
import com.example.gymtracker.telegram.formatter.ComparisonFormatter;
import com.example.gymtracker.telegram.formatter.WorkoutFormatter;
import com.example.gymtracker.workout.application.WorkoutService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.BotSession;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.time.Clock;
import java.util.List;

@Configuration
public class TelegramBotConfig {

    private final String botToken;

    public TelegramBotConfig(@Value("${telegram.bot-token:}") String botToken) {
        this.botToken = botToken;
    }

    @Bean
    public TelegramClient telegramClient(TelegramProperties properties) {
        String token = this.botToken;
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(
                    "Telegram bot token is not configured. Set TELEGRAM_BOT_TOKEN environment variable.");
        }
        return new OkHttpTelegramClient(token);
    }

    @Bean
    public TelegramGateway telegramGateway(TelegramClient telegramClient) {
        return new TelegramGatewayImpl(telegramClient);
    }

    @Bean
    public TelegramUpdateHandler telegramUpdateHandler(
            WorkoutParser parser,
            WorkoutService workoutService,
            WorkoutComparisonService comparisonService,
            WorkoutFormatter workoutFormatter,
            ComparisonFormatter comparisonFormatter,
            EditSessionStore editSessionStore,
            List<CommandHandler> commandHandlers,
            TelegramAccessService telegramAccessService,
            TelegramGateway telegramGateway,
            Clock clock) {
        return new TelegramUpdateHandler(
                parser, workoutService, comparisonService,
                workoutFormatter, comparisonFormatter, editSessionStore,
                commandHandlers, telegramAccessService, telegramGateway, clock
        );
    }

    @Bean
    public GymTrackerBot gymTrackerBot(TelegramUpdateHandler handler) {
        return new GymTrackerBot(handler);
    }

    @Bean(destroyMethod = "close")
    public TelegramBotsLongPollingApplication longPollingApplication() {
        return new TelegramBotsLongPollingApplication();
    }

    @Bean
    @DependsOn("databaseMigrationRunner")
    public BotSession botSession(
            TelegramBotsLongPollingApplication longPollingApplication,
            GymTrackerBot gymTrackerBot) {
        // Only register the bot if a real token is configured.
        // In test contexts the token is empty, so skip registration.
        if (botToken == null || botToken.isBlank()) {
            return null;
        }
        try {
            return longPollingApplication.registerBot(botToken, gymTrackerBot);
        } catch (TelegramApiException e) {
            throw new IllegalStateException("Failed to register Telegram bot", e);
        }
    }
}
