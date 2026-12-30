package com.careerforge.service;

import com.careerforge.ai.provider.AiProvider;
import com.careerforge.dto.CareerScore;
import com.careerforge.dto.JobAnalysisResult;
import com.careerforge.dto.SkillGap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Generates a personalized career improvement roadmap using AI.
 * The AI generates content — score and gap data are deterministic inputs to the prompt.
 */
@Service
public class RoadmapService {

    private static final Logger log = LoggerFactory.getLogger(RoadmapService.class);

    private final AiProvider aiProvider;

    public RoadmapService(AiProvider aiProvider) {
        this.aiProvider = aiProvider;
    }

    public String generateRoadmap(CareerScore score, List<SkillGap> gaps, JobAnalysisResult job) {
        String topGaps = gaps.stream()
                .limit(3)
                .map(g -> g.getPriorityEmoji() + " " + g.skill() + " [" + g.priority() + "] — " + g.reason())
                .collect(Collectors.joining("\n"));

        String prompt = """
                You are a senior career coach. Create a concrete, personalized improvement roadmap.
                
                TARGET ROLE: %s (%s)
                CURRENT SCORE: %d/100
                
                TOP PRIORITY SKILL GAPS:
                %s
                
                Create a 2-week daily roadmap focusing on the TOP 3 gaps above.
                Format as:
                
                WEEK 1
                DAY 1: [Topic] — [Specific activity]
                DAY 2: [Topic] — [Specific activity]
                ...DAY 7
                
                WEEK 2
                DAY 8: ...
                ...DAY 14
                
                END with:
                NEXT STEPS:
                1. [Action item]
                2. [Action item]
                3. [Action item]
                
                Be specific, practical, and focused on demonstrable skills. No vague advice.
                """.formatted(
                job.jobTitle(), job.seniority(),
                score.totalScore(),
                topGaps.isBlank() ? "No critical gaps identified" : topGaps
        );

        try {
            return aiProvider.generate(prompt);
        } catch (Exception e) {
            log.warn("[Roadmap] AI unavailable: {} — using template roadmap", e.getMessage());
            return buildTemplateRoadmap(gaps, job);
        }
    }

    private String buildTemplateRoadmap(List<SkillGap> gaps, JobAnalysisResult job) {
        StringBuilder sb = new StringBuilder();
        sb.append("📋 PERSONALIZED ROADMAP — ").append(job.jobTitle()).append("\n\n");
        sb.append("WEEK 1 — Foundation\n");
        sb.append("DAY 1-2: Review core fundamentals\n");
        sb.append("DAY 3-4: Study ").append(gaps.isEmpty() ? "target role technologies" : gaps.get(0).skill()).append("\n");
        sb.append("DAY 5-7: Build hands-on practice project\n\n");
        sb.append("WEEK 2 — Application\n");
        sb.append("DAY 8-10: Expand project with additional features\n");
        sb.append("DAY 11-12: Push to GitHub with clear README\n");
        sb.append("DAY 13: Update resume with new project\n");
        sb.append("DAY 14: Re-analyze and take mock interview\n\n");
        sb.append("NEXT STEPS:\n");
        sb.append("1. Complete the roadmap above\n");
        sb.append("2. Re-upload your updated resume\n");
        sb.append("3. Take a mock interview to measure improvement\n");
        return sb.toString();
    }
}
