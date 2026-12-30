package com.careerforge.chatbot;

import com.example.ats.service.*;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/webhooks/google-chat")
public class GoogleChatWebhookController {
    private static final Logger log = LoggerFactory.getLogger(GoogleChatWebhookController.class);

    private final TelegramAtsCoordinatorService coordinator;
    private final GoogleChatService googleChatService;

    public GoogleChatWebhookController() {
        this(createDefaultCoordinator(), new GoogleChatService(null));
    }

    public GoogleChatWebhookController(GoogleChatService googleChatService) {
        this(createDefaultCoordinator(), googleChatService);
    }

    @Autowired
    public GoogleChatWebhookController(
            @Autowired(required = false) TelegramAtsCoordinatorService coordinator,
            @Autowired(required = false) GoogleChatService googleChatService
    ) {
        this.coordinator = coordinator != null ? coordinator : createDefaultCoordinator();
        this.googleChatService = googleChatService != null ? googleChatService : new GoogleChatService(null);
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

    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP", "platform", "google-chat"));
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> onEvent(
            @RequestBody(required = false) Map<String, Object> event,
            HttpServletRequest httpRequest) {
        if (event == null || event.isEmpty()) {
            return ResponseEntity.ok(Map.of("text", "CareerForge AI Google Chat endpoint is active."));
        }

        log.info("Google Chat webhook received event keys: {}", event.keySet());
        // Extract the incoming Authorization header — Google sends a signed OIDC/Bearer token
        // that is valid for calling chat.googleapis.com/v1/media downloads (chat.bot scope)
        String incomingAuthHeader = httpRequest != null ? httpRequest.getHeader("Authorization") : null;
        log.info("Google Chat incoming Authorization header present: {}", incomingAuthHeader != null && !incomingAuthHeader.isBlank());

        try {
            String eventType = extractEventType(event);
            String sessionKey = "gchat:" + extractSpaceOrUserKey(event);
            log.info("Google Chat eventType: {}, sessionKey: {}", eventType, sessionKey);

            if ("REMOVED_FROM_SPACE".equalsIgnoreCase(eventType)) {
                return ResponseEntity.ok(Map.of());
            }

            if ("ADDED_TO_SPACE".equalsIgnoreCase(eventType)) {
                String replyHtml = coordinator.handleTextMessage(sessionKey, "/start");
                return respond(event, "CareerForge AI", "Welcome to CareerForge ATS Engine", replyHtml);
            }

            if ("CARD_CLICKED".equalsIgnoreCase(eventType)) {
                String actionCmd = extractCardClickedCommand(event);
                String replyHtml = coordinator.handleTextMessage(sessionKey, actionCmd);
                return respond(event, "CareerForge AI", "Action: " + actionCmd, replyHtml);
            }

            // Default: MESSAGE event
            Map<?, ?> messageMap = extractMessageMap(event);
            // Prefer userOAuthToken from Workspace Add-on payload;
            // fall back to the incoming Authorization Bearer sent by Google for HTTP endpoint apps.
            String oauthToken = extractOAuthToken(event, incomingAuthHeader);
            log.info("Google Chat attachment download token present: {}", oauthToken != null && !oauthToken.isBlank());

            if (messageMap != null) {
                // 1. Check attachments first
                Object attachmentsObj = messageMap.get("attachment");
                if (attachmentsObj == null) attachmentsObj = messageMap.get("attachments");
                if (attachmentsObj instanceof List<?> attList && !attList.isEmpty()) {
                    Object firstAtt = attList.get(0);
                    if (firstAtt instanceof Map<?, ?> attMap) {
                        String fileName = attMap.get("contentName") != null
                                ? String.valueOf(attMap.get("contentName")) : "Uploaded_File.pdf";
                        // Full debug dump of attachment payload
                        log.info("Google Chat attachment payload keys: {}", attMap.keySet());
                        log.info("Google Chat attachment full map: {}", attMap);
                        String extracted = googleChatService.tryExtractAttachment(attMap, oauthToken);
                        String caption = extractCleanMessageText(messageMap, event);
                        if (extracted != null && !extracted.isBlank()) {
                            String replyHtml = coordinator.handleDocumentUpload(sessionKey, extracted, fileName, caption);
                            return respond(event, "CareerForge AI", "Processed: " + fileName, replyHtml);
                        } else {
                            String safeFileName = escapeHtml(fileName);
                            String notice = "⚠️ <b>COULD NOT EXTRACT ATTACHMENT TEXT</b>\n\n"
                                    + "CareerForge AI received <code>" + safeFileName + "</code>, but was unable to read its contents.\n\n"
                                    + "💡 <b>Quick Ways to Continue:</b>\n"
                                    + "1️⃣ <b>Paste your resume directly:</b>\n"
                                    + "<code>/resume [paste your resume text here]</code>\n\n"
                                    + "2️⃣ Or upload the file directly as a <b>PDF, DOCX, or TXT</b> document!";
                            return respond(event, "CareerForge AI", "Attachment Notice", notice);
                        }
                    }
                }

                // 2. Handle Text / Slash Commands / Google Drive links
                String text = extractCleanMessageText(messageMap, event);
                if (text != null && !text.isBlank()) {
                    if (text.contains("drive.google.com")) {
                        String extracted = googleChatService.tryExtractFromDriveUrl(text, oauthToken);
                        if (extracted != null && !extracted.isBlank()) {
                            String replyHtml = coordinator.handleDocumentUpload(sessionKey, extracted, "GoogleDriveResume.pdf", text);
                            return respond(event, "CareerForge AI", "Processed: Google Drive Resume", replyHtml);
                        } else {
                            String notice = "⚠️ <b>CANNOT DOWNLOAD GOOGLE DRIVE FILE</b>\n\n"
                                    + "The Google Drive link is private or restricted.\n\n"
                                    + "💡 <b>Quick Fix:</b>\n"
                                    + "• Paste your resume text directly:\n"
                                    + "<code>/resume [paste your resume text here]</code>\n\n"
                                    + "• Or set Drive link sharing to <i>\"Anyone with the link can view\"</i> and re-send!";
                            return respond(event, "CareerForge AI", "Google Drive Notice", notice);
                        }
                    }

                    String replyHtml = coordinator.handleTextMessage(sessionKey, text);
                    return respond(event, "CareerForge AI", "ATS Career Intelligence", replyHtml);
                }
            }

            return respond(event, "CareerForge AI", "ATS Career Intelligence",
                    "👋 <b>CareerForge AI is ready!</b>\n\n"
                    + "Send <b>/status</b> to check your loaded files, or paste your resume with <b>/resume [text]</b>.");
        } catch (Exception e) {
            log.error("Error processing Google Chat event: {}", e.getMessage(), e);
            if (isWorkspaceAddon(event)) {
                Map<String, Object> errCard = Map.of("text", "Error processing request: " + e.getMessage());
                Map<String, Object> createMsg = Map.of("message", errCard);
                Map<String, Object> chatData = Map.of("createMessageAction", createMsg);
                return ResponseEntity.ok(Map.of("hostAppDataAction", Map.of("chatDataAction", chatData)));
            }
            return ResponseEntity.ok(Map.of("text", "Error processing request: " + e.getMessage()));
        }
    }

    public ResponseEntity<Map<String, Object>> handleGoogleChatEvent(Map<String, Object> event) {
        return onEvent(event, null);
    }

    private ResponseEntity<Map<String, Object>> respond(Map<String, Object> event, String title, String subtitle, String htmlBody) {
        Map<String, Object> card = googleChatService.buildCardResponse(title, subtitle, htmlBody);
        if (isWorkspaceAddon(event)) {
            Map<String, Object> createMsg = Map.of("message", card);
            Map<String, Object> chatData = Map.of("createMessageAction", createMsg);
            return ResponseEntity.ok(Map.of("hostAppDataAction", Map.of("chatDataAction", chatData)));
        }
        return ResponseEntity.ok(card);
    }

    private boolean isWorkspaceAddon(Map<String, Object> event) {
        if (event == null) return false;
        return event.containsKey("commonEventObject") || event.containsKey("authorizationEventObject");
    }

    /**
     * Extract the best available OAuth/Bearer token for downloading Chat media.
     * Priority:
     * 1. userOAuthToken from Workspace Add-on authorizationEventObject (if present)
     * 2. The incoming Authorization: Bearer header Google sends to our HTTP endpoint
     *    — this OIDC token is issued by Google for our Chat App and is valid for
     *    chat.googleapis.com/v1/media downloads with chat.bot scope.
     */
    private String extractOAuthToken(Map<String, Object> event, String incomingAuthHeader) {
        if (event != null && event.get("authorizationEventObject") instanceof Map<?, ?> authObj) {
            Object token = authObj.get("userOAuthToken");
            if (token != null) {
                String tok = String.valueOf(token).trim();
                if (!tok.isBlank()) {
                    log.info("Using userOAuthToken from authorizationEventObject");
                    return tok;
                }
            }
        }
        // Fall back to the Authorization header sent by Google to our endpoint
        if (incomingAuthHeader != null && !incomingAuthHeader.isBlank()) {
            String tok = incomingAuthHeader.trim();
            if (tok.toLowerCase().startsWith("bearer ")) {
                tok = tok.substring(7).trim();
            }
            if (!tok.isBlank()) {
                log.info("Using incoming Authorization header as bearer token for media download");
                return tok;
            }
        }
        log.warn("No OAuth token available for Google Chat media download");
        return null;
    }

    private String extractEventType(Map<String, Object> event) {
        Object typeObj = event.get("type");
        if (typeObj != null) return String.valueOf(typeObj);
        if (event.get("chat") instanceof Map<?, ?> chatMap) {
            if (chatMap.containsKey("addedToSpacePayload")) return "ADDED_TO_SPACE";
            if (chatMap.containsKey("removedFromSpacePayload")) return "REMOVED_FROM_SPACE";
            if (chatMap.containsKey("buttonClickedPayload")) return "CARD_CLICKED";
            if (chatMap.containsKey("messagePayload")) return "MESSAGE";
            if (chatMap.containsKey("appCommandPayload")) return "MESSAGE";
        }
        if (event.get("commonEventObject") instanceof Map<?, ?> ceo) {
            if (ceo.get("parameters") instanceof Map<?, ?> params && !params.isEmpty()) {
                return "CARD_CLICKED";
            }
        }
        return "MESSAGE";
    }

    private String extractSpaceOrUserKey(Map<String, Object> event) {
        if (event.get("space") instanceof Map<?, ?> space && space.get("name") != null) {
            return String.valueOf(space.get("name"));
        }
        if (event.get("user") instanceof Map<?, ?> user && user.get("name") != null) {
            return String.valueOf(user.get("name"));
        }
        if (event.get("chat") instanceof Map<?, ?> chatMap) {
            if (chatMap.get("space") instanceof Map<?, ?> sp && sp.get("name") != null) {
                return String.valueOf(sp.get("name"));
            }
            for (String sub : List.of("messagePayload", "appCommandPayload", "buttonClickedPayload", "addedToSpacePayload")) {
                if (chatMap.get(sub) instanceof Map<?, ?> subMap) {
                    if (subMap.get("space") instanceof Map<?, ?> sp && sp.get("name") != null) {
                        return String.valueOf(sp.get("name"));
                    }
                    if (subMap.get("message") instanceof Map<?, ?> msg && msg.get("space") instanceof Map<?, ?> sp && sp.get("name") != null) {
                        return String.valueOf(sp.get("name"));
                    }
                }
            }
        }
        return "default-space";
    }

    private Map<?, ?> extractMessageMap(Map<String, Object> event) {
        if (event.get("message") instanceof Map<?, ?> msg) {
            return msg;
        }
        if (event.get("chat") instanceof Map<?, ?> chatMap) {
            if (chatMap.get("messagePayload") instanceof Map<?, ?> mp) {
                if (mp.get("message") instanceof Map<?, ?> msg) {
                    return msg;
                }
                return mp;
            }
            if (chatMap.get("appCommandPayload") instanceof Map<?, ?> acp) {
                if (acp.get("message") instanceof Map<?, ?> msg) {
                    return msg;
                }
                return acp;
            }
        }
        return null;
    }

    private String extractCleanMessageText(Map<?, ?> messageMap, Map<String, Object> event) {
        if (messageMap != null) {
            Object argText = messageMap.get("argumentText");
            String raw = argText != null ? String.valueOf(argText) : null;
            if (raw == null || raw.isBlank()) {
                Object textObj = messageMap.get("text");
                raw = textObj != null ? String.valueOf(textObj) : "";
            }
            if (!raw.isBlank()) {
                return raw.replaceFirst("^@\\S+\\s+", "").trim();
            }

            if (messageMap.get("appCommandMetadata") instanceof Map<?, ?> meta) {
                Object title = meta.get("title");
                if (title != null && !String.valueOf(title).isBlank()) {
                    String cmd = String.valueOf(title).trim();
                    return cmd.startsWith("/") ? cmd : "/" + cmd;
                }
            }
        }

        if (event.get("chat") instanceof Map<?, ?> chatMap) {
            if (chatMap.get("appCommandPayload") instanceof Map<?, ?> acp) {
                if (acp.get("appCommandMetadata") instanceof Map<?, ?> meta) {
                    Object title = meta.get("title");
                    if (title != null && !String.valueOf(title).isBlank()) {
                        String cmd = String.valueOf(title).trim();
                        return cmd.startsWith("/") ? cmd : "/" + cmd;
                    }
                }
            }
        }

        return "";
    }

    private String extractCardClickedCommand(Map<String, Object> event) {
        if (event.get("commonEventObject") instanceof Map<?, ?> ceo) {
            if (ceo.get("parameters") instanceof Map<?, ?> params) {
                if (params.get("command") != null) {
                    return String.valueOf(params.get("command"));
                }
            }
        }

        if (event.get("chat") instanceof Map<?, ?> chatMap) {
            if (chatMap.get("buttonClickedPayload") instanceof Map<?, ?> bcp) {
                if (bcp.get("action") instanceof Map<?, ?> action) {
                    String cmd = extractCommandFromActionMap(action);
                    if (cmd != null) return cmd;
                }
            }
        }

        if (event.get("action") instanceof Map<?, ?> action) {
            String cmd = extractCommandFromActionMap(action);
            if (cmd != null) return cmd;
        }

        if (event.get("common") instanceof Map<?, ?> common) {
            if (common.get("parameters") instanceof Map<?, ?> pMap && pMap.get("command") != null) {
                return String.valueOf(pMap.get("command"));
            }
            if (common.get("invokedFunction") != null) {
                String cmd = extractCommandFromActionMap(common);
                if (cmd != null) return cmd;
            }
        }

        return "/status";
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String extractCommandFromActionMap(Map<?, ?> action) {
        if (action.get("parameters") instanceof List<?> params) {
            for (Object p : params) {
                if (p instanceof Map<?, ?> pMap && "command".equals(pMap.get("key")) && pMap.get("value") != null) {
                    return String.valueOf(pMap.get("value"));
                }
            }
        }
        Object func = action.get("function");
        if (func == null) func = action.get("actionMethodName");
        if (func == null) func = action.get("invokedFunction");
        if (func != null) {
            String raw = String.valueOf(func);
            if (raw.startsWith("/")) return raw;
            if (raw.startsWith("action_")) return "/" + raw.substring("action_".length());
            return "/" + raw;
        }
        return null;
    }
}
