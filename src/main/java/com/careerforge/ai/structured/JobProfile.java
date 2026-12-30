package com.careerforge.ai.structured;

import java.util.List;

/**
 * Structured output produced by JobDescriptionAgent.
 * Separates MANDATORY requirements from PREFERRED requirements.
 */
public record JobProfile(
        String jobTitle,
        String seniority,
        String requiredExperience,
        SourceType sourceType,
        List<String> mandatorySkills,
        List<String> preferredSkills,
        List<String> mandatoryLanguages,
        List<String> preferredLanguages,
        List<String> mandatoryFrameworks,
        List<String> preferredFrameworks,
        List<String> mandatoryDatabases,
        List<String> preferredDatabases,
        List<String> cloudPlatforms,
        List<String> devopsTools,
        List<String> responsibilities,
        List<String> educationRequirements,
        List<String> certifications,
        String domain,
        String summary
) {

    public enum SourceType {
        /** User provided actual job description text */
        JOB_DESCRIPTION,
        /** Only a role title was provided — profile is inferred */
        INFERRED_ROLE_PROFILE
    }
}
