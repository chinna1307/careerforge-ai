package com.careerforge.ai.structured;

import java.util.List;

/**
 * A prioritized skill gap with reason and improvement context.
 */
public record SkillGapResult(
        String skill,
        String normalizedSkill,
        Priority priority,
        boolean isMandatory,
        EvidenceLevel currentEvidenceLevel,
        String reason,
        String targetEvidenceLevel,
        List<String> suggestedResources
) {

    public enum Priority {
        HIGH,    // Mandatory for role AND currently NOT_FOUND or CLAIMED_ONLY
        MEDIUM,  // Preferred for role OR mandatory but WEAK_EVIDENCE
        LOW      // Nice-to-have, not urgent for current target role
    }
}
