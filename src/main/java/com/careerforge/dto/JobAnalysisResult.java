package com.careerforge.dto;

import java.util.List;

/**
 * Structured result of AI job description analysis.
 * MANDATORY vs PREFERRED skills are always kept separate.
 */
public record JobAnalysisResult(
        String jobTitle,
        String seniority,
        int requiredYearsOfExperience,
        SourceType sourceType,
        List<String> mandatorySkills,
        List<String> preferredSkills,
        List<String> mandatoryLanguages,
        List<String> preferredLanguages,
        List<String> mandatoryFrameworks,
        List<String> preferredFrameworks,
        List<String> mandatoryDatabases,
        List<String> cloudPlatforms,
        List<String> devopsTools,
        List<String> responsibilities,
        List<String> educationRequirements,
        List<String> certifications,
        String domain,
        String summary
) {
    public enum SourceType {
        JOB_DESCRIPTION,     // User provided actual JD text
        INFERRED_ROLE_PROFILE // Only a role title given — profile inferred by AI
    }

    /** All mandatory skills combined from all categories. */
    public List<String> allMandatorySkills() {
        var all = new java.util.ArrayList<String>();
        if (mandatorySkills != null) all.addAll(mandatorySkills);
        if (mandatoryLanguages != null) all.addAll(mandatoryLanguages);
        if (mandatoryFrameworks != null) all.addAll(mandatoryFrameworks);
        if (mandatoryDatabases != null) all.addAll(mandatoryDatabases);
        return all;
    }

    /** All preferred skills combined from all categories. */
    public List<String> allPreferredSkills() {
        var all = new java.util.ArrayList<String>();
        if (preferredSkills != null) all.addAll(preferredSkills);
        if (preferredLanguages != null) all.addAll(preferredLanguages);
        if (preferredFrameworks != null) all.addAll(preferredFrameworks);
        if (cloudPlatforms != null) all.addAll(cloudPlatforms);
        if (devopsTools != null) all.addAll(devopsTools);
        return all;
    }
}
