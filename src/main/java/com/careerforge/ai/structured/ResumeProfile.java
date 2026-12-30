package com.careerforge.ai.structured;

import java.util.List;

/**
 * Structured output produced by ResumeIntelligenceAgent.
 * All fields extracted solely from resume text — no fabrication.
 */
public record ResumeProfile(
        String candidateName,
        String summary,
        String email,
        String phone,
        String location,
        List<Education> education,
        List<Experience> experience,
        List<Project> projects,
        List<SkillEvidence> skills,
        List<String> programmingLanguages,
        List<String> frameworks,
        List<String> databases,
        List<String> cloudPlatforms,
        List<String> devopsTools,
        List<String> certifications,
        List<String> achievements,
        int estimatedYearsOfExperience,
        ResumeQualityMetrics qualityMetrics
) {

    public record Education(
            String institution,
            String degree,
            String field,
            String graduationYear
    ) {}

    public record Experience(
            String company,
            String role,
            String duration,
            List<String> responsibilities,
            List<String> technologiesUsed
    ) {}

    public record Project(
            String name,
            String description,
            List<String> technologies,
            String impact,
            String link
    ) {}

    public record ResumeQualityMetrics(
            int quantifiedAchievements,   // number of achievements with numbers
            boolean hasGithubOrPortfolio,
            boolean hasClearSummary,
            boolean hasQuantifiedImpact,
            int totalProjects,
            int score                      // 0-100 resume quality score
    ) {}
}
