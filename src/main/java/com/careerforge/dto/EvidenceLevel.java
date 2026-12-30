package com.careerforge.dto;

/**
 * Evidence level for a skill found (or not found) in a resume.
 * Used by the deterministic ScoringEngine — each level has a score multiplier.
 */
public enum EvidenceLevel {
    STRONG_EVIDENCE(1.00),   // Skill used in multiple projects with detail
    DEMONSTRATED(0.85),      // Skill used in at least one project
    CLAIMED_ONLY(0.50),      // Skill listed in skills section only
    WEAK_EVIDENCE(0.25),     // Mentioned in passing
    NOT_FOUND(0.00);         // Not present in resume

    private final double scoreMultiplier;

    EvidenceLevel(double scoreMultiplier) {
        this.scoreMultiplier = scoreMultiplier;
    }

    public double getScoreMultiplier() {
        return scoreMultiplier;
    }

    public String getEmoji() {
        return switch (this) {
            case STRONG_EVIDENCE -> "✅";
            case DEMONSTRATED    -> "✅";
            case CLAIMED_ONLY    -> "⚠️";
            case WEAK_EVIDENCE   -> "⚠️";
            case NOT_FOUND       -> "❌";
        };
    }

    public String getLabel() {
        return switch (this) {
            case STRONG_EVIDENCE -> "Strong";
            case DEMONSTRATED    -> "Demonstrated";
            case CLAIMED_ONLY    -> "Claimed Only";
            case WEAK_EVIDENCE   -> "Weak Evidence";
            case NOT_FOUND       -> "Not Found";
        };
    }
}
