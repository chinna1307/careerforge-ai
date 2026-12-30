package com.careerforge.service;

import com.careerforge.dto.*;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory session store.
 * Each user session holds all analysis state.
 * Sessions expire after 2 hours (TTL-based cleanup in production).
 *
 * NOTE: For production, replace with Redis or database-backed sessions.
 */
@Component
public class SessionStore {

    private final Map<String, SessionData> sessions = new ConcurrentHashMap<>();

    public SessionData createSession() {
        String sessionId = UUID.randomUUID().toString();
        SessionData session = new SessionData(sessionId);
        sessions.put(sessionId, session);
        return session;
    }

    public SessionData getSession(String sessionId) {
        return sessions.get(sessionId);
    }

    public void removeSession(String sessionId) {
        sessions.remove(sessionId);
    }

    /**
     * Mutable session holding all analysis data.
     * Using a class (not record) so we can update fields as analysis progresses.
     */
    public static class SessionData {
        private final String sessionId;
        private final Instant createdAt;

        // Resume
        public String rawResumeText;
        public ResumeAnalysisResult resumeAnalysis;

        // Job
        public String rawJobTitle;
        public String rawJobDescription;
        public JobAnalysisResult jobAnalysis;

        // Match + Score + Gaps
        public List<SkillMatchInfo> allMatches;
        public CareerScore careerScore;
        public List<SkillGap> skillGaps;
        public String roadmap;

        // Interview
        public InterviewState interviewState;

        public SessionData(String sessionId) {
            this.sessionId = sessionId;
            this.createdAt = Instant.now();
        }

        public String getSessionId() { return sessionId; }
        public Instant getCreatedAt() { return createdAt; }

        public boolean hasResume() { return resumeAnalysis != null; }
        public boolean hasJobAnalysis() { return jobAnalysis != null; }
        public boolean hasScore() { return careerScore != null; }
        public boolean hasInterview() { return interviewState != null; }
    }

    /**
     * Interview state machine — tracks question history and current state.
     */
    public static class InterviewState {
        private final List<QAndA> history = new ArrayList<>();
        private String currentQuestion;
        private boolean completed = false;
        private int questionCount = 0;

        public void setCurrentQuestion(String question) {
            this.currentQuestion = question;
            this.questionCount++;
        }

        public void recordAnswer(String answer, InterviewEvaluationResult evaluation) {
            if (currentQuestion != null) {
                history.add(new QAndA(currentQuestion, answer, evaluation));
            }
        }

        public String getCurrentQuestion() { return currentQuestion; }
        public List<QAndA> getHistory() { return history; }
        public int getQuestionCount() { return questionCount; }
        public boolean isCompleted() { return completed; }
        public void setCompleted(boolean completed) { this.completed = completed; }

        public double getAverageScore() {
            return history.stream()
                    .mapToDouble(qa -> qa.evaluation().overallScore())
                    .average()
                    .orElse(0.0);
        }

        public double getLastScore() {
            if (history.isEmpty()) return 5.0;
            return history.get(history.size() - 1).evaluation().overallScore();
        }

        public List<String> getPreviousQA() {
            return history.stream()
                    .map(qa -> "Q: " + qa.question() + "\nA: " + qa.answer())
                    .toList();
        }

        public record QAndA(String question, String answer, InterviewEvaluationResult evaluation) {}
    }
}
