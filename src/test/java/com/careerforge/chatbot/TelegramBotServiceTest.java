package com.careerforge.chatbot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TelegramBotServiceTest {

    @Test
    void testInitializationWithValidToken() {
        TelegramBotService service = new TelegramBotService("123456789:ABCDefghIJKlmnoPQRstuvWXyz");
        assertTrue(service.isConfigured());
    }

    @Test
    void testInitializationWithQuotedToken() {
        TelegramBotService service = new TelegramBotService("\"123456789:ABCDefghIJKlmnoPQRstuvWXyz\"");
        assertTrue(service.isConfigured());
    }

    @Test
    void testInitializationWithPrefixedToken() {
        TelegramBotService service = new TelegramBotService("bot 123456789:ABCDefghIJKlmnoPQRstuvWXyz");
        assertTrue(service.isConfigured());
    }

    @Test
    void testInitializationWithNullOrEmptyToken() {
        TelegramBotService nullService = new TelegramBotService(null);
        // If system env variable is not set, configured will be false
        TelegramBotService emptyService = new TelegramBotService("   ");
        // service handles gracefully without throwing exception
    }
}
