package com.careerforge.ai.structured;

import java.util.List;

/**
 * Deterministic career score — calculated by Java ScoringEngine, NOT by the LLM.
 * The LLM only produces the natural-language explanation after the score is calculated.
 */
public record CareerScoreResult(
        int totalScore,                 // 0 – 100
        int technicalSkillsScore,       // 0 – 100
        int projectEvidenceScore,       // 0 – 100
        int experienceAlignmentScore,   // 0 – 100
        int roleAlignmentScore,         // 0 – 100
        int resumeQualityScore,         // 0 – 100
        int educationCertificationScore,// 0 – 100
        List<String> strengths,
        List<String> weaknesses,
        List<String> mandatoryGaps,
        String explanation,             // AI-generated explanation of the deterministic score
        ScoreWeights weightsUsed
) {
    public record ScoreWeights(
            double technicalSkills,
            double projectEvidence,
            double experienceAlignment,
            double roleAlignment,
            double resumeQuality,
            double educationCertification
    ) {}
}
