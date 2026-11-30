package com.example.gymtracker.config;

import com.example.gymtracker.comparison.WorkoutComparisonService;
import com.example.gymtracker.config.TelegramProperties;
import com.example.gymtracker.parser.WorkoutParser;
import com.example.gymtracker.telegram.*;
import com.example.gymtracker.telegram.command.CommandHandler;
import com.example.gymtracker.telegram.formatter.ComparisonFormatter;
import com.example.gymtracker.telegram.formatter.WorkoutFormatter;
import com.example.gymtracker.workout.application.WorkoutService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.BotSession;
import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.time.Clock;
import java.util.List;

@Configuration
public class TelegramBotConfig {

    @Bean
    public TelegramClient telegramClient(TelegramProperties properties) {
        String token = properties.getBotToken();
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(
                    "Telegram bot token is required. " +
                            "Set 'telegram.bot-token' in application.properties or TELEGRAM_BOT_TOKEN env variable."
            );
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
            TelegramProperties properties,
            TelegramGateway telegramGateway,
            Clock clock) {
        return new TelegramUpdateHandler(
                parser, workoutService, comparisonService,
                workoutFormatter, comparisonFormatter, editSessionStore,
                commandHandlers, properties, telegramGateway, clock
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
    public BotSession botSession(
            TelegramBotsLongPollingApplication longPollingApplication,
            GymTrackerBot gymTrackerBot,
            TelegramProperties properties) {
        try {
            return longPollingApplication.registerBot(
                    properties.getBotToken(),
                    gymTrackerBot
            );
        } catch (TelegramApiException e) {
            throw new IllegalStateException("Failed to register Telegram bot", e);
        }
    }
}