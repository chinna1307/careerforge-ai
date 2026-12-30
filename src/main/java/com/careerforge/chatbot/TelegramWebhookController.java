package com.careerforge.chatbot;

import com.careerforge.service.*;
import com.example.ats.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class TelegramWebhookController {
    private static final Logger log = LoggerFactory.getLogger(TelegramWebhookController.class);

    private final TelegramBotService bot;
    private final TelegramAtsCoordinatorService coordinator;

    @Value("${app.telegram.webhook-secret:${TELEGRAM_WEBHOOK_SECRET:}}")
    private String webhookSecret = "";

    public TelegramWebhookController(TelegramBotService bot) {
        this(bot, createDefaultCoordinator());
    }

    @Autowired
    public TelegramWebhookController(
            @Autowired(required = false) TelegramBotService bot,
            @Autowired(required = false) TelegramAtsCoordinatorService coordinator
    ) {
        this.bot = bot;
        this.coordinator = coordinator != null ? coordinator : createDefaultCoordinator();
    }

    private static TelegramAtsCoordinatorService createDefaultCoordinator() {
        SkillNormalizer atsNormalizer = new SkillNormalizer();
        ScoringService atsScoring = new ScoringService(atsNormalizer, 25, 20, 15, 10, 10, 5, 5, 5, 5);
        CertificationService certService = new CertificationService(atsNormalizer);
        JdAnalyzer jdAnalyzer = new JdAnalyzer(null, new com.fasterxml.jackson.databind.ObjectMapper());
        ResumeAnalyzer resumeAnalyzer = new ResumeAnalyzer(null, new com.fasterxml.jackson.databind.ObjectMapper());
        return new TelegramAtsCoordinatorService(
                jdAnalyzer, resumeAnalyzer, atsScoring, certService,
                null, null, null, null, null, null, null
        );
    }

    @GetMapping(value = "/webhooks/telegram/health", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "platform", "telegram",
                "configured", bot != null && bot.isConfigured()
        ));
    }

    public ResponseEntity<Map<String, Object>> update(Map<String, Object> update) {
        return handleWebhookUpdate(update, null);
    }

    @PostMapping(value = "/webhooks/telegram", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handleWebhookUpdate(
            @RequestBody(required = false) Map<String, Object> update,
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secretHeader) {
        if (webhookSecret != null && !webhookSecret.isBlank() && !webhookSecret.equals(secretHeader)) {
            log.warn("Rejected Telegram webhook request: invalid or missing secret token header");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("ok", false, "error", "Unauthorized"));
        }

        log.info("Telegram webhook received update: {}", update != null ? update.keySet() : "null");

        if (update != null && bot != null) {
            String chatId = null;
            try {
                Object msgObj = update.get("message");
                if (msgObj == null) {
                    msgObj = update.get("edited_message");
                }
                if (msgObj == null) {
                    msgObj = update.get("channel_post");
                }

                if (msgObj instanceof Map<?, ?> message) {
                    chatId = extractChatId(message);
                    if (chatId != null) {
                        Object docObj = message.get("document");
                        if (docObj instanceof Map<?, ?> document) {
                            Object fileIdObj = document.get("file_id");
                            Object fileNameObj = document.get("file_name");
                            Object captionObj = message.get("caption");

                            if (fileIdObj != null) {
                                String fileId = String.valueOf(fileIdObj);
                                String fileName = fileNameObj != null ? String.valueOf(fileNameObj) : "document.pdf";
                                String caption = captionObj != null ? String.valueOf(captionObj) : null;

                                bot.sendMessage(chatId, "Processing uploaded document " + escapeHtml(fileName) + "...");
                                String extractedText = bot.downloadAndExtractDocumentText(fileId, fileName);
                                String reply = coordinator.handleDocumentUpload(chatId, extractedText, fileName, caption);
                                bot.sendMessage(chatId, reply);
                                return ResponseEntity.ok(Map.of("ok", true));
                            }
                        }

                        Object textObj = message.get("text");
                        if (textObj != null) {
                            String text = textObj.toString().trim();
                            String reply = coordinator.handleTextMessage(chatId, text);
                            bot.sendMessage(chatId, reply);
                        }
                    }
                }
            } catch (Exception e) {
                log.error("Error processing Telegram update: {}", e.getMessage(), e);
                if (chatId != null) {
                    bot.sendMessage(chatId, "⚠️ Sorry, I could not process that request right now. Please check your file format (PDF, DOCX, or TXT) or paste the text using /resume or /jd.");
                }
            }
        }

        return ResponseEntity.ok(Map.of("ok", true));
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String extractChatId(Map<?, ?> message) {
        Object chatObj = message.get("chat");
        if (chatObj instanceof Map<?, ?> chat) {
            Object idObj = chat.get("id");
            if (idObj != null) {
                return String.valueOf(idObj);
            }
        }
        return null;
    }
}
