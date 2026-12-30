package com.careerforge.ai.structured;

/**
 * Evidence record for a single skill extracted from a resume.
 * The evidence field must be a direct quote or reference from the resume text.
 */
public record SkillEvidence(
        String skill,
        String normalizedSkill,
        EvidenceLevel evidenceLevel,
        String evidence,       // exact context from resume (quote or reference)
        String explanation     // why this classification was made
) {}
