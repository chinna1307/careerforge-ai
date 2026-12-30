package com.careerforge.ai.structured;

import java.util.List;

/**
 * Output of JobMatchAgent — per-skill evidence + role alignment.
 */
public record JobMatchResult(
        List<SkillMatch> matchedSkills,
        List<SkillMatch> partialMatches,
        List<SkillMatch> missingSkills,
        List<String> mandatoryGaps,
        double roleAlignmentScore,       // 0.0 – 100.0
        String roleAlignmentExplanation
) {

    public record SkillMatch(
            String requiredSkill,
            String normalizedSkill,
            MatchStatus status,
            EvidenceLevel evidenceLevel,
            String evidenceContext,
            boolean isMandatory
    ) {}

    public enum MatchStatus {
        STRONG,        // EvidenceLevel: STRONG_EVIDENCE or DEMONSTRATED
        PARTIAL,       // EvidenceLevel: CLAIMED_ONLY or WEAK_EVIDENCE
        NOT_FOUND      // EvidenceLevel: NOT_FOUND
    }
}
