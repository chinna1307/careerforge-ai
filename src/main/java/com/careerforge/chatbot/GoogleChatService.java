package com.careerforge.chatbot;

import org.apache.tika.Tika;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class GoogleChatService {
    private static final Logger log = LoggerFactory.getLogger(GoogleChatService.class);

    private final TelegramBotService documentHelper;
    private final Tika tika = new Tika();

    /** Java 11 HttpClient — follows all redirects, 20-second timeout */
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public GoogleChatService() {
        this(null);
    }

    @Autowired
    public GoogleChatService(@Autowired(required = false) TelegramBotService documentHelper) {
        this.documentHelper = documentHelper;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Card / response builders
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Builds a Google Chat response containing both plain text fallback and a rich Card v2 UI.
     */
    public Map<String, Object> buildCardResponse(String title, String subtitle, String htmlBody) {
        String cleanText = toGoogleChatPlainText(htmlBody);

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("title", title != null ? title : "CareerForge AI");
        header.put("subtitle", subtitle != null ? subtitle : "ATS Scoring & Career Intelligence Engine");
        header.put("imageUrl", "https://cdn-icons-png.flaticon.com/512/4712/4712035.png");
        header.put("imageType", "CIRCLE");

        // Text Paragraph Widget (Google Chat supports <b>, <i>, <u>, <font>, <a> inside textParagraph)
        String cardHtml = toGoogleChatHtml(htmlBody);
        Map<String, Object> textWidget = Map.of(
                "textParagraph", Map.of("text", cardHtml)
        );

        // Interactive Action Buttons Widget
        List<Map<String, Object>> buttons = List.of(
                buildActionButton("🗺 14-Day Roadmap", "/roadmap"),
                buildActionButton("🎤 Mock Interview", "/interview"),
                buildActionButton("📌 Session Status", "/status"),
                buildActionButton("🔄 Reset Session", "/reset")
        );
        Map<String, Object> buttonWidget = Map.of(
                "buttonList", Map.of("buttons", buttons)
        );

        Map<String, Object> section = Map.of(
                "widgets", List.of(textWidget, buttonWidget)
        );

        Map<String, Object> card = Map.of(
                "header", header,
                "sections", List.of(section)
        );

        Map<String, Object> cardWithId = Map.of(
                "cardId", "careerforge-ats-card",
                "card", card
        );

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("text", cleanText);
        response.put("cardsV2", List.of(cardWithId));
        return response;
    }

    public Map<String, Object> buildChatResponse(String htmlBody) {
        return buildCardResponse("CareerForge AI", "ATS Career Intelligence", htmlBody);
    }

    private Map<String, Object> buildActionButton(String label, String command) {
        String funcName = command.replaceFirst("^/", "action_");
        return Map.of(
                "text", label,
                "onClick", Map.of(
                        "action", Map.of(
                                "function", funcName,
                                "parameters", List.of(Map.of("key", "command", "value", command))
                        )
                )
        );
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Attachment extraction — public API
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Attempts to download and parse an attachment from a Google Chat message.
     * Tries multiple strategies in order:
     *   1. Raw bytes / string content already in the map
     *   2. attachmentDataRef.resourceName  → Chat Media API
     *   3. driveDataRef.driveFileId        → Drive API / public export
     *   4. downloadUri                     → direct download
     */
    public String tryExtractAttachment(Map<?, ?> attachmentMap) {
        return tryExtractAttachment(attachmentMap, null);
    }

    public String tryExtractAttachment(Map<?, ?> attachmentMap, String bearerToken) {
        if (attachmentMap == null) return null;

        String fileName = resolveFileName(attachmentMap);
        log.info("[GChatMedia] Attempting extraction for '{}', map keys: {}", fileName, attachmentMap.keySet());

        // 1. Raw bytes already in map (test / internal usage)
        if (attachmentMap.get("bytes") instanceof byte[] b) {
            log.info("[GChatMedia] Using raw bytes from map");
            return extractTextFromBytes(b, fileName);
        }
        // 2. Direct string content
        if (attachmentMap.get("content") instanceof String s && !s.isBlank()) {
            log.info("[GChatMedia] Using string content from map");
            return s.trim();
        }

        // 3. attachmentDataRef (Files uploaded directly to Google Chat)
        if (attachmentMap.get("attachmentDataRef") instanceof Map<?, ?> dataRef) {
            log.info("[GChatMedia] Found attachmentDataRef keys: {}", dataRef.keySet());

            // Strategy A: resourceName → full URL
            Object resName = dataRef.get("resourceName");
            if (resName != null && !String.valueOf(resName).isBlank()) {
                String resourceName = String.valueOf(resName).trim();
                log.info("[GChatMedia] Trying resourceName download: {}", resourceName);
                byte[] bytes = downloadGoogleMedia(resourceName, bearerToken);
                if (bytes != null && bytes.length > 0) {
                    log.info("[GChatMedia] resourceName download succeeded ({} bytes)", bytes.length);
                    return extractTextFromBytes(bytes, fileName);
                }
                log.warn("[GChatMedia] resourceName download returned empty/null");
            }

            // Strategy B: attachmentUploadToken (some events use this instead)
            Object uploadToken = dataRef.get("attachmentUploadToken");
            if (uploadToken != null && !String.valueOf(uploadToken).isBlank()) {
                log.info("[GChatMedia] Trying attachmentUploadToken as resourceName: {}", uploadToken);
                byte[] bytes = downloadGoogleMedia(String.valueOf(uploadToken).trim(), bearerToken);
                if (bytes != null && bytes.length > 0) {
                    log.info("[GChatMedia] attachmentUploadToken download succeeded ({} bytes)", bytes.length);
                    return extractTextFromBytes(bytes, fileName);
                }
            }
        }

        // 4. driveDataRef (Google Drive files shared into chat)
        if (attachmentMap.get("driveDataRef") instanceof Map<?, ?> driveRef) {
            Object fileId = driveRef.get("driveFileId");
            if (fileId != null && !String.valueOf(fileId).isBlank()) {
                log.info("[GChatMedia] Trying Drive download, fileId: {}", fileId);
                byte[] bytes = downloadGoogleDriveFile(String.valueOf(fileId).trim(), bearerToken);
                if (bytes != null && bytes.length > 0) {
                    log.info("[GChatMedia] Drive download succeeded ({} bytes)", bytes.length);
                    return extractTextFromBytes(bytes, fileName);
                }
            }
        }

        // 5. downloadUri (last resort — usually browser-only, but worth trying)
        Object downloadUriObj = attachmentMap.get("downloadUri");
        if (downloadUriObj != null && !String.valueOf(downloadUriObj).isBlank()) {
            String uri = String.valueOf(downloadUriObj).trim();
            log.info("[GChatMedia] Trying downloadUri: {}", uri);
            byte[] bytes = downloadBytes(uri, bearerToken);
            if (bytes != null && bytes.length > 0) {
                log.info("[GChatMedia] downloadUri download succeeded ({} bytes)", bytes.length);
                return extractTextFromBytes(bytes, fileName);
            }
        }

        log.warn("[GChatMedia] All download strategies failed for '{}'", fileName);
        return null;
    }

    /** Try to extract a resume from a Google Drive link in the message text. */
    public String tryExtractFromDriveUrl(String text, String bearerToken) {
        if (text == null || text.isBlank()) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?:drive\\.google\\.com/(?:file/d/|open\\?id=)|id=)([a-zA-Z0-9_-]{20,})")
                .matcher(text);
        if (m.find()) {
            String fileId = m.group(1);
            log.info("[GChatMedia] Extracted Drive fileId from text: {}", fileId);
            byte[] bytes = downloadGoogleDriveFile(fileId, bearerToken);
            if (bytes != null && bytes.length > 0) {
                return extractTextFromBytes(bytes, "GoogleDriveResume.pdf");
            }
        }
        return null;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Download helpers — all use Java 11 HttpClient (follows redirects)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Downloads from chat.googleapis.com/v1/media/{resourceName}?alt=media.
     * Uses Java 11 HttpClient so HTTP 302/307 redirects to GCS CDN are followed automatically.
     * The {resourceName} is NOT URL-template-encoded to avoid double-encoding slashes.
     */
    private byte[] downloadGoogleMedia(String resourceName, String bearerToken) {
        // Build the URL manually — never use a URI template that would encode slashes
        String url = "https://chat.googleapis.com/v1/media/" + resourceName + "?alt=media";
        log.info("[GChatMedia] GET {}", url);
        return downloadBytes(url, bearerToken);
    }

    /** Downloads from Google Drive API (requires token) or falls back to public export URL. */
    private byte[] downloadGoogleDriveFile(String fileId, String bearerToken) {
        // Attempt 1: Drive API (requires user/service-account token with drive scope)
        if (bearerToken != null && !bearerToken.isBlank()) {
            String url = "https://www.googleapis.com/drive/v3/files/" + fileId + "?alt=media";
            log.info("[GChatMedia] Trying Drive API: {}", url);
            byte[] bytes = downloadBytes(url, bearerToken);
            if (bytes != null && bytes.length > 0) return bytes;
            log.warn("[GChatMedia] Drive API download failed or empty for fileId {}", fileId);
        }
        // Attempt 2: Public export URL (works if Drive file is shared with "anyone with link")
        String publicUrl = "https://drive.usercontent.google.com/download?id=" + fileId + "&export=download";
        log.info("[GChatMedia] Trying Drive public export: {}", publicUrl);
        byte[] bytes = downloadBytes(publicUrl, null);
        if (bytes != null && bytes.length > 0) return bytes;
        log.warn("[GChatMedia] Drive public export also failed for fileId {}", fileId);
        return null;
    }

    /**
     * Core download method using Java 11 HttpClient.
     * Follows all redirects (302, 307, 308) transparently.
     * Optionally adds Authorization: Bearer header.
     */
    byte[] downloadBytes(String urlString, String bearerToken) {
        if (urlString == null || urlString.isBlank()) return null;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(urlString))
                    .timeout(Duration.ofSeconds(30))
                    .GET();
            if (bearerToken != null && !bearerToken.isBlank()) {
                builder.header("Authorization", "Bearer " + bearerToken);
            }
            HttpResponse<byte[]> response = HTTP_CLIENT.send(builder.build(),
                    HttpResponse.BodyHandlers.ofByteArray());

            int statusCode = response.statusCode();
            log.info("[GChatMedia] Response HTTP {} from {}", statusCode, urlString);

            if (statusCode >= 200 && statusCode < 300) {
                byte[] body = response.body();
                if (body != null && body.length > 0) {
                    // Sanity check: reject HTML error pages returned as 200
                    String sniff = new String(body, 0, Math.min(body.length, 200), StandardCharsets.UTF_8);
                    if (sniff.trim().startsWith("<!DOCTYPE") || sniff.trim().startsWith("<html")) {
                        log.warn("[GChatMedia] Response looks like an HTML page ({}...) — skipping", sniff.substring(0, Math.min(80, sniff.length())));
                        return null;
                    }
                    return body;
                }
                log.warn("[GChatMedia] 2xx response but body is empty");
                return null;
            } else if (statusCode == 401) {
                log.warn("[GChatMedia] 401 Unauthorized — bearer token missing or invalid for {}", urlString);
            } else if (statusCode == 403) {
                log.warn("[GChatMedia] 403 Forbidden — insufficient permissions for {}", urlString);
            } else if (statusCode == 404) {
                log.warn("[GChatMedia] 404 Not Found — resource not found at {}", urlString);
            } else {
                log.warn("[GChatMedia] HTTP {} error for {}", statusCode, urlString);
            }
            return null;
        } catch (Exception e) {
            log.warn("[GChatMedia] Download failed for {}: {} — {}", urlString, e.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Text extraction
    // ─────────────────────────────────────────────────────────────────────────

    public String extractTextFromBytes(byte[] fileBytes, String fileName) {
        if (documentHelper != null) {
            return documentHelper.extractTextFromBytes(fileBytes, fileName);
        }
        if (fileBytes == null || fileBytes.length == 0) return "";
        String lower = fileName != null ? fileName.toLowerCase() : "";
        if (lower.endsWith(".txt") || lower.endsWith(".md")) {
            return new String(fileBytes, StandardCharsets.UTF_8).trim();
        }
        try (InputStream is = new ByteArrayInputStream(fileBytes)) {
            String text = tika.parseToString(is);
            if (text != null && !text.isBlank()) return text.trim();
        } catch (Exception e) {
            log.warn("[GChatMedia] Tika fallback parse failed for {}: {}", fileName, e.getMessage());
        }
        return new String(fileBytes, StandardCharsets.UTF_8).trim();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Utility
    // ─────────────────────────────────────────────────────────────────────────

    private String resolveFileName(Map<?, ?> attachmentMap) {
        for (String key : new String[]{"contentName", "filename", "name"}) {
            Object v = attachmentMap.get(key);
            if (v != null) return String.valueOf(v);
        }
        return "attachment.pdf";
    }

    public String toGoogleChatHtml(String html) {
        if (html == null) return "";
        return html.replace("<code>", "<b>")
                   .replace("</code>", "</b>")
                   .replace("\r\n", "<br>")
                   .replace("\n", "<br>");
    }

    public String toGoogleChatPlainText(String html) {
        if (html == null) return "";
        return html.replaceAll("(?i)<br\\s*/?>", "\n")
                   .replaceAll("(?is)<b>(.*?)</b>", "*$1*")
                   .replaceAll("(?is)<i>(.*?)</i>", "_$1_")
                   .replaceAll("(?is)<code>(.*?)</code>", "`$1`")
                   .replace("&amp;", "&")
                   .replace("&lt;", "<")
                   .replace("&gt;", ">");
    }
}
