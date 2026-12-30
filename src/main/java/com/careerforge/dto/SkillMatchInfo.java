package com.careerforge.dto;

/**
 * Per-skill match result from SkillMatcherService.
 */
public record SkillMatchInfo(
        String requiredSkill,
        String normalizedSkill,
        MatchStatus status,
        EvidenceLevel evidenceLevel,
        boolean isMandatory,
        String evidenceContext   // e.g. "Used in Project X" or "Listed in skills section"
) {

    public enum MatchStatus {
        STRONG,   // DEMONSTRATED or STRONG_EVIDENCE
        PARTIAL,  // CLAIMED_ONLY or WEAK_EVIDENCE
        MISSING   // NOT_FOUND
    }

    public String getStatusEmoji() {
        return switch (status) {
            case STRONG  -> "✅";
            case PARTIAL -> "⚠️";
            case MISSING -> "❌";
        };
    }
}
