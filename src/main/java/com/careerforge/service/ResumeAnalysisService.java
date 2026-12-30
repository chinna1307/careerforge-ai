package com.careerforge.service;

import com.careerforge.ai.provider.AiProvider;
import com.careerforge.dto.ResumeAnalysisResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Extracts structured resume information using AI.
 * The AI performs extraction and semantic understanding.
 * Java code calls the AI and validates/maps the response.
 * The LLM is EXPLICITLY told not to fabricate information.
 */
@Service
public class ResumeAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(ResumeAnalysisService.class);

    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;

    public ResumeAnalysisService(AiProvider aiProvider, ObjectMapper objectMapper) {
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
    }

    /**
     * Analyze resume text and extract structured information.
     * Retries once on JSON parse failure. Returns a basic fallback if AI is unavailable.
     */
    public ResumeAnalysisResult analyze(String resumeText) {
        if (!aiProvider.isAvailable()) {
            log.info("[ResumeAnalysis] AI provider not available — using deterministic extraction");
            return basicExtraction(resumeText);
        }

        String prompt = buildResumeAnalysisPrompt(resumeText);

        try {
            String response = aiProvider.generate(prompt);
            return parseResponse(response, resumeText);
        } catch (Exception e) {
            log.warn("[ResumeAnalysis] AI extraction failed: {} — falling back to deterministic extraction", e.getMessage());
            return basicExtraction(resumeText);
        }
    }

    private ResumeAnalysisResult parseResponse(String response, String resumeText) {
        // Extract JSON from response (LLM sometimes adds markdown code blocks)
        String json = extractJson(response);
        try {
            ResumeAnalysisResult parsed = objectMapper.readValue(json, ResumeAnalysisResult.class);
            return enrichFromExplicitText(parsed, resumeText);
        } catch (JsonProcessingException e) {
            log.warn("[ResumeAnalysis] JSON parse failed: {} — falling back to basic extraction", e.getMessage());
            return basicExtraction(resumeText);
        }
    }

    /**
     * Prevents common LLM omissions on concise resumes:
     * 1. Recover explicitly stated "X years experience" when LLM returns 0 due to missing date ranges.
     * 2. Recover bulleted responsibilities when LLM leaves experience[] empty due to missing company names.
     */
    static ResumeAnalysisResult enrichFromExplicitText(ResumeAnalysisResult r, String resumeText) {
        if (resumeText == null || resumeText.isBlank()) return r;

        int years = r.estimatedYearsOfExperience();
        if (years <= 0) {
            years = extractExplicitYears(resumeText);
        }

        List<ResumeAnalysisResult.WorkExperience> experience = r.experience();
        if (experience == null || experience.isEmpty()) {
            List<String> bullets = new java.util.ArrayList<>();
            for (String line : resumeText.split("\\r?\\n")) {
                String trimmed = line.strip();
                if (trimmed.startsWith("-") || trimmed.startsWith("*") || trimmed.startsWith("•")) {
                    String clean = trimmed.replaceFirst("^[-*•]\\s*", "");
                    if (!clean.isEmpty()) bullets.add(clean);
                }
            }
            if (!bullets.isEmpty()) {
                experience = List.of(new ResumeAnalysisResult.WorkExperience(
                        "Not specified", "Experience", "", bullets));
            }
        }

        if (years == r.estimatedYearsOfExperience() && experience == r.experience()) {
            return r;
        }
        return new ResumeAnalysisResult(
                r.name(), r.summary(), r.email(), r.phone(), r.location(),
                r.education(), experience, r.projects(),
                r.skills(), r.programmingLanguages(), r.frameworks(), r.databases(),
                r.cloudPlatforms(), r.devopsTools(), r.certifications(), r.achievements(),
                years
        );
    }

    static int extractExplicitYears(String text) {
        java.util.regex.Matcher m1 = java.util.regex.Pattern
                .compile("(?i)(?:experience[:\\s]+)(\\d+(?:\\.\\d+)?)\\+?\\s*years?")
                .matcher(text);
        if (m1.find()) {
            try { return (int) Math.round(Double.parseDouble(m1.group(1))); } catch (Exception ignored) {}
        }
        java.util.regex.Matcher m2 = java.util.regex.Pattern
                .compile("(?i)(\\d+(?:\\.\\d+)?)\\+?\\s*(?:years?|yrs?)\\s+(?:of\\s+)?(?:work\\s+|hands-on\\s+|professional\\s+)?experience")
                .matcher(text);
        if (m2.find()) {
            try { return (int) Math.round(Double.parseDouble(m2.group(1))); } catch (Exception ignored) {}
        }
        return 0;
    }

    private String extractJson(String text) {
        if (text == null) return "{}";
        // Remove markdown code blocks if present
        text = text.strip();
        if (text.startsWith("```json")) text = text.substring(7);
        if (text.startsWith("```"))     text = text.substring(3);
        if (text.endsWith("```"))       text = text.substring(0, text.length() - 3);
        // Find JSON object bounds
        int start = text.indexOf('{');
        int end   = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text.strip();
    }

    private String buildResumeAnalysisPrompt(String resumeText) {
        return """
                You are an expert resume parser. Extract structured information from the resume below.
                
                CRITICAL RULES:
                - Extract ONLY information that is explicitly present in the resume text.
                - Do NOT fabricate, invent, or assume any information.
                - Do NOT infer skills that are not mentioned.
                - If a field has no data, use an empty list [] or null.
                - For estimatedYearsOfExperience: use explicitly stated total years of experience if present (e.g. "3 years experience" -> 3), otherwise calculate from work experience dates. Default 0 only if neither is present.
                - If standalone "Responsibilities" / bulleted work items appear without a company name or dates, include them as an experience entry with company="Not specified" so demonstrated skills are preserved.
                - Return ONLY valid JSON. No markdown, no explanation, no code blocks.
                
                Return a JSON object with EXACTLY this structure:
                {
                  "name": "string or null",
                  "summary": "string or null",
                  "email": "string or null",
                  "phone": "string or null",
                  "location": "string or null",
                  "education": ["degree/institution strings"],
                  "experience": [
                    {
                      "company": "string",
                      "role": "string",
                      "duration": "string",
                      "responsibilities": ["list of responsibilities"]
                    }
                  ],
                  "projects": ["project name and one-line description"],
                  "skills": ["general skills"],
                  "programmingLanguages": ["Java", "Python", etc],
                  "frameworks": ["Spring Boot", "React", etc],
                  "databases": ["PostgreSQL", "MongoDB", etc],
                  "cloudPlatforms": ["AWS", "GCP", etc],
                  "devopsTools": ["Docker", "Kubernetes", etc],
                  "certifications": ["certification names"],
                  "achievements": ["achievement descriptions"],
                  "estimatedYearsOfExperience": 0
                }
                
                RESUME TEXT:
                ---
                %s
                ---
                """.formatted(resumeText);
    }

    /**
     * Basic keyword-based extraction as fallback when AI is unavailable.
     * This is intentionally simple — only used as a last resort.
     */
    private ResumeAnalysisResult basicExtraction(String text) {
        log.warn("[ResumeAnalysis] Using basic keyword extraction — AI unavailable");
        String safeText = text != null ? text : "";

        // Extract name heuristic: first non-empty line
        String[] lines = safeText.split("\\r?\\n");
        String name = null;
        for (String line : lines) {
            String trimmed = line.strip();
            if (trimmed.toLowerCase().startsWith("name:")) {
                name = trimmed.substring(5).strip();
                break;
            }
            if (!trimmed.isEmpty() && trimmed.length() < 60
                    && !trimmed.toLowerCase().contains("resume")
                    && !trimmed.toLowerCase().contains("curriculum")) {
                name = trimmed;
                break;
            }
        }

        // Look for email
        String email = null;
        for (String line : lines) {
            if (line.contains("@") && line.contains(".")) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}")
                        .matcher(line);
                if (m.find()) { email = m.group(); break; }
            }
        }

        // Look for known skills with word-boundary matching
        List<String> foundSkills = new java.util.ArrayList<>();
        String[] commonSkills = {
                "AWS", "GCP", "Azure", "Kubernetes", "K8s", "Terraform", "Docker", "Helm",
                "Java", "Python", "JavaScript", "TypeScript", "Go", "C++", "C#", "Rust",
                "Spring Boot", "Spring Security", "Spring Data JPA", "Hibernate", "JPA",
                "React", "Next.js", "Angular", "Vue.js", "Node.js", "Express", "Django", "FastAPI", "Flask",
                "HTML", "CSS", "Tailwind CSS", "PostgreSQL", "MySQL", "MongoDB", "Redis", "Elasticsearch", "SQL",
                "ArgoCD", "Prometheus", "Grafana", "CI/CD", "Linux", "Bash", "Git", "GitHub Actions",
                "GitLab CI", "Jenkins", "Ansible", "Nginx", "Maven", "Gradle", "Postman",
                "JUnit", "Mockito", "Testcontainers", "Microservices", "REST API", "GraphQL", "gRPC", "Kafka", "RabbitMQ"
        };
        for (String skill : commonSkills) {
            if (com.example.ats.service.JdAnalyzer.containsTerm(safeText, skill)) {
                foundSkills.add(skill);
            }
        }

        List<String> education = new java.util.ArrayList<>();
        List<String> certifications = new java.util.ArrayList<>();
        List<String> responsibilities = new java.util.ArrayList<>();
        for (String line : lines) {
            String trimmed = line.strip();
            String lLower = trimmed.toLowerCase();
            if (trimmed.startsWith("-") || trimmed.startsWith("*") || trimmed.startsWith("•")) {
                String clean = trimmed.replaceFirst("^[-*•]\\s*", "");
                if (!clean.isEmpty()) responsibilities.add(clean);
            }
            if (lLower.matches(".*\\b(b\\.tech|b\\.e\\.?|m\\.tech|b\\.sc|m\\.sc|bca|mca|bachelor|master|ph\\.d)\\b.*")) {
                education.add(trimmed.replaceFirst("^[-*•]\\s*", ""));
            }
            if (lLower.contains("certified") || lLower.startsWith("certification")) {
                certifications.add(trimmed.replaceFirst("^[-*•]\\s*", ""));
            }
        }

        int years = 0;
        java.util.regex.Matcher ym = java.util.regex.Pattern
                .compile("(?i)(\\d+)\\+?\\s*(?:to|-)?\\s*\\d*\\s*years?")
                .matcher(safeText);
        if (ym.find()) {
            try { years = Integer.parseInt(ym.group(1)); } catch (Exception ignored) {}
        }

        List<ResumeAnalysisResult.WorkExperience> experiences = responsibilities.isEmpty()
                ? List.of()
                : List.of(new ResumeAnalysisResult.WorkExperience("Extracted", "Experience", "", responsibilities));

        return new ResumeAnalysisResult(
                name, null, email, null, null,
                education, experiences, List.of(),
                foundSkills, List.of(), List.of(), List.of(),
                List.of(), List.of(), certifications, List.of(), years
        );
    }
}
