package com.careerforge.dto;

import java.util.List;

/**
 * Deterministic career score — ALL values calculated by Java ScoringEngine.
 * The LLM has ZERO role in any of these numbers.
 * The LLM is only used to generate the 'explanation' field AFTER scores are set.
 */
public record CareerScore(
        int totalScore,                  // 0–100 weighted total
        int technicalSkillsScore,        // 0–100 component
        int projectEvidenceScore,        // 0–100 component
        int experienceAlignmentScore,    // 0–100 component
        int roleAlignmentScore,          // 0–100 component
        int resumeQualityScore,          // 0–100 component
        int educationScore,              // 0–100 component
        List<String> strengths,
        List<String> weaknesses,
        List<String> mandatoryGaps,      // mandatory skills completely missing
        String explanation               // AI-generated explanation of the deterministic score
) {
    /** User-friendly readiness band. */
    public String getReadinessBand() {
        if (totalScore >= 85) return "Highly Ready";
        if (totalScore >= 70) return "Ready";
        if (totalScore >= 55) return "Developing";
        if (totalScore >= 40) return "Early Stage";
        return "Needs Significant Work";
    }

    public String getReadinessEmoji() {
        if (totalScore >= 85) return "🟢";
        if (totalScore >= 70) return "🟡";
        if (totalScore >= 55) return "🟠";
        return "🔴";
    }
}
