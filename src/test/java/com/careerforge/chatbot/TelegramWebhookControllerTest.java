package com.careerforge.chatbot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TelegramWebhookControllerTest {

    static class TestTelegramBotService extends TelegramBotService {
        String sentChatId;
        String sentMessage;
        List<String> sentMessages = new ArrayList<>();
        int sendCount = 0;

        public TestTelegramBotService() {
            super("dummy-test-token");
        }

        @Override
        public void sendMessage(String chatId, String message) {
            this.sentChatId = chatId;
            this.sentMessage = message;
            this.sentMessages.add(message);
            this.sendCount++;
        }

        @Override
        public String downloadAndExtractDocumentText(String fileId, String fileName) {
            return "Alice Walker\n"
                    + "Senior Cloud Engineer\n"
                    + "Experience: 7 years\n"
                    + "Skills: AWS, K8s, Terraform, Prometheus\n"
                    + "Responsibilities:\n"
                    + "- Build CI/CD pipelines\n"
                    + "- Manage Kubernetes clusters\n"
                    + "Tools: GitHub Actions\n"
                    + "Domain: FinTech";
        }
    }

    private TestTelegramBotService bot;
    private TelegramWebhookController controller;

    @BeforeEach
    void setUp() {
        bot = new TestTelegramBotService();
        controller = new TelegramWebhookController(bot);
    }

    @Test
    void testStartCommand() {
        Map<String, Object> update = Map.of(
                "update_id", 12345,
                "message", Map.of(
                        "message_id", 1,
                        "chat", Map.of("id", 998877),
                        "text", "/start"
                )
        );

        ResponseEntity<Map<String, Object>> response = controller.update(update);
        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(true, response.getBody().get("ok"));
        assertEquals(1, bot.sendCount);
        assertEquals("998877", bot.sentChatId);

        String sentMessage = bot.sentMessage;
        assertTrue(sentMessage.contains("CareerForge AI is online!"));
        assertTrue(sentMessage.contains("Resume Analysis"));
        assertTrue(sentMessage.contains("Job Matching"));
        assertTrue(sentMessage.contains("Skill Gap Analysis"));
        assertTrue(sentMessage.contains("Mock Interviews"));
    }

    @Test
    void testGenericMessageEcho() {
        Map<String, Object> update = Map.of(
                "update_id", 12346,
                "message", Map.of(
                        "message_id", 2,
                        "chat", Map.of("id", "554433"),
                        "text", "Hello CareerForge"
                )
        );

        ResponseEntity<Map<String, Object>> response = controller.update(update);
        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(true, response.getBody().get("ok"));
        assertEquals(1, bot.sendCount);
        assertEquals("554433", bot.sentChatId);
        assertEquals("CareerForge AI received: Hello CareerForge", bot.sentMessage);
    }

    @Test
    void testFullJdAndPdfResumeScoringFlow() {
        String chatId = "777888";

        String jdCommand = "/jd Senior DevOps Engineer\n"
                + "Requirements: 5+ years experience\n"
                + "Mandatory: AWS, Kubernetes, Terraform\n"
                + "Preferred: Prometheus, ArgoCD\n"
                + "Responsibilities:\n"
                + "- Build CI/CD pipelines\n"
                + "- Manage Kubernetes clusters\n"
                + "Domain: FinTech\n"
                + "Tools: GitHub Actions, Git";

        controller.update(Map.of(
                "update_id", 2001,
                "message", Map.of(
                        "message_id", 10,
                        "chat", Map.of("id", chatId),
                        "text", jdCommand
                )
        ));

        assertTrue(bot.sentMessage.toUpperCase().contains("JOB DESCRIPTION SAVED"));

        controller.update(Map.of(
                "update_id", 2002,
                "message", Map.of(
                        "message_id", 11,
                        "chat", Map.of("id", chatId),
                        "document", Map.of(
                                "file_id", "test-file-id-123",
                                "file_name", "Alice_Resume.pdf"
                        )
                )
        ));

        assertTrue(bot.sentMessage.contains("DETAILED ATS REPORT"));
        assertTrue(bot.sentMessage.contains("ATS MATCH SCORE:"));
        assertTrue(bot.sentMessage.contains("ATS WEIGHTED BREAKDOWN"));
        assertTrue(bot.sentMessage.contains("kubernetes"));
        assertTrue(bot.sentMessage.contains("RECOMMENDED CERTIFICATIONS"));
    }
}
