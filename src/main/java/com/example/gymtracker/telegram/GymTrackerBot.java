package com.example.gymtracker.telegram;

import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.objects.Update;

/**
 * Entry point for Telegram long-polling updates. Defer everything to the handler.
 */
public class GymTrackerBot implements LongPollingSingleThreadUpdateConsumer {

    private final TelegramUpdateHandler handler;

    public GymTrackerBot(TelegramUpdateHandler handler) {
        this.handler = handler;
    }

    @Override
    public void consume(Update update) {
        handler.handle(update);
    }
}