package com.careerforge.service;

import com.careerforge.ai.provider.AiProvider;
import com.careerforge.dto.JobAnalysisResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Analyzes job descriptions (or role titles) using AI to extract structured requirements.
 * Clearly distinguishes MANDATORY vs PREFERRED skills.
 * If only a role title is given (not a full JD), marks the profile as INFERRED.
 */
@Service
public class JobAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(JobAnalysisService.class);

    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;

    public JobAnalysisService(AiProvider aiProvider, ObjectMapper objectMapper) {
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
    }

    /**
     * Analyze a job title + optional description.
     * @param jobTitle   e.g. "Junior Java Backend Developer"
     * @param jobDescription full JD text, or null/empty if only title given
     */
    public JobAnalysisResult analyze(String jobTitle, String jobDescription) {
        if (!aiProvider.isAvailable()) {
            log.info("[JobAnalysis] AI provider not available — using deterministic profile extraction");
            return defaultProfile(jobTitle, jobDescription);
        }

        boolean hasFullJd = jobDescription != null && jobDescription.length() > 100;
        String prompt = hasFullJd
                ? buildJdAnalysisPrompt(jobTitle, jobDescription)
                : buildRoleInferencePrompt(jobTitle);

        try {
            String response = aiProvider.generate(prompt);
            return parseResponse(response, jobTitle, jobDescription, hasFullJd);
        } catch (Exception e) {
            log.warn("[JobAnalysis] AI extraction failed: {} — using deterministic profile extraction", e.getMessage());
            return defaultProfile(jobTitle, jobDescription);
        }
    }

    private JobAnalysisResult parseResponse(String response, String jobTitle, String jobDescription, boolean hasFullJd) {
        String json = extractJson(response);
        try {
            JobAnalysisResult result = objectMapper.readValue(json, JobAnalysisResult.class);
        if (result.requiredYearsOfExperience() <= 0 && jobDescription != null && !jobDescription.isBlank()) {
                int explicit = ResumeAnalysisService.extractExplicitYears(jobDescription);
                if (explicit > 0) {
                    result = new JobAnalysisResult(
                            result.jobTitle(), result.seniority(), explicit, result.sourceType(),
                            result.mandatorySkills(), result.preferredSkills(),
                            result.mandatoryLanguages(), result.preferredLanguages(),
                            result.mandatoryFrameworks(), result.preferredFrameworks(),
                            result.mandatoryDatabases(), result.cloudPlatforms(), result.devopsTools(),
                            result.responsibilities(), result.educationRequirements(),
                            result.certifications(), result.domain(), result.summary()
                    );
                }
            }
            log.info("[JobAnalysis] Parsed job profile: {} mandatory skills, {} preferred",
                    result.allMandatorySkills().size(), result.allPreferredSkills().size());
            return result;
        } catch (JsonProcessingException e) {
            log.warn("[JobAnalysis] JSON parse failed: {}", e.getMessage());
            return defaultProfile(jobTitle, jobDescription);
        }
    }

    private String extractJson(String text) {
        if (text == null) return "{}";
        text = text.strip();
        if (text.startsWith("```json")) text = text.substring(7);
        if (text.startsWith("```"))     text = text.substring(3);
        if (text.endsWith("```"))       text = text.substring(0, text.length() - 3);
        int start = text.indexOf('{');
        int end   = text.lastIndexOf('}');
        if (start >= 0 && end > start) return text.substring(start, end + 1);
        return text.strip();
    }

    private String buildJdAnalysisPrompt(String jobTitle, String jdText) {
        return """
                You are an expert job description analyzer. Analyze this job description and extract requirements.
                
                IMPORTANT: Clearly separate MANDATORY (required) from PREFERRED (nice-to-have) skills.
                Look for keywords: "required", "must have", "minimum" → MANDATORY
                Keywords: "preferred", "nice to have", "bonus", "plus" → PREFERRED
                If not stated, use judgment based on industry norms.
                
                Return ONLY valid JSON with EXACTLY this structure:
                {
                  "jobTitle": "%s",
                  "seniority": "Junior|Mid|Senior|Lead",
                  "requiredYearsOfExperience": 0,
                  "sourceType": "JOB_DESCRIPTION",
                  "mandatorySkills": [],
                  "preferredSkills": [],
                  "mandatoryLanguages": ["Java", "Python", etc],
                  "preferredLanguages": [],
                  "mandatoryFrameworks": ["Spring Boot", etc],
                  "preferredFrameworks": [],
                  "mandatoryDatabases": ["PostgreSQL", etc],
                  "cloudPlatforms": [],
                  "devopsTools": [],
                  "responsibilities": ["key responsibility descriptions"],
                  "educationRequirements": [],
                  "certifications": [],
                  "domain": "FinTech|HealthTech|E-commerce|etc",
                  "summary": "one sentence job summary"
                }
                
                JOB DESCRIPTION:
                ---
                %s
                ---
                """.formatted(jobTitle, jdText);
    }

    private String buildRoleInferencePrompt(String jobTitle) {
        return """
                You are a career advisor with deep knowledge of tech job requirements.
                The user has provided only a job title (not a full JD).
                Create a realistic role profile based on industry standards.
                
                IMPORTANT: Mark sourceType as "INFERRED_ROLE_PROFILE" to show this is inferred.
                Focus on commonly required skills for this specific role.
                
                Return ONLY valid JSON with EXACTLY this structure:
                {
                  "jobTitle": "%s",
                  "seniority": "Junior|Mid|Senior|Lead",
                  "requiredYearsOfExperience": 0,
                  "sourceType": "INFERRED_ROLE_PROFILE",
                  "mandatorySkills": [],
                  "preferredSkills": [],
                  "mandatoryLanguages": [],
                  "preferredLanguages": [],
                  "mandatoryFrameworks": [],
                  "preferredFrameworks": [],
                  "mandatoryDatabases": [],
                  "cloudPlatforms": [],
                  "devopsTools": [],
                  "responsibilities": [],
                  "educationRequirements": [],
                  "certifications": [],
                  "domain": "",
                  "summary": "Inferred profile for: %s"
                }
                
                Job Title: %s
                """.formatted(jobTitle, jobTitle, jobTitle);
    }

    private JobAnalysisResult defaultProfile(String jobTitle) {
        return defaultProfile(jobTitle, null);
    }

    private JobAnalysisResult defaultProfile(String jobTitle, String jobDescription) {
        String safeJd = jobDescription != null ? jobDescription : "";
        String lowerTitle = (jobTitle != null ? jobTitle : "").toLowerCase();

        int years = 0;
        java.util.regex.Matcher ym = java.util.regex.Pattern
                .compile("(?i)(\\d+)\\+?\\s*(?:to|-)?\\s*\\d*\\s*years?")
                .matcher(safeJd);
        if (ym.find()) {
            try { years = Integer.parseInt(ym.group(1)); } catch (Exception ignored) {}
        }

        String seniority = years >= 6 ? "Senior" : (years >= 3 ? "Mid" : "Junior");
        if (lowerTitle.contains("senior") || lowerTitle.contains("lead")) seniority = "Senior";
        else if (lowerTitle.contains("intern") || lowerTitle.contains("fresher") || lowerTitle.contains("junior")) seniority = "Junior";

        List<String> mandatory = new java.util.ArrayList<>();
        List<String> preferred = new java.util.ArrayList<>();
        List<String> responsibilities = new java.util.ArrayList<>();
        List<String> education = new java.util.ArrayList<>();
        List<String> certifications = new java.util.ArrayList<>();

        String[] skillsCatalog = {
                "AWS", "GCP", "Azure", "Kubernetes", "K8s", "Terraform", "Docker", "Helm",
                "Java", "Python", "JavaScript", "TypeScript", "Go", "C++", "C#", "Rust",
                "Spring Boot", "Spring Security", "Spring Data JPA", "Hibernate", "JPA",
                "React", "Next.js", "Angular", "Vue.js", "Node.js", "Express", "Django", "FastAPI", "Flask",
                "HTML", "CSS", "Tailwind CSS", "PostgreSQL", "MySQL", "MongoDB", "Redis", "Elasticsearch", "SQL",
                "ArgoCD", "Prometheus", "Grafana", "CI/CD", "Linux", "Bash", "Git", "GitHub Actions",
                "GitLab CI", "Jenkins", "Ansible", "Nginx", "Maven", "Gradle", "Postman",
                "JUnit", "Mockito", "Testcontainers", "Microservices", "REST API", "GraphQL", "gRPC", "Kafka", "RabbitMQ"
        };

        String section = "general";
        for (String rawLine : safeJd.split("\\r?\\n")) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty()) continue;
            String lLower = trimmed.toLowerCase();
            if (lLower.startsWith("preferred") || lLower.contains("nice to have") || lLower.contains("good to have") || lLower.startsWith("bonus")) {
                section = "preferred";
            } else if (lLower.startsWith("mandatory") || lLower.startsWith("required") || lLower.startsWith("must have") || lLower.startsWith("requirements")) {
                section = "mandatory";
            } else if (lLower.startsWith("responsibilities")) {
                section = "responsibilities";
                continue;
            } else if (lLower.startsWith("education")) {
                section = "education";
                continue;
            } else if (lLower.startsWith("certifications")) {
                section = "certifications";
                continue;
            } else if (lLower.startsWith("tools") || lLower.startsWith("domain:")) {
                section = "tools";
            }

            if (section.equals("responsibilities")) {
                responsibilities.add(trimmed.replaceFirst("^[-*•]\\s*", ""));
            } else if (trimmed.startsWith("-") || trimmed.startsWith("*") || trimmed.startsWith("•")) {
                responsibilities.add(trimmed.replaceFirst("^[-*•]\\s*", ""));
            } else if (section.equals("education")) {
                education.add(trimmed);
            } else if (section.equals("certifications")) {
                certifications.add(trimmed);
            }

            for (String s : skillsCatalog) {
                if (com.example.ats.service.JdAnalyzer.containsTerm(trimmed, s)) {
                    if (section.equals("preferred")) {
                        if (!preferred.contains(s) && !mandatory.contains(s)) preferred.add(s);
                    } else if (!section.equals("tools")) {
                        if (!mandatory.contains(s)) mandatory.add(s);
                    }
                }
            }
        }

        if (mandatory.isEmpty() && preferred.isEmpty()) {
            for (String s : skillsCatalog) {
                if (com.example.ats.service.JdAnalyzer.containsTerm(safeJd + " " + (jobTitle != null ? jobTitle : ""), s)) {
                    mandatory.add(s);
                }
            }
        }

        if (mandatory.isEmpty()) {
            boolean isJava = com.example.ats.service.JdAnalyzer.containsTerm(lowerTitle, "java");
            mandatory = isJava ? List.of("Java", "Spring Boot", "REST API", "SQL") : List.of("Programming");
        }

        List<String> domains = com.example.ats.service.JdAnalyzer.extractDomains(safeJd.toLowerCase());
        String domain = domains.isEmpty() ? "Technology" : domains.get(0);

        return new JobAnalysisResult(
                jobTitle != null ? jobTitle : "Target Role",
                seniority,
                years,
                JobAnalysisResult.SourceType.JOB_DESCRIPTION,
                mandatory,
                preferred,
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), responsibilities, education, certifications,
                domain,
                "Extracted profile for " + jobTitle
        );
    }
}
