package com.careerforge.ai.provider;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Groq AI Provider — uses Spring AI ChatClient configured for Groq's
 * OpenAI-compatible endpoint (https://api.groq.com/openai/v1).
 *
 * Configured via:
 *   spring.ai.openai.api-key  = ${GROQ_API_KEY}
 *   spring.ai.openai.base-url = https://api.groq.com/openai
 */
@Component
public class GroqAiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(GroqAiProvider.class);

    private final ChatClient chatClient;
    private volatile boolean disabledDueToAuthError = false;

    @Value("${spring.ai.openai.api-key:GROQ_KEY_NOT_SET}")
    private String apiKey;

    @Value("${spring.ai.openai.chat.options.model:openai/gpt-oss-120b}")
    private String model;

    @Value("${careerforge.groq.reasoning-effort:${GROQ_REASONING_EFFORT:low}}")
    private String reasoningEffort;

    public GroqAiProvider(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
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
        if (key.equals("GROQ_KEY_NOT_SET")
                || key.startsWith("your_")
                || key.contains("placeholder")
                || !key.startsWith("gsk_")) {
            return false;
        }
        return true;
    }

    @Override
    public String generate(String prompt) {
        if (!isAvailable()) {
            throw new IllegalStateException("Groq provider is not available or has an invalid/placeholder API key");
        }
        try {
            log.debug("[Groq] Sending prompt ({} chars) to model {}", prompt.length(), model);
            var spec = chatClient.prompt().user(prompt);
            // GPT-OSS reasoning models default to medium effort; "low" dramatically cuts latency for JSON extraction
            if (model != null && model.startsWith("openai/gpt-oss")
                    && reasoningEffort != null && !reasoningEffort.isBlank()) {
                spec = spec.options(OpenAiChatOptions.builder()
                        .model(model)
                        .temperature(0.1)
                        .reasoningEffort(reasoningEffort.trim())
                        .build());
            }
            String response = spec.call().content();
            String cleaned = stripThinkingTags(response);
            log.debug("[Groq] Response ({} chars)", cleaned != null ? cleaned.length() : 0);
            return cleaned;
        } catch (Exception e) {
            boolean isPermanentFailure = false;
            boolean isModelFailure = false;
            Throwable curr = e;
            while (curr != null) {
                String cm = (curr.getMessage() != null ? curr.getMessage() : "").toLowerCase();
                String cn = curr.getClass().getName().toLowerCase();
                if (cm.contains("401") || cm.contains("authentication") || cm.contains("unauthorized")
                        || cm.contains("invalid_api_key") || cm.contains("httpretryexception")
                        || cn.contains("httpretryexception") || cn.contains("unauthorized")) {
                    isPermanentFailure = true;
                    break;
                }
                if (cm.contains("model_decommissioned") || cm.contains("model_not_found")
                        || cm.contains("does not exist or you do not have access")) {
                    isPermanentFailure = true;
                    isModelFailure = true;
                    break;
                }
                curr = curr.getCause();
            }
            if (isPermanentFailure) {
                disabledDueToAuthError = true;
                if (isModelFailure) {
                    log.error("[Groq] Model '{}' is unavailable or deprecated. Set GROQ_MODEL=openai/gpt-oss-120b (or openai/gpt-oss-20b). Disabling Groq provider.", model);
                } else {
                    log.error("[Groq] Groq API returned 401 Unauthorized / invalid API key. Regenerate GROQ_API_KEY at https://console.groq.com. Disabling Groq provider.");
                }
            }
            throw e;
        }
    }

    static String stripThinkingTags(String text) {
        if (text == null) {
            return null;
        }
        return text.replaceAll("(?is)<think>.*?</think>", "").trim();
    }

    @Override
    public String getProviderName() {
        return "Groq";
    }
}
