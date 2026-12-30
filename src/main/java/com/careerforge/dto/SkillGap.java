package com.careerforge.dto;

/**
 * A prioritized skill gap identified by SkillGapService.
 * Priority is determined by Java logic — not by the LLM.
 */
public record SkillGap(
        String skill,
        String normalizedSkill,
        Priority priority,
        boolean isMandatory,
        EvidenceLevel currentLevel,
        String reason
) {

    public enum Priority {
        HIGH,   // Mandatory + NOT_FOUND or CLAIMED_ONLY
        MEDIUM, // Mandatory + WEAK_EVIDENCE, or Preferred + NOT_FOUND
        LOW     // Preferred + CLAIMED_ONLY or WEAK_EVIDENCE
    }

    public String getPriorityEmoji() {
        return switch (priority) {
            case HIGH   -> "🔴";
            case MEDIUM -> "🟠";
            case LOW    -> "🟡";
        };
    }

    public String getMandatoryLabel() {
        return isMandatory ? " [MANDATORY]" : " [PREFERRED]";
    }
}
