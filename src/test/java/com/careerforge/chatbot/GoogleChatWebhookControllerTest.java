package com.careerforge.chatbot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GoogleChatWebhookControllerTest {

    private GoogleChatWebhookController controller;

    @BeforeEach
    void setUp() {
        controller = new GoogleChatWebhookController();
    }

    @Test
    void testAddedToSpaceReturnsWelcomeCard() {
        Map<String, Object> event = Map.of(
                "type", "ADDED_TO_SPACE",
                "space", Map.of("name", "spaces/AAAABBBB")
        );

        ResponseEntity<Map<String, Object>> response = controller.onEvent(event, null);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().containsKey("cardsV2"));
        String text = String.valueOf(response.getBody().get("text"));
        assertTrue(text.contains("CareerForge AI is online!"));
    }

    @Test
    void testMessageJdAndResumeFlowInGoogleChat() {
        String spaceName = "spaces/TEST_SPACE_99";

        // Step 1: Send JD
        String jdText = "/jd Senior DevOps Engineer\n"
                + "Requirements: 5+ years experience\n"
                + "Mandatory: AWS, Kubernetes, Terraform\n"
                + "Preferred: Prometheus, ArgoCD\n"
                + "Responsibilities:\n"
                + "- Build CI/CD pipelines\n"
                + "Domain: FinTech\n"
                + "Tools: GitHub Actions, Git";

        ResponseEntity<Map<String, Object>> jdResp = controller.onEvent(Map.of(
                "type", "MESSAGE",
                "space", Map.of("name", spaceName),
                "message", Map.of("text", jdText)
        ), null);
        assertTrue(String.valueOf(jdResp.getBody().get("text")).toUpperCase().contains("JOB DESCRIPTION SAVED"));

        // Step 2: Send Resume
        String resumeText = "/resume Alice Walker\n"
                + "Senior Cloud Engineer\n"
                + "Experience: 7 years\n"
                + "Skills: AWS, K8s, Terraform, Prometheus\n"
                + "Responsibilities:\n"
                + "- Build CI/CD pipelines\n"
                + "Tools: GitHub Actions\n"
                + "Domain: FinTech";

        ResponseEntity<Map<String, Object>> scoreResp = controller.onEvent(Map.of(
                "type", "MESSAGE",
                "space", Map.of("name", spaceName),
                "message", Map.of("text", resumeText)
        ), null);

        String reportText = String.valueOf(scoreResp.getBody().get("text"));
        assertTrue(reportText.contains("DETAILED ATS REPORT"));
        assertTrue(reportText.contains("ATS MATCH SCORE:"));
        assertTrue(reportText.contains("kubernetes"));
        assertTrue(scoreResp.getBody().containsKey("cardsV2"));
    }

    @Test
    void testCardClickedActionTriggersCommand() {
        Map<String, Object> event = Map.of(
                "type", "CARD_CLICKED",
                "space", Map.of("name", "spaces/CLICK_SPACE"),
                "action", Map.of("actionMethodName", "/status")
        );

        ResponseEntity<Map<String, Object>> resp = controller.onEvent(event, null);
        assertEquals(200, resp.getStatusCode().value());
        String text = String.valueOf(resp.getBody().get("text"));
        assertTrue(text.contains("CURRENT SESSION STATUS"));
    }

    @Test
    void testWorkspaceAddonFormatMessagePayload() {
        Map<String, Object> event = Map.of(
                "commonEventObject", Map.of("hostApp", "CHAT", "userLocale", "en"),
                "authorizationEventObject", Map.of("userOAuthToken", "token123"),
                "chat", Map.of(
                        "messagePayload", Map.of(
                                "message", Map.of("text", "/start"),
                                "space", Map.of("name", "spaces/ADDON_SPACE")
                        )
                )
        );

        ResponseEntity<Map<String, Object>> resp = controller.onEvent(event, null);
        assertEquals(200, resp.getStatusCode().value());
        assertNotNull(resp.getBody());
        assertTrue(resp.getBody().containsKey("hostAppDataAction"), "Must contain hostAppDataAction for Workspace Add-ons");

        @SuppressWarnings("unchecked")
        Map<String, Object> hostApp = (Map<String, Object>) resp.getBody().get("hostAppDataAction");
        @SuppressWarnings("unchecked")
        Map<String, Object> chatData = (Map<String, Object>) hostApp.get("chatDataAction");
        @SuppressWarnings("unchecked")
        Map<String, Object> createMsg = (Map<String, Object>) chatData.get("createMessageAction");
        @SuppressWarnings("unchecked")
        Map<String, Object> message = (Map<String, Object>) createMsg.get("message");

        assertNotNull(message);
        assertTrue(message.containsKey("cardsV2"));
        assertTrue(String.valueOf(message.get("text")).contains("CareerForge AI is online!"));
    }

    @Test
    void testWorkspaceAddonFormatAppCommandPayload() {
        Map<String, Object> event = Map.of(
                "commonEventObject", Map.of("hostApp", "CHAT"),
                "chat", Map.of(
                        "appCommandPayload", Map.of(
                                "appCommandMetadata", Map.of("title", "start"),
                                "space", Map.of("name", "spaces/CMD_SPACE")
                        )
                )
        );

        ResponseEntity<Map<String, Object>> resp = controller.onEvent(event, null);
        assertEquals(200, resp.getStatusCode().value());
        assertNotNull(resp.getBody());
        assertTrue(resp.getBody().containsKey("hostAppDataAction"));
    }

    @Test
    void testWorkspaceAddonButtonClickedPayload() {
        Map<String, Object> event = Map.of(
                "commonEventObject", Map.of(
                        "hostApp", "CHAT",
                        "parameters", Map.of("command", "/status")
                ),
                "chat", Map.of(
                        "buttonClickedPayload", Map.of(
                                "space", Map.of("name", "spaces/BUTTON_SPACE")
                        )
                )
        );

        ResponseEntity<Map<String, Object>> resp = controller.onEvent(event, null);
        assertEquals(200, resp.getStatusCode().value());
        assertNotNull(resp.getBody());
        assertTrue(resp.getBody().containsKey("hostAppDataAction"));
    }
}
