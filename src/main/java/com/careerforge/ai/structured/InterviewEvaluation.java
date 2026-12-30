package com.careerforge.ai.structured;

import java.util.List;

/**
 * Evaluation of a single interview answer — produced by InterviewEvaluationAgent.
 * Scores are 0–10 per dimension. Overall is the weighted average.
 */
public record InterviewEvaluation(
        String questionId,
        int technicalScore,       // 0–10 technical correctness
        int depthScore,           // 0–10 depth of answer
        int clarityScore,         // 0–10 clarity of explanation
        int completenessScore,    // 0–10 completeness
        double overallScore,      // 0–10 weighted average
        List<String> strengths,
        List<String> missingPoints,
        List<String> improvements,
        String feedback,          // concise actionable feedback
        InterviewQuestion.Difficulty suggestedNextDifficulty
) {}
