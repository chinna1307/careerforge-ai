package com.example.ats;

import com.careerforge.CareerForgeAiApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(
        classes = CareerForgeAiApplication.class,
        properties = {
                "app.telegram.enabled=false",
                "app.telegram.polling-enabled=false"
        }
)
@AutoConfigureMockMvc
class AtsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testFullAtsWorkflow() throws Exception {
        String sessionId = "test-session-123";

        // 1. Upload JD
        String jdContent = """
                Senior DevOps Engineer
                Requirements: 5+ years experience
                Mandatory: AWS, Kubernetes, Terraform
                Preferred: Prometheus, ArgoCD
                Responsibilities:
                - Build CI/CD pipelines
                - Manage Kubernetes clusters
                Domain: FinTech
                Tools: GitHub Actions, Git
                """;

        MockMultipartFile jdFile = new MockMultipartFile(
                "file", "job_description.txt", "text/plain", jdContent.getBytes());

        MvcResult jdResult = mockMvc.perform(multipart("/api/ats/{sessionId}/jd", sessionId)
                        .file(jdFile))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode jdNode = objectMapper.readTree(jdResult.getResponse().getContentAsString());
        assertNotNull(jdNode.get("jobTitle"));
        assertTrue(jdNode.has("mandatorySkills"));
        assertTrue(jdNode.has("preferredSkills"));

        // 2. Upload Multiple Resumes
        String resume1 = """
                Alice Smith
                Experience: 7 years
                Skills: AWS, K8s, Terraform, Prometheus
                Responsibilities:
                - Build CI/CD pipelines
                """;

        String resume2 = """
                Bob Jones
                Experience: 4 years
                Skills: AWS, Python, Docker
                Responsibilities:
                - Developer
                """;

        MockMultipartFile file1 = new MockMultipartFile(
                "files", "alice.txt", "text/plain", resume1.getBytes());
        MockMultipartFile file2 = new MockMultipartFile(
                "files", "bob.txt", "text/plain", resume2.getBytes());

        MvcResult resumeResult = mockMvc.perform(multipart("/api/ats/{sessionId}/resumes", sessionId)
                        .file(file1)
                        .file(file2))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode resumesNode = objectMapper.readTree(resumeResult.getResponse().getContentAsString());
        assertTrue(resumesNode.isArray());
        assertEquals(2, resumesNode.size());

        JsonNode firstCandidate = resumesNode.get(0);
        JsonNode secondCandidate = resumesNode.get(1);

        // Check required fields
        assertTrue(firstCandidate.has("candidateName"));
        assertTrue(firstCandidate.has("overallScore"));
        assertTrue(firstCandidate.has("rank"));
        assertTrue(firstCandidate.has("breakdown"));
        assertTrue(firstCandidate.has("matchedMandatorySkills"));
        assertTrue(firstCandidate.has("missingMandatorySkills"));
        assertTrue(firstCandidate.has("matchedPreferredSkills"));
        assertTrue(firstCandidate.has("missingPreferredSkills"));
        assertTrue(firstCandidate.has("strengths"));
        assertTrue(firstCandidate.has("gaps"));
        assertTrue(firstCandidate.has("certifications"));

        // Check exactly 3 certifications
        JsonNode certs1 = firstCandidate.get("certifications");
        assertEquals(3, certs1.size());
        for (JsonNode cert : certs1) {
            assertTrue(cert.has("certification"));
            assertTrue(cert.has("reason"));
            assertTrue(cert.has("skillGap"));
            assertTrue(cert.has("jdRelevance"));
        }

        JsonNode certs2 = secondCandidate.get("certifications");
        assertEquals(3, certs2.size());

        // Check ranking descending
        assertEquals(1, firstCandidate.get("rank").asInt());
        assertEquals(2, secondCandidate.get("rank").asInt());
        assertTrue(firstCandidate.get("overallScore").asDouble() >= secondCandidate.get("overallScore").asDouble());

        // Check K8s matched Kubernetes for Alice
        String matchedAlice = firstCandidate.get("matchedMandatorySkills").toString();
        assertTrue(matchedAlice.contains("kubernetes"));

        // 3. Get Ranking
        MvcResult rankingResult = mockMvc.perform(get("/api/ats/{sessionId}/ranking", sessionId))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode rankingNode = objectMapper.readTree(rankingResult.getResponse().getContentAsString());
        assertEquals(2, rankingNode.size());
        assertEquals(firstCandidate.get("candidateName").asText(), rankingNode.get(0).get("candidateName").asText());
    }

    @Test
    void testResumeUploadWithoutJdReturns422() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "files", "resume.txt", "text/plain", "Some resume content".getBytes());

        mockMvc.perform(multipart("/api/ats/{sessionId}/resumes", "non-existent-session")
                        .file(file))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void testEmptyFileReturns400() throws Exception {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "empty.txt", "text/plain", new byte[0]);

        mockMvc.perform(multipart("/api/ats/{sessionId}/jd", "session-empty")
                        .file(emptyFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }
}
