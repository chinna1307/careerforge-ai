package com.example.ats.service;

import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class SkillNormalizer {
    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        // Hashira1 aliases
        ALIASES.put("k8s", "kubernetes");
        ALIASES.put("kubernetes cluster", "kubernetes");
        ALIASES.put("kubectl", "kubernetes");
        ALIASES.put("eks", "amazon eks");
        ALIASES.put("amazon web services", "aws");
        ALIASES.put("aks", "azure kubernetes service");
        ALIASES.put("gke", "google kubernetes engine");
        ALIASES.put("iac", "infrastructure as code");
        ALIASES.put("ci cd", "ci/cd");
        ALIASES.put("cicd", "ci/cd");

        // CareerForge skill dictionary merged (canonical lowercase)
        ALIASES.put("springboot", "spring boot");
        ALIASES.put("spring-boot", "spring boot");
        ALIASES.put("spring boot", "spring boot");
        ALIASES.put("spring", "spring framework");
        ALIASES.put("spring framework", "spring framework");
        ALIASES.put("jpa", "spring data jpa");
        ALIASES.put("spring data", "spring data jpa");
        ALIASES.put("spring data jpa", "spring data jpa");
        ALIASES.put("hibernate", "hibernate");
        ALIASES.put("java21", "java 21");
        ALIASES.put("java 21", "java 21");
        ALIASES.put("java", "java");

        ALIASES.put("js", "javascript");
        ALIASES.put("javascript", "javascript");
        ALIASES.put("ts", "typescript");
        ALIASES.put("typescript", "typescript");
        ALIASES.put("nodejs", "node.js");
        ALIASES.put("node.js", "node.js");
        ALIASES.put("node js", "node.js");
        ALIASES.put("reactjs", "react");
        ALIASES.put("react.js", "react");
        ALIASES.put("react js", "react");
        ALIASES.put("vuejs", "vue.js");
        ALIASES.put("vue.js", "vue.js");

        ALIASES.put("python3", "python");
        ALIASES.put("django", "django");
        ALIASES.put("fastapi", "fastapi");
        ALIASES.put("flask", "flask");

        ALIASES.put("postgres", "postgresql");
        ALIASES.put("postgresql", "postgresql");
        ALIASES.put("mysql", "mysql");
        ALIASES.put("mongodb", "mongodb");
        ALIASES.put("mongo", "mongodb");
        ALIASES.put("redis", "redis");
        ALIASES.put("elasticsearch", "elasticsearch");
        ALIASES.put("elastic", "elasticsearch");

        ALIASES.put("aws", "aws");
        ALIASES.put("gcp", "gcp");
        ALIASES.put("google cloud", "gcp");
        ALIASES.put("google cloud platform", "gcp");
        ALIASES.put("azure", "azure");
        ALIASES.put("microsoft azure", "azure");

        ALIASES.put("docker", "docker");
        ALIASES.put("github actions", "github actions");
        ALIASES.put("jenkins", "jenkins");
        ALIASES.put("terraform", "terraform");

        ALIASES.put("restapi", "rest api");
        ALIASES.put("rest api", "rest api");
        ALIASES.put("rest apis", "rest api");
        ALIASES.put("restful api", "rest api");
        ALIASES.put("restful apis", "rest api");
        ALIASES.put("rest", "rest api");
        ALIASES.put("graphql", "graphql");
        ALIASES.put("grpc", "grpc");
        ALIASES.put("kafka", "apache kafka");
        ALIASES.put("apache kafka", "apache kafka");
        ALIASES.put("github action", "github actions");
        ALIASES.put("gitlab ci/cd", "gitlab ci");
        ALIASES.put("docker-compose", "docker compose");
        ALIASES.put("nextjs", "next.js");
        ALIASES.put("next js", "next.js");
        ALIASES.put("angularjs", "angular");
        ALIASES.put("tailwind", "tailwind css");
        ALIASES.put("tailwindcss", "tailwind css");
        ALIASES.put("dotnet", ".net");
        ALIASES.put("asp.net", ".net");
        ALIASES.put("golang", "go");
        ALIASES.put("py", "python");

        ALIASES.put("junit", "junit");
        ALIASES.put("junit5", "junit");
        ALIASES.put("junit 5", "junit");
        ALIASES.put("mockito", "mockito");
        ALIASES.put("testcontainers", "testcontainers");

        ALIASES.put("microservices", "microservices");
        ALIASES.put("micro services", "microservices");
        ALIASES.put("system design", "system design");
        ALIASES.put("oop", "object-oriented programming");
        ALIASES.put("object oriented", "object-oriented programming");
        ALIASES.put("dsa", "data structures & algorithms");
        ALIASES.put("data structures", "data structures & algorithms");
    }

    public String normalize(String skill) {
        if (skill == null) return "";
        String value = skill.toLowerCase().trim()
                .replaceAll("\\s+", " ")
                .replaceAll("[,.;:]+$", "")
                .trim();
        return ALIASES.getOrDefault(value, value);
    }
}
