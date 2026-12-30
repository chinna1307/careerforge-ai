package com.example.ats.service;

import com.example.ats.model.CandidateProfile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ResumeAnalyzer {
    private static final Logger log = LoggerFactory.getLogger(ResumeAnalyzer.class);

    private final AiJsonService ai;
    private final ObjectMapper objectMapper;

    public ResumeAnalyzer(AiJsonService ai, ObjectMapper objectMapper) {
        this.ai = ai;
        this.objectMapper = objectMapper;
    }

    public CandidateProfile analyze(String resumeText) {
        String system = """
                You are an ATS resume extraction engine.
                Return ONLY valid JSON matching the requested fields.
                Extract only facts explicitly present in the resume.
                Never infer age, gender, race, religion, disability, marital status,
                or other protected characteristics.
                
                CRITICAL TYPE SPECIFICATIONS:
                - candidateName: string (the candidate's full name)
                - totalYearsExperience: number (e.g. 5.0)
                - relevantYearsExperience: number (e.g. 4.0)
                - skills: array of plain strings only (e.g. ["Java", "AWS", "Kubernetes"]). NEVER use objects!
                - responsibilities: array of plain strings only. NEVER use objects!
                - certifications: array of plain strings only (e.g. ["AWS Certified Solutions Architect"]). NEVER use objects!
                - education: array of plain strings only (e.g. ["B.Tech in Computer Science", "Master of Science"]). NEVER use objects!
                - domains: array of plain strings only (e.g. ["FinTech", "Healthcare"]). NEVER use objects!
                - tools: array of plain strings only (e.g. ["Git", "Docker", "Jenkins"]). NEVER use objects!
                Use empty arrays [] and 0 for unavailable values.
                """;

        String user = """
                Extract the candidate profile.

                Return a JSON object strictly following this structure:
                {
                  "candidateName": "Full Name",
                  "totalYearsExperience": 0.0,
                  "relevantYearsExperience": 0.0,
                  "skills": ["skill1", "skill2"],
                  "responsibilities": ["resp1", "resp2"],
                  "certifications": ["cert1"],
                  "education": ["degree1"],
                  "domains": ["domain1"],
                  "tools": ["tool1"]
                }

                Resume:
                %s
                """.formatted(resumeText);

        if (ai == null) {
            return heuristicExtract(resumeText);
        }

        try {
            String json = ai.generateRaw(system, user);
            return parseCandidateProfile(json);
        } catch (Exception e) {
            log.warn("[ResumeAnalyzer] AI extraction failed or returned malformed format: {} — falling back to deterministic heuristic parsing", e.getMessage());
            return heuristicExtract(resumeText);
        }
    }

    public CandidateProfile parseCandidateProfile(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            String name = extractString(root, "candidateName", "Candidate");
            double totalYears = extractDouble(root, "totalYearsExperience", 0.0);
            double relYears = extractDouble(root, "relevantYearsExperience", totalYears);
            List<String> skills = extractStringList(root, "skills");
            List<String> responsibilities = extractStringList(root, "responsibilities");
            List<String> certifications = extractStringList(root, "certifications");
            List<String> education = extractStringList(root, "education");
            List<String> domains = extractStringList(root, "domains");
            List<String> tools = extractStringList(root, "tools");

            return new CandidateProfile(name, totalYears, relYears, skills,
                    responsibilities, certifications, education, domains, tools);
        } catch (Exception e) {
            log.warn("[ResumeAnalyzer] Failed to deserialize candidate profile: {}", e.getMessage());
            throw new IllegalStateException("Failed to parse candidate profile JSON", e);
        }
    }

    private String extractString(JsonNode node, String fieldName, String defaultVal) {
        if (node == null || !node.has(fieldName) || node.get(fieldName).isNull()) {
            return defaultVal;
        }
        JsonNode f = node.get(fieldName);
        if (f.isTextual() && !f.asText().isBlank()) {
            return f.asText().trim();
        }
        return defaultVal;
    }

    private double extractDouble(JsonNode node, String fieldName, double defaultVal) {
        if (node == null || !node.has(fieldName) || node.get(fieldName).isNull()) {
            return defaultVal;
        }
        JsonNode f = node.get(fieldName);
        if (f.isNumber()) {
            return f.asDouble();
        }
        if (f.isTextual()) {
            try {
                Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(f.asText());
                if (m.find()) return Double.parseDouble(m.group(1));
            } catch (Exception ignored) {}
        }
        return defaultVal;
    }

    private List<String> extractStringList(JsonNode node, String fieldName) {
        List<String> result = new ArrayList<>();
        if (node == null || !node.has(fieldName) || node.get(fieldName).isNull()) {
            return result;
        }
        JsonNode f = node.get(fieldName);
        if (f.isArray()) {
            for (JsonNode item : f) {
                if (item.isTextual()) {
                    String text = item.asText().trim();
                    if (!text.isEmpty()) result.add(text);
                } else if (item.isObject()) {
                    // Flatten object representation, e.g. degree, institution, certification, name, title
                    StringBuilder sb = new StringBuilder();
                    for (String key : List.of("degree", "name", "title", "certification", "skill", "institution", "field")) {
                        if (item.has(key) && item.get(key).isTextual()) {
                            String val = item.get(key).asText().trim();
                            if (!val.isEmpty()) {
                                if (!sb.isEmpty()) sb.append(" - ");
                                sb.append(val);
                            }
                        }
                    }
                    if (sb.isEmpty()) {
                        item.fields().forEachRemaining(entry -> {
                            if (entry.getValue().isTextual()) {
                                String val = entry.getValue().asText().trim();
                                if (!val.isEmpty()) {
                                    if (!sb.isEmpty()) sb.append(" ");
                                    sb.append(val);
                                }
                            }
                        });
                    }
                    if (!sb.isEmpty()) {
                        result.add(sb.toString());
                    }
                } else if (!item.isNull()) {
                    result.add(item.asText().trim());
                }
            }
        } else if (f.isTextual()) {
            String text = f.asText().trim();
            for (String part : text.split("[,;]")) {
                if (!part.isBlank()) result.add(part.trim());
            }
        }
        return result;
    }

    private static final List<String> KNOWN_SKILLS = List.of(
            "AWS", "GCP", "Azure", "Kubernetes", "K8s", "Terraform", "Docker", "Helm",
            "Java", "Python", "JavaScript", "TypeScript", "Go", "C++", "C#", "Rust",
            "Spring Boot", "Spring Security", "Spring Data JPA", "Hibernate", "JPA",
            "React", "Next.js", "Angular", "Vue.js", "Node.js", "Express", "Django", "FastAPI", "Flask",
            "HTML", "CSS", "Tailwind CSS",
            "PostgreSQL", "MySQL", "MongoDB", "Redis", "Elasticsearch", "SQL", "Oracle",
            "ArgoCD", "Prometheus", "Grafana", "CI/CD", "Linux", "Bash", "Git", "GitHub Actions",
            "GitLab CI", "Jenkins", "Ansible", "Nginx", "Maven", "Gradle", "Postman",
            "JUnit", "Mockito", "Testcontainers", "Selenium", "Cypress",
            "Microservices", "REST API", "GraphQL", "gRPC", "Kafka", "RabbitMQ", "System Design"
    );

    private static final List<String> KNOWN_TOOLS = List.of(
            "GitHub Actions", "GitLab CI", "Jenkins", "Git", "Docker", "ArgoCD",
            "Prometheus", "Grafana", "Jira", "Postman", "Maven", "Gradle", "Ansible", "Terraform"
    );

    private CandidateProfile heuristicExtract(String text) {
        String safeText = text != null ? text : "";
        String[] lines = safeText.split("\r?\n");
        String name = "Candidate";
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.toLowerCase().startsWith("name:")) {
                name = trimmed.substring(5).trim();
                break;
            } else if (!trimmed.isEmpty() && trimmed.length() < 50
                    && !trimmed.toLowerCase().contains("resume")
                    && !trimmed.toLowerCase().contains("curriculum")) {
                name = trimmed;
                break;
            }
        }

        double years = 0.0;
        Pattern p = Pattern.compile("(?i)(\\d+(?:\\.\\d+)?)\\+?\\s*(?:to|-)?\\s*\\d*\\s*years?");
        Matcher m = p.matcher(safeText);
        if (m.find()) {
            try {
                years = Double.parseDouble(m.group(1));
            } catch (NumberFormatException ignored) {}
        }

        String lower = safeText.toLowerCase();
        List<String> foundSkills = new ArrayList<>();
        for (String skill : KNOWN_SKILLS) {
            if (JdAnalyzer.containsTerm(safeText, skill)) {
                foundSkills.add(skill);
            }
        }

        List<String> responsibilities = new ArrayList<>();
        List<String> education = new ArrayList<>();
        List<String> certifications = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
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

        List<String> domains = JdAnalyzer.extractDomains(lower);
        List<String> tools = new ArrayList<>();
        for (String tool : KNOWN_TOOLS) {
            if (JdAnalyzer.containsTerm(safeText, tool)) tools.add(tool);
        }

        return new CandidateProfile(
                name, years, years, foundSkills,
                responsibilities, certifications, education, domains, tools
        );
    }
}
