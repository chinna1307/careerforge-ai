package com.example.ats.service;

import com.example.ats.model.JobDescriptionProfile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class JdAnalyzer {
    private static final Logger log = LoggerFactory.getLogger(JdAnalyzer.class);

    private final AiJsonService ai;
    private final ObjectMapper objectMapper;

    public JdAnalyzer(AiJsonService ai, ObjectMapper objectMapper) {
        this.ai = ai;
        this.objectMapper = objectMapper;
    }

    public JobDescriptionProfile analyze(String jdText) {
        String system = """
                You are an ATS job-description extraction engine.
                Return ONLY valid JSON matching the requested fields.
                Do not invent requirements.
                Separate mandatory and preferred skills.
                Ignore protected characteristics and personal information.
                
                CRITICAL TYPE SPECIFICATIONS:
                - jobTitle: string
                - requiredYearsOfExperience: number (integer)
                - mandatorySkills: array of plain strings only. NEVER use objects!
                - preferredSkills: array of plain strings only. NEVER use objects!
                - responsibilities: array of plain strings only. NEVER use objects!
                - certifications: array of plain strings only. NEVER use objects!
                - education: array of plain strings only. NEVER use objects!
                - domains: array of plain strings only. NEVER use objects!
                - tools: array of plain strings only. NEVER use objects!
                Use empty arrays [] and 0 for unavailable values.
                """;

        String user = """
                Analyze this job description.

                Return a JSON object strictly following this structure:
                {
                  "jobTitle": "Job Title",
                  "requiredYearsOfExperience": 0,
                  "mandatorySkills": ["skill1", "skill2"],
                  "preferredSkills": ["skill3"],
                  "responsibilities": ["resp1"],
                  "certifications": ["cert1"],
                  "education": ["degree1"],
                  "domains": ["domain1"],
                  "tools": ["tool1"]
                }

                JD:
                %s
                """.formatted(jdText);

        if (ai == null) {
            return heuristicExtract(jdText);
        }

        try {
            String json = ai.generateRaw(system, user);
            return parseJdProfile(json);
        } catch (Exception e) {
            log.warn("[JdAnalyzer] AI extraction failed or returned malformed format: {} — falling back to deterministic heuristic parsing", e.getMessage());
            return heuristicExtract(jdText);
        }
    }

    public JobDescriptionProfile parseJdProfile(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            String title = extractString(root, "jobTitle", "Software Engineer");
            int years = (int) Math.round(extractDouble(root, "requiredYearsOfExperience", 0.0));
            List<String> mandatory = extractStringList(root, "mandatorySkills");
            List<String> preferred = extractStringList(root, "preferredSkills");
            List<String> responsibilities = extractStringList(root, "responsibilities");
            List<String> certifications = extractStringList(root, "certifications");
            List<String> education = extractStringList(root, "education");
            List<String> domains = extractStringList(root, "domains");
            List<String> tools = extractStringList(root, "tools");

            return new JobDescriptionProfile(title, years, mandatory, preferred,
                    responsibilities, certifications, education, domains, tools);
        } catch (Exception e) {
            log.warn("[JdAnalyzer] Failed to deserialize JD profile: {}", e.getMessage());
            throw new IllegalStateException("Failed to parse JD profile JSON", e);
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

    public static boolean containsTerm(String text, String term) {
        if (text == null || term == null || term.isBlank()) return false;
        String pattern = "(?<![A-Za-z0-9+#])" + Pattern.quote(term) + "(?![A-Za-z0-9+#])";
        return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text).find();
    }

    private JobDescriptionProfile heuristicExtract(String text) {
        String safeText = text != null ? text : "";
        String[] lines = safeText.split("\r?\n");
        String title = "Software Engineer";
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.equalsIgnoreCase("job description")) continue;
            if (trimmed.toLowerCase().startsWith("job title:")) {
                title = trimmed.substring(10).trim();
                break;
            }
            if (trimmed.length() < 80) {
                title = trimmed;
                break;
            }
        }

        int years = 0;
        Pattern p = Pattern.compile("(?i)(\\d+)\\+?\\s*(?:to|-)?\\s*\\d*\\s*years?");
        Matcher m = p.matcher(safeText);
        if (m.find()) {
            try {
                years = Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {}
        }

        List<String> foundMandatory = new ArrayList<>();
        List<String> foundPreferred = new ArrayList<>();
        List<String> responsibilities = new ArrayList<>();
        List<String> education = new ArrayList<>();
        List<String> certifications = new ArrayList<>();
        String lower = safeText.toLowerCase();

        String section = "general";
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String lLower = trimmed.toLowerCase();

            if (lLower.startsWith("preferred") || lLower.contains("nice to have") || lLower.contains("good to have") || lLower.startsWith("bonus")) {
                section = "preferred";
            } else if (lLower.startsWith("mandatory") || lLower.startsWith("required") || lLower.startsWith("must have") || lLower.startsWith("requirements")) {
                section = "mandatory";
            } else if (lLower.startsWith("responsibilities") || lLower.startsWith("what you will do")) {
                section = "responsibilities";
                continue;
            } else if (lLower.startsWith("education") || lLower.startsWith("qualifications:")) {
                section = "education";
                continue;
            } else if (lLower.startsWith("certifications")) {
                section = "certifications";
                continue;
            } else if (lLower.startsWith("tools") || lLower.startsWith("domain:")) {
                section = "tools";
            }

            if (section.equals("responsibilities") && !trimmed.startsWith("-")) {
                responsibilities.add(trimmed);
            } else if (trimmed.startsWith("-") || trimmed.startsWith("*") || trimmed.startsWith("•")) {
                String clean = trimmed.replaceFirst("^[-*•]\\s*", "");
                if (!clean.isEmpty()) responsibilities.add(clean);
            }
            if (section.equals("education")) {
                education.add(trimmed.replaceFirst("^[-*•]\\s*", ""));
            } else if (section.equals("certifications")) {
                certifications.add(trimmed.replaceFirst("^[-*•]\\s*", ""));
            }

            for (String skill : KNOWN_SKILLS) {
                if (containsTerm(trimmed, skill)) {
                    if (section.equals("preferred")) {
                        if (!foundPreferred.contains(skill) && !foundMandatory.contains(skill)) {
                            foundPreferred.add(skill);
                        }
                    } else if (!section.equals("tools")) {
                        if (!foundMandatory.contains(skill)) {
                            foundMandatory.add(skill);
                        }
                    }
                }
            }
        }

        if (foundMandatory.isEmpty() && foundPreferred.isEmpty()) {
            for (String skill : KNOWN_SKILLS) {
                if (containsTerm(safeText, skill)) {
                    foundMandatory.add(skill);
                }
            }
        }

        List<String> domains = extractDomains(lower);
        List<String> tools = new ArrayList<>();
        for (String tool : KNOWN_TOOLS) {
            if (containsTerm(safeText, tool)) tools.add(tool);
        }

        return new JobDescriptionProfile(
                title, years, foundMandatory, foundPreferred,
                responsibilities, certifications, education, domains, tools
        );
    }

    public static List<String> extractDomains(String lower) {
        List<String> domains = new ArrayList<>();
        if (lower.contains("fintech") || lower.contains("banking") || lower.contains("payments")) domains.add("FinTech");
        if (lower.contains("healthcare") || lower.contains("healthtech")) domains.add("HealthTech");
        if (lower.contains("ecommerce") || lower.contains("e-commerce") || lower.contains("retail")) domains.add("E-commerce");
        if (lower.contains("saas")) domains.add("SaaS");
        if (lower.contains("edtech")) domains.add("EdTech");
        return domains;
    }
}
