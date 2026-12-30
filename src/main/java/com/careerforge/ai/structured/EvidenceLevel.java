package com.careerforge.ai.structured;

/**
 * Classifies the strength of evidence for a skill found in a resume.
 * NEVER fabricate evidence — if absent, return NOT_FOUND.
 */
public enum EvidenceLevel {

    /** Skill used in multiple projects with depth and detail */
    STRONG_EVIDENCE(1.0),

    /** Skill used in at least one concrete project */
    DEMONSTRATED(0.85),

    /** Skill appears in skills section only — no project backing */
    CLAIMED_ONLY(0.50),

    /** Skill mentioned in passing without context */
    WEAK_EVIDENCE(0.25),

    /** Skill not present anywhere in the resume */
    NOT_FOUND(0.0);

    private final double scoreMultiplier;

    EvidenceLevel(double scoreMultiplier) {
        this.scoreMultiplier = scoreMultiplier;
    }

    public double getScoreMultiplier() {
        return scoreMultiplier;
    }
}
