package com.careerforge.dto;

/**
 * Interview evaluation result — scores are set by AI evaluation agent.
 */
public record InterviewEvaluationResult(
        int technicalScore,      // 0–10
        int depthScore,          // 0–10
        int clarityScore,        // 0–10
        int completenessScore,   // 0–10
        double overallScore,     // 0–10 weighted average
        String strengths,
        String missingPoints,
        String feedback,
        boolean hasNextQuestion,
        String nextQuestion      // null if interview complete
) {}
