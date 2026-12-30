package com.careerforge.chatbot;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class TelegramPollingRunner {
    private static final Logger log = LoggerFactory.getLogger(TelegramPollingRunner.class);

    private final TelegramBotService botService;
    private final TelegramWebhookController webhookController;
    private final boolean telegramEnabled;
    private final boolean pollingEnabled;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient restClient;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ExecutorService executor;
    private long lastUpdateId = 0;

    public TelegramPollingRunner(
            TelegramBotService botService,
            TelegramWebhookController webhookController,
            @Value("${app.telegram.enabled:${TELEGRAM_ENABLED:true}}") boolean telegramEnabled,
            @Value("${app.telegram.polling-enabled:${TELEGRAM_POLLING_ENABLED:true}}") boolean pollingEnabled
    ) {
        this.botService = botService;
        this.webhookController = webhookController;
        this.telegramEnabled = telegramEnabled;
        this.pollingEnabled = pollingEnabled;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(35));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @PostConstruct
    public void start() {
        if (!telegramEnabled) {
            log.info("Telegram bot integration is disabled (TELEGRAM_ENABLED=false).");
            return;
        }
        if (!pollingEnabled) {
            log.info("Telegram Long-Polling is disabled (Webhook mode active at POST /webhooks/telegram).");
            return;
        }
        if (!botService.isConfigured()) {
            log.warn("Telegram Long-Polling cannot start because TELEGRAM_BOT_TOKEN is not configured.");
            return;
        }

        running.set(true);
        executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "telegram-long-poller");
            t.setDaemon(true);
            return t;
        });
        executor.submit(this::pollLoop);
        log.info("Telegram Long-Polling started successfully!");
    }

    private void pollLoop() {
        String token = botService.getToken();
        try {
            restClient.get()
                    .uri("https://api.telegram.org/bot" + token + "/deleteWebhook")
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Could not delete existing webhook before polling: {}", e.getMessage());
        }

        while (running.get()) {
            try {
                String url = "https://api.telegram.org/bot" + token
                        + "/getUpdates?timeout=20&offset=" + (lastUpdateId + 1);
                String body = restClient.get().uri(url).retrieve().body(String.class);
                if (body != null) {
                    JsonNode root = objectMapper.readTree(body);
                    if (root.path("ok").asBoolean(false)) {
                        JsonNode results = root.path("result");
                        if (results.isArray()) {
                            for (JsonNode updateNode : results) {
                                long updateId = updateNode.path("update_id").asLong(0);
                                if (updateId > lastUpdateId) {
                                    lastUpdateId = updateId;
                                }
                                Map<String, Object> updateMap = objectMapper.convertValue(
                                        updateNode, new TypeReference<Map<String, Object>>() {}
                                );
                                webhookController.update(updateMap);
                            }
                        }
                    }
                }
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() == 409) {
                    log.warn("Telegram getUpdates returned 409 Conflict (another instance or webhook is active for this bot). Retrying in 10s.");
                    sleepQuietly(10000);
                } else {
                    log.warn("Telegram polling HTTP {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
                    sleepQuietly(3000);
                }
            } catch (Exception e) {
                log.debug("Polling cycle warning: {}", e.getMessage());
                sleepQuietly(3000);
            }
        }
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
