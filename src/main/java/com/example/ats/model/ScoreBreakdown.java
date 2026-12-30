package com.example.ats.model;

public record ScoreBreakdown(
        double technicalSkills,
        double responsibilities,
        double relevantExperience,
        double yearsExperience,
        double domainExperience,
        double education,
        double certifications,
        double tools,
        double seniority
) {
    public double total() {
        return Math.round((technicalSkills + responsibilities + relevantExperience
                + yearsExperience + domainExperience + education
                + certifications + tools + seniority) * 100.0) / 100.0;
    }
}
