package com.careerforge.chatbot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class TelegramBotService {
    private static final Logger log = LoggerFactory.getLogger(TelegramBotService.class);
    private static final int TELEGRAM_MAX_MESSAGE_LENGTH = 3900;

    private final RestClient client;
    private final String token;
    private final boolean configured;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Tika tika = new Tika();

    public TelegramBotService(
            @Value("${app.telegram.bot-token:${TELEGRAM_BOT_TOKEN:}}") String rawToken
    ) {
        String cleaned = cleanToken(rawToken);
        if (cleaned == null || cleaned.isBlank()) {
            cleaned = cleanToken(System.getenv("TELEGRAM_BOT_TOKEN"));
        }
        if (cleaned == null || cleaned.isBlank()) {
            cleaned = cleanToken(readTokenFromDotEnv());
        }

        this.client = buildRestClient();
        if (cleaned != null && !cleaned.isBlank()) {
            this.token = cleaned;
            this.configured = true;
            log.info("TelegramBotService initialized - baseUrl: https://api.telegram.org/bot<HIDDEN>/sendMessage, tokenPresent: true, tokenLength: {}",
                    this.token.length());
        } else {
            this.token = null;
            this.configured = false;
            log.warn("Telegram bot token is not configured. TelegramBotService will run in disabled mode (tokenPresent: false).");
        }
    }

    private static RestClient buildRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(20));
        return RestClient.builder().requestFactory(factory).build();
    }

    public void sendMessage(String chatId, String message) {
        if (!configured || token == null) {
            log.warn("Cannot send Telegram message: bot token not configured. Target chatId: {}", chatId);
            return;
        }
        if (message == null || message.isBlank()) {
            return;
        }

        List<String> chunks = splitMessage(message, TELEGRAM_MAX_MESSAGE_LENGTH);
        String url = "https://api.telegram.org/bot" + token + "/sendMessage";

        for (String chunk : chunks) {
            try {
                ResponseEntity<String> response = client.post()
                        .uri(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of(
                                "chat_id", chatId,
                                "text", chunk,
                                "parse_mode", "HTML",
                                "disable_web_page_preview", true
                        ))
                        .retrieve()
                        .toEntity(String.class);

                log.info("Telegram sendMessage (HTML) success - target chatId: {}, HTTP status: {}",
                        chatId, response.getStatusCode());
            } catch (RestClientResponseException e) {
                log.warn("HTML sendMessage failed ({}), retrying as plain text for chatId {}", e.getStatusCode(), chatId);
                sendPlainFallback(url, chatId, chunk);
            } catch (Exception e) {
                log.error("Failed to send Telegram message to target chatId: {}. Error: {}", chatId, e.getMessage());
            }
        }
    }

    private void sendPlainFallback(String url, String chatId, String chunk) {
        try {
            String plain = chunk.replaceAll("</?b>", "")
                                .replaceAll("</?i>", "")
                                .replaceAll("</?code>", "")
                                .replace("&amp;", "&")
                                .replace("&lt;", "<")
                                .replace("&gt;", ">");
            client.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chat_id", chatId, "text", plain))
                    .retrieve()
                    .toEntity(String.class);
        } catch (Exception ex) {
            log.error("Plain fallback sendMessage also failed for chatId {}: {}", chatId, ex.getMessage());
        }
    }

    public String downloadAndExtractDocumentText(String fileId, String fileName) {
        if (!configured || token == null) {
            throw new IllegalStateException("Telegram bot token is not configured.");
        }
        try {
            String getFileUrl = "https://api.telegram.org/bot" + token + "/getFile?file_id=" + fileId;
            String getFileResponse = client.get()
                    .uri(getFileUrl)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(getFileResponse);
            if (!root.path("ok").asBoolean(false)) {
                throw new IllegalStateException("Telegram getFile returned not ok: " + getFileResponse);
            }

            String filePath = root.path("result").path("file_path").asText(null);
            if (filePath == null || filePath.isBlank()) {
                throw new IllegalStateException("Telegram getFile did not return a valid file_path.");
            }

            String downloadUrl = "https://api.telegram.org/file/bot" + token + "/" + filePath;
            byte[] fileBytes = client.get()
                    .uri(downloadUrl)
                    .retrieve()
                    .body(byte[].class);

            if (fileBytes == null || fileBytes.length == 0) {
                throw new IllegalArgumentException("Downloaded file is empty.");
            }

            return extractTextFromBytes(fileBytes, fileName != null ? fileName : filePath);
        } catch (Exception e) {
            log.error("Failed to download or parse Telegram document (fileId={}): {}", fileId, e.getMessage());
            throw new RuntimeException("Could not read uploaded document: " + e.getMessage(), e);
        }
    }

    public String extractTextFromBytes(byte[] fileBytes, String fileName) {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new IllegalArgumentException("File content is empty");
        }
        String lowerName = fileName != null ? fileName.toLowerCase() : "";
        if (lowerName.endsWith(".txt") || lowerName.endsWith(".md")) {
            return new String(fileBytes, StandardCharsets.UTF_8).trim();
        }
        try (InputStream is = new ByteArrayInputStream(fileBytes)) {
            String extracted = tika.parseToString(is);
            if (extracted != null && !extracted.isBlank()) {
                return extracted.trim();
            }
        } catch (Exception e) {
            log.warn("Tika extraction failed for {}: {} - falling back to UTF-8 text", fileName, e.getMessage());
        }
        return new String(fileBytes, StandardCharsets.UTF_8).trim();
    }

    public boolean isConfigured() {
        return configured;
    }

    public String getToken() {
        return token;
    }

    private static List<String> splitMessage(String text, int maxLength) {
        List<String> parts = new ArrayList<>();
        if (text.length() <= maxLength) {
            parts.add(text);
            return parts;
        }
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + maxLength, text.length());
            if (end < text.length()) {
                int lastNewline = text.lastIndexOf('\n', end);
                if (lastNewline > start + 400) {
                    end = lastNewline;
                }
            }
            parts.add(text.substring(start, end).trim());
            start = end;
        }
        return parts;
    }

    private static String readTokenFromDotEnv() {
        List<Path> candidates = List.of(
                Path.of(".env"),
                Path.of("careerforge-ai", ".env"),
                Path.of("..", ".env")
        );
        for (Path path : candidates) {
            try {
                if (Files.exists(path)) {
                    for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                        String trimmed = line.trim();
                        if (trimmed.startsWith("TELEGRAM_BOT_TOKEN=")) {
                            return trimmed.substring("TELEGRAM_BOT_TOKEN=".length()).trim();
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static String cleanToken(String rawToken) {
        if (rawToken == null) {
            return null;
        }
        String t = rawToken.trim();
        if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
            t = t.substring(1, t.length() - 1).trim();
        }
        if (t.toLowerCase().startsWith("bot ")) {
            t = t.substring(4).trim();
        } else if (t.toLowerCase().startsWith("bot:")) {
            t = t.substring(4).trim();
        }
        t = t.replaceAll("\\s+", "");
        return t.isEmpty() ? null : t;
    }
}
