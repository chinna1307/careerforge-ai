package com.careerforge.ai.structured;

import java.util.List;

/**
 * AI-generated interview question, always grounded in resume + job context.
 */
public record InterviewQuestion(
        String questionId,
        String questionText,
        String topic,
        Difficulty difficulty,
        String resumeContext,    // which part of resume this question relates to
        String rationale         // why this question was chosen
) {

    public enum Difficulty {
        EASY, MEDIUM, HARD, EXPERT
    }
}
