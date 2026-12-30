package com.careerforge.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * Normalizes skill names using a configurable alias dictionary.
 * Ensures "SpringBoot" and "Spring Boot" are treated as the same skill.
 * Case-insensitive matching.
 */
@Service
public class SkillNormalizerService {

    private static final Logger log = LoggerFactory.getLogger(SkillNormalizerService.class);

    /** Alias dictionary: all lowercase variant → canonical name */
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        // Java ecosystem
        ALIASES.put("springboot",            "Spring Boot");
        ALIASES.put("spring-boot",           "Spring Boot");
        ALIASES.put("spring boot",           "Spring Boot");
        ALIASES.put("spring",                "Spring Framework");
        ALIASES.put("spring framework",      "Spring Framework");
        ALIASES.put("jpa",                   "Spring Data JPA");
        ALIASES.put("spring data",           "Spring Data JPA");
        ALIASES.put("spring data jpa",       "Spring Data JPA");
        ALIASES.put("hibernate",             "Hibernate");
        ALIASES.put("java21",                "Java 21");
        ALIASES.put("java 21",               "Java 21");
        ALIASES.put("java",                  "Java");

        // JavaScript / TypeScript
        ALIASES.put("js",                    "JavaScript");
        ALIASES.put("javascript",            "JavaScript");
        ALIASES.put("ts",                    "TypeScript");
        ALIASES.put("typescript",            "TypeScript");
        ALIASES.put("nodejs",                "Node.js");
        ALIASES.put("node.js",               "Node.js");
        ALIASES.put("node js",               "Node.js");
        ALIASES.put("reactjs",               "React");
        ALIASES.put("react.js",              "React");
        ALIASES.put("react js",              "React");
        ALIASES.put("vuejs",                 "Vue.js");
        ALIASES.put("vue.js",                "Vue.js");

        // Python
        ALIASES.put("python3",               "Python");
        ALIASES.put("django",                "Django");
        ALIASES.put("fastapi",               "FastAPI");
        ALIASES.put("flask",                 "Flask");

        // Databases
        ALIASES.put("postgres",              "PostgreSQL");
        ALIASES.put("postgresql",            "PostgreSQL");
        ALIASES.put("mysql",                 "MySQL");
        ALIASES.put("mongodb",               "MongoDB");
        ALIASES.put("mongo",                 "MongoDB");
        ALIASES.put("redis",                 "Redis");
        ALIASES.put("elasticsearch",         "Elasticsearch");
        ALIASES.put("elastic",               "Elasticsearch");

        // Cloud
        ALIASES.put("aws",                   "AWS");
        ALIASES.put("amazon web services",   "AWS");
        ALIASES.put("gcp",                   "GCP");
        ALIASES.put("google cloud",          "GCP");
        ALIASES.put("google cloud platform", "GCP");
        ALIASES.put("azure",                 "Azure");
        ALIASES.put("microsoft azure",       "Azure");

        // DevOps
        ALIASES.put("docker",                "Docker");
        ALIASES.put("k8s",                   "Kubernetes");
        ALIASES.put("kubernetes",            "Kubernetes");
        ALIASES.put("kubectl",               "Kubernetes");
        ALIASES.put("ci/cd",                 "CI/CD");
        ALIASES.put("cicd",                  "CI/CD");
        ALIASES.put("github actions",        "GitHub Actions");
        ALIASES.put("jenkins",               "Jenkins");
        ALIASES.put("terraform",             "Terraform");

        // APIs / Protocols
        ALIASES.put("restapi",               "REST API");
        ALIASES.put("rest api",              "REST API");
        ALIASES.put("rest apis",             "REST API");
        ALIASES.put("restful api",           "REST API");
        ALIASES.put("restful apis",          "REST API");
        ALIASES.put("rest",                  "REST API");
        ALIASES.put("graphql",               "GraphQL");
        ALIASES.put("grpc",                  "gRPC");
        ALIASES.put("kafka",                 "Apache Kafka");
        ALIASES.put("apache kafka",          "Apache Kafka");
        ALIASES.put("golang",                "Go");
        ALIASES.put("nextjs",                "Next.js");
        ALIASES.put("next js",               "Next.js");
        ALIASES.put("tailwindcss",           "Tailwind CSS");
        ALIASES.put("tailwind",              "Tailwind CSS");
        ALIASES.put("docker-compose",        "Docker Compose");
        ALIASES.put("github action",         "GitHub Actions");

        // Testing
        ALIASES.put("junit",                 "JUnit");
        ALIASES.put("junit5",                "JUnit");
        ALIASES.put("junit 5",               "JUnit");
        ALIASES.put("mockito",               "Mockito");
        ALIASES.put("testcontainers",        "Testcontainers");

        // Concepts
        ALIASES.put("microservices",         "Microservices");
        ALIASES.put("micro services",        "Microservices");
        ALIASES.put("system design",         "System Design");
        ALIASES.put("oop",                   "Object-Oriented Programming");
        ALIASES.put("object oriented",       "Object-Oriented Programming");
        ALIASES.put("dsa",                   "Data Structures & Algorithms");
        ALIASES.put("data structures",       "Data Structures & Algorithms");
    }

    /**
     * Normalize a skill name to its canonical form.
     * Returns the canonical form if an alias is found, otherwise returns trimmed input.
     */
    public String normalize(String skill) {
        if (skill == null || skill.isBlank()) return skill;
        String lower = skill.strip().toLowerCase()
                .replaceAll("\\s+", " ")
                .replaceAll("[,.;:]+$", "")
                .trim();
        return ALIASES.getOrDefault(lower, toTitleCase(skill.strip().replaceAll("[,.;:]+$", "").trim()));
    }

    /**
     * Check if two skill names refer to the same skill after normalization.
     */
    public boolean isSameSkill(String skill1, String skill2) {
        return normalize(skill1).equalsIgnoreCase(normalize(skill2));
    }

    /**
     * Convert "java backend developer" → "Java Backend Developer"
     */
    private String toTitleCase(String input) {
        if (input == null || input.isBlank()) return input;
        String[] words = input.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (!sb.isEmpty()) sb.append(' ');
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                if (word.length() > 1) sb.append(word.substring(1).toLowerCase());
            }
        }
        return sb.toString();
    }
}
