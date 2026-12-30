package com.careerforge.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * OpenRouter AI Provider — fallback provider using plain REST API calls.
 * OpenRouter provides access to many models (including free router openrouter/free) via an
 * OpenAI-compatible API: https://openrouter.ai/api/v1
 *
 * Configured via:
 *   careerforge.openrouter.api-key  = ${OPENROUTER_API_KEY}
 *   careerforge.openrouter.base-url = https://openrouter.ai/api/v1
 *   careerforge.openrouter.model    = openrouter/free
 */
@Component
public class OpenRouterAiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenRouterAiProvider.class);
    private volatile boolean disabledDueToAuthError = false;

    @Value("${careerforge.openrouter.api-key:OPENROUTER_KEY_NOT_SET}")
    private String apiKey;

    @Value("${careerforge.openrouter.base-url:https://openrouter.ai/api/v1}")
    private String baseUrl;

    @Value("${careerforge.openrouter.model:openrouter/free}")
    private String model;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public OpenRouterAiProvider(ObjectMapper objectMapper) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(25));
        this.restTemplate = new RestTemplate(factory);
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isAvailable() {
        if (disabledDueToAuthError) {
            return false;
        }
        if (apiKey == null || apiKey.isBlank()) {
            return false;
        }
        String key = apiKey.trim();
        if (key.equals("OPENROUTER_KEY_NOT_SET")
                || key.startsWith("your_")
                || key.contains("placeholder")
                || (!key.startsWith("sk-or-") && !key.startsWith("sk-"))) {
            return false;
        }
        return true;
    }

    @Override
    public String generate(String prompt) {
        if (!isAvailable()) {
            throw new IllegalStateException("OpenRouter provider is not available or has an invalid/placeholder API key");
        }
        log.debug("[OpenRouter] Sending prompt ({} chars) to model {}", prompt.length(), model);

        String url = baseUrl + "/chat/completions";

        Map<String, Object> requestBody = Map.of(
                "model", model,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", 0.1
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", "Bearer " + apiKey.trim());
        headers.set("HTTP-Referer", "https://github.com/careerforge-ai");
        headers.set("X-Title", "CareerForge AI");

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new RuntimeException("OpenRouter returned: " + response.getStatusCode());
            }

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode choices = root.path("choices");
            if (!choices.isArray() || choices.isEmpty()) {
                throw new RuntimeException("OpenRouter returned empty choices: " + response.getBody());
            }
            String content = GroqAiProvider.stripThinkingTags(
                    choices.get(0).path("message").path("content").asText(""));
            if (content == null || content.isBlank()) {
                throw new RuntimeException("OpenRouter returned blank content");
            }
            log.debug("[OpenRouter] Response ({} chars)", content.length());
            return content;
        } catch (RestClientResponseException e) {
            int code = e.getStatusCode().value();
            if (code == 401 || code == 403) {
                disabledDueToAuthError = true;
                log.error("[OpenRouter] OpenRouter returned HTTP {} ({}). Regenerate OPENROUTER_API_KEY at https://openrouter.ai. Disabling OpenRouter provider.",
                        code, e.getResponseBodyAsString());
            }
            throw new RuntimeException("Failed to call OpenRouter (HTTP " + code + "): " + e.getResponseBodyAsString(), e);
        } catch (Exception e) {
            String msg = (e.getMessage() != null ? e.getMessage() : "") + " " + e.getClass().getName();
            if (msg.contains("401") || msg.contains("authentication") || msg.contains("Unauthorized")) {
                disabledDueToAuthError = true;
                log.error("[OpenRouter] OpenRouter returned 401 Unauthorized / auth failure. Disabling OpenRouter provider.");
            }
            throw new RuntimeException("Failed to call/parse OpenRouter: " + e.getMessage(), e);
        }
    }

    @Override
    public String getProviderName() {
        return "OpenRouter";
    }
}
