package com.example.gymtracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.telegram.telegrambots.meta.generics.TelegramClient;

/**
 * Verifies that the application context starts without a Telegram bot token
 * (the Telegram beans are deactivated) and that the SQLite schema initialises.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/gym-context-test.db",
        "spring.sql.init.mode=always",
        "telegram.allowed-user-ids=42,99"
})
class GymTrackerApplicationTests {

    @MockitoBean
    private TelegramClient telegramClient;

    @Test
    void contextLoads() {
    }

}