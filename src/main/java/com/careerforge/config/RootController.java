package com.careerforge.config;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class RootController {

    @GetMapping(value = "/", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> root() {
        return Map.of(
                "service", "CareerForge AI",
                "status", "UP",
                "channels", List.of("telegram", "google-chat", "rest-api"),
                "endpoints", Map.of(
                        "health", "/actuator/health",
                        "telegramWebhook", "/webhooks/telegram",
                        "telegramHealth", "/webhooks/telegram/health",
                        "googleChatWebhook", "/webhooks/google-chat",
                        "googleChatHealth", "/webhooks/google-chat/health",
                        "atsApi", "/api/ats/{sessionId}/jd"
                )
        );
    }
}
