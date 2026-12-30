package com.careerforge.dto;

import java.util.List;

/**
 * Structured result of AI resume analysis.
 * Extracted by ResumeAnalysisService from raw resume text.
 * The AI extracts this — Java scoring engine uses it.
 */
public record ResumeAnalysisResult(
        String name,
        String summary,
        String email,
        String phone,
        String location,
        List<String> education,
        List<WorkExperience> experience,
        List<String> projects,
        List<String> skills,
        List<String> programmingLanguages,
        List<String> frameworks,
        List<String> databases,
        List<String> cloudPlatforms,
        List<String> devopsTools,
        List<String> certifications,
        List<String> achievements,
        int estimatedYearsOfExperience
) {
    public record WorkExperience(
            String company,
            String role,
            String duration,
            List<String> responsibilities
    ) {}

    /** All technical skills combined from all categories. */
    public List<String> allTechnicalSkills() {
        var all = new java.util.ArrayList<String>();
        if (skills != null) all.addAll(skills);
        if (programmingLanguages != null) all.addAll(programmingLanguages);
        if (frameworks != null) all.addAll(frameworks);
        if (databases != null) all.addAll(databases);
        if (cloudPlatforms != null) all.addAll(cloudPlatforms);
        if (devopsTools != null) all.addAll(devopsTools);
        return all;
    }

    /** Null-safe project count. */
    public int projectCount() {
        return projects == null ? 0 : projects.size();
    }

    /** Null-safe certification count. */
    public int certificationCount() {
        return certifications == null ? 0 : certifications.size();
    }
}
