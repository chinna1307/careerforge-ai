package com.careerforge.service;

import com.careerforge.ai.provider.AiProvider;
import com.careerforge.dto.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Manages the adaptive mock interview flow.
 * - Generates resume-specific questions using AI
 * - Evaluates answers with structured scoring
 * - Adapts next question difficulty based on performance
 *
 * State (question history, difficulty) is managed by SessionStore.
 */
@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);

    @Value("${careerforge.interview.max-questions:6}")
    private int maxQuestions = 6;

    private final AiProvider aiProvider;
    private final ObjectMapper objectMapper;

    public InterviewService(AiProvider aiProvider, ObjectMapper objectMapper) {
        this.aiProvider = aiProvider;
        this.objectMapper = objectMapper;
    }

    /**
     * Generate the first interview question, grounded in the resume and job.
     */
    public String generateFirstQuestion(ResumeAnalysisResult resume, JobAnalysisResult job,
                                        List<SkillGap> gaps) {
        String topSkills = resume.allTechnicalSkills().stream().limit(5)
                .collect(Collectors.joining(", "));
        String topGaps = gaps.stream().limit(2).map(SkillGap::skill)
                .collect(Collectors.joining(", "));
        String projects = resume.projects() == null || resume.projects().isEmpty()
                ? "No specific projects listed"
                : String.join(", ", resume.projects().stream().limit(2).toList());

        String prompt = """
                You are a senior technical interviewer conducting a job interview.
                
                CANDIDATE PROFILE:
                - Top skills: %s
                - Listed projects: %s
                - Target role: %s (%s)
                - Skill gaps to probe: %s
                
                INSTRUCTIONS:
                Generate ONE specific technical interview question.
                The question MUST reference something from the candidate's resume (project, skill, or experience).
                Difficulty: MEDIUM
                DO NOT ask generic questions. Make it personal to this candidate's background.
                
                Return ONLY the question text. No preamble, no explanation.
                """.formatted(topSkills, projects, job.jobTitle(), job.seniority(), topGaps);

        try {
            return aiProvider.generate(prompt).strip();
        } catch (Exception e) {
            log.warn("[Interview] AI unavailable for question generation: {}", e.getMessage());
            return generateFallbackQuestion(resume, job);
        }
    }

    /**
     * Generate an adaptive next question based on the previous answer evaluation.
     */
    public String generateNextQuestion(ResumeAnalysisResult resume, JobAnalysisResult job,
                                       List<SkillGap> gaps, List<String> previousQA,
                                       double lastScore) {
        String difficulty = lastScore >= 7.0 ? "HARD" : lastScore >= 5.0 ? "MEDIUM" : "EASY (fundamental)";
        String direction = lastScore >= 7.0
                ? "The candidate answered well — increase difficulty."
                : "The candidate struggled — ask a more fundamental follow-up to diagnose the gap.";

        String historyStr = String.join("\n---\n", previousQA.stream().limit(4).toList());
        String topGaps = gaps.stream().limit(2).map(SkillGap::skill).collect(Collectors.joining(", "));

        String prompt = """
                You are a senior technical interviewer conducting an adaptive interview.
                
                TARGET ROLE: %s
                SKILL GAPS TO PROBE: %s
                PREVIOUS Q&A HISTORY (last %d exchanges):
                %s
                
                LAST ANSWER SCORE: %.1f/10
                DIRECTION: %s
                NEXT QUESTION DIFFICULTY: %s
                
                Generate ONE new technical interview question.
                - Do NOT repeat previous questions.
                - Focus on skill gaps if the candidate is struggling.
                - Increase depth if the candidate is performing well.
                - Reference candidate's resume context where possible.
                
                Return ONLY the question text. No preamble.
                """.formatted(job.jobTitle(), topGaps, previousQA.size(), historyStr,
                lastScore, direction, difficulty);

        try {
            return aiProvider.generate(prompt).strip();
        } catch (Exception e) {
            log.warn("[Interview] AI unavailable for next question: {}", e.getMessage());
            return generateFallbackQuestion(resume, job);
        }
    }

    /**
     * Evaluate an interview answer and return structured scores.
     */
    public InterviewEvaluationResult evaluateAnswer(String question, String answer,
                                                     String jobTitle, boolean isLastQuestion) {
        String prompt = """
                You are a senior technical interviewer evaluating a candidate's answer.
                
                TARGET ROLE: %s
                
                QUESTION: %s
                
                CANDIDATE ANSWER: %s
                
                Evaluate the answer on these dimensions (score 0-10 each):
                1. technicalScore: Technical correctness and accuracy
                2. depthScore: Depth of explanation and understanding
                3. clarityScore: Clarity and communication quality
                4. completenessScore: Completeness of the answer
                
                STRICT RULES:
                - Be honest and accurate. Do not inflate scores.
                - Do not fabricate strengths or weaknesses.
                - Base evaluation ONLY on what the candidate actually said.
                
                Return ONLY valid JSON:
                {
                  "technicalScore": 0-10,
                  "depthScore": 0-10,
                  "clarityScore": 0-10,
                  "completenessScore": 0-10,
                  "strengths": "what the candidate did well (1-2 sentences)",
                  "missingPoints": "what was missing or incorrect (1-2 sentences)",
                  "feedback": "concise actionable feedback (2-3 sentences)"
                }
                """.formatted(jobTitle, question, answer);

        try {
            String response = aiProvider.generate(prompt);
            return parseEvaluation(response, isLastQuestion);
        } catch (Exception e) {
            log.warn("[Interview] Evaluation AI call failed: {}", e.getMessage());
            return fallbackEvaluation(isLastQuestion);
        }
    }

    private InterviewEvaluationResult parseEvaluation(String response, boolean isLastQuestion) {
        String json = extractJson(response);
        try {
            var node = objectMapper.readTree(json);
            int tech     = clampScore(node.path("technicalScore").asInt(5));
            int depth    = clampScore(node.path("depthScore").asInt(5));
            int clarity  = clampScore(node.path("clarityScore").asInt(5));
            int complete = clampScore(node.path("completenessScore").asInt(5));
            double overall = (tech + depth + clarity + complete) / 4.0;

            return new InterviewEvaluationResult(
                    tech, depth, clarity, complete, overall,
                    node.path("strengths").asText(""),
                    node.path("missingPoints").asText(""),
                    node.path("feedback").asText(""),
                    !isLastQuestion, null
            );
        } catch (Exception e) {
            log.warn("[Interview] Evaluation parse failed: {}", e.getMessage());
            return fallbackEvaluation(isLastQuestion);
        }
    }

    private String extractJson(String text) {
        if (text == null) return "{}";
        text = text.strip();
        if (text.startsWith("```json")) text = text.substring(7);
        if (text.startsWith("```"))     text = text.substring(3);
        if (text.endsWith("```"))       text = text.substring(0, text.length() - 3);
        int start = text.indexOf('{');
        int end   = text.lastIndexOf('}');
        if (start >= 0 && end > start) return text.substring(start, end + 1);
        return text.strip();
    }

    private String generateFallbackQuestion(ResumeAnalysisResult resume, JobAnalysisResult job) {
        List<String> skills = resume.allTechnicalSkills();
        String skill = skills.isEmpty() ? "programming" : skills.get(0);
        return "Explain how you have used " + skill + " in a real project, including the challenges you faced and how you solved them.";
    }

    private InterviewEvaluationResult fallbackEvaluation(boolean isLastQuestion) {
        return new InterviewEvaluationResult(
                5, 5, 5, 5, 5.0,
                "Unable to evaluate (AI unavailable)",
                "Unable to evaluate (AI unavailable)",
                "Please ensure an AI provider (GROQ_API_KEY or OPENROUTER_API_KEY) is configured for interview evaluation.",
                !isLastQuestion, null
        );
    }

    private static int clampScore(int score) {
        return Math.max(0, Math.min(10, score));
    }

    public int getMaxQuestions() { return maxQuestions; }
}
