package com.example.ats.service;

import com.careerforge.ai.provider.AiProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AiJsonService {
    private static final Logger log = LoggerFactory.getLogger(AiJsonService.class);

    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;

    public AiJsonService(AiProvider aiProvider, ObjectMapper objectMapper) {
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
    }

    public String generateRaw(String system, String user) {
        if (!aiProvider.isAvailable()) {
            throw new IllegalStateException("AI provider is not available or not configured");
        }
        String prompt = (system != null && !system.isBlank()) ? system + "\n\n" + user : user;
        String response = aiProvider.generate(prompt);

        if (response == null || response.isBlank()) {
            throw new IllegalStateException("AI returned an empty response");
        }

        String json = response.trim()
                .replaceFirst("^```(?:json)?\\s*", "")
                .replaceFirst("\\s*```$", "");

        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        return json;
    }

    public <T> T generate(String system, String user, Class<T> type) {
        String json = generateRaw(system, user);
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            log.warn("[AiJsonService] Failed to parse JSON to {}: {}", type.getSimpleName(), e.getMessage());
            throw new IllegalStateException("AI returned invalid JSON", e);
        }
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }
}
