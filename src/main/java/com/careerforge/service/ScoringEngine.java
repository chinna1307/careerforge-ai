package com.careerforge.service;

import com.careerforge.dto.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * ██████████████████████████████████████████████████████████████████
 * DETERMINISTIC JAVA SCORING ENGINE
 * ██████████████████████████████████████████████████████████████████
 *
 * ALL career scores are calculated by this Java class.
 * The LLM has ZERO involvement in any arithmetic here.
 *
 * LLM roles: resume extraction, job parsing, skill semantic matching, explanation.
 * This class role: ALL numeric scoring.
 *
 * Scoring components and weights:
 *   Technical Skills       30%
 *   Project Evidence       20%
 *   Experience Alignment   15%
 *   Role Alignment         15%
 *   Resume Quality         10%
 *   Education              10%
 *
 * Weights are configurable via application.yml.
 */
@Component
public class ScoringEngine {

    private static final Logger log = LoggerFactory.getLogger(ScoringEngine.class);

    @Value("${careerforge.scoring.technical-skills-weight:0.30}")
    private double techWeight = 0.30;

    @Value("${careerforge.scoring.project-evidence-weight:0.20}")
    private double projectWeight = 0.20;

    @Value("${careerforge.scoring.experience-alignment-weight:0.15}")
    private double experienceWeight = 0.15;

    @Value("${careerforge.scoring.role-alignment-weight:0.15}")
    private double roleWeight = 0.15;

    @Value("${careerforge.scoring.resume-quality-weight:0.10}")
    private double qualityWeight = 0.10;

    @Value("${careerforge.scoring.education-weight:0.10}")
    private double educationWeight = 0.10;

    /**
     * Calculate all component scores deterministically.
     * @param resume extracted resume data (from AI)
     * @param job    extracted job requirements (from AI)
     * @param matches per-skill match results (from SkillMatcherService)
     * @return CareerScore with all components set — no LLM involvement
     */
    public CareerScore calculate(
            ResumeAnalysisResult resume,
            JobAnalysisResult job,
            List<SkillMatchInfo> matches,
            String aiExplanation
    ) {
        int techScore        = calculateTechnicalSkillsScore(matches, job);
        int projectScore     = calculateProjectEvidenceScore(resume, matches);
        int experienceScore  = calculateExperienceAlignmentScore(resume, job);
        int roleScore        = calculateRoleAlignmentScore(matches, job);
        int qualityScore     = calculateResumeQualityScore(resume);
        int educationScore   = calculateEducationScore(resume, job);

        double weighted =
                techScore        * techWeight +
                projectScore     * projectWeight +
                experienceScore  * experienceWeight +
                roleScore        * roleWeight +
                qualityScore     * qualityWeight +
                educationScore   * educationWeight;

        int totalScore = clamp((int) Math.round(weighted), 0, 100);

        log.info("[ScoringEngine] tech={} project={} exp={} role={} quality={} edu={} → total={}",
                techScore, projectScore, experienceScore, roleScore, qualityScore, educationScore, totalScore);

        List<String> strengths  = identifyStrengths(matches, resume);
        List<String> weaknesses = identifyWeaknesses(matches, resume);
        List<String> mandatoryGaps = identifyMandatoryGaps(matches, job);

        return new CareerScore(
                totalScore,
                techScore,
                projectScore,
                experienceScore,
                roleScore,
                qualityScore,
                educationScore,
                strengths,
                weaknesses,
                mandatoryGaps,
                aiExplanation
        );
    }

    // ─────────────────────────────────────────────────────────────
    // COMPONENT 1: Technical Skills Score (0–100)
    // Mandatory skills weighted 2x vs preferred skills.
    // Score per skill = evidenceLevel.multiplier * 100.
    // ─────────────────────────────────────────────────────────────
    int calculateTechnicalSkillsScore(List<SkillMatchInfo> matches, JobAnalysisResult job) {
        if (matches == null || matches.isEmpty()) return 40; // neutral if no job skills

        double mandatoryTotal  = 0;
        int    mandatoryCount  = 0;
        double preferredTotal  = 0;
        int    preferredCount  = 0;

        for (SkillMatchInfo match : matches) {
            double contribution = match.evidenceLevel().getScoreMultiplier() * 100.0;
            if (match.isMandatory()) {
                mandatoryTotal += contribution;
                mandatoryCount++;
            } else {
                preferredTotal += contribution;
                preferredCount++;
            }
        }

        double mandatoryAvg = mandatoryCount > 0 ? mandatoryTotal / mandatoryCount : 70.0;
        double preferredAvg = preferredCount > 0 ? preferredTotal / preferredCount : 70.0;

        // Mandatory has 2x weight
        double score;
        if (mandatoryCount > 0 && preferredCount > 0) {
            score = (mandatoryAvg * 2.0 + preferredAvg * 1.0) / 3.0;
        } else if (mandatoryCount > 0) {
            score = mandatoryAvg;
        } else {
            score = preferredAvg;
        }

        return clamp((int) Math.round(score), 0, 100);
    }

    // ─────────────────────────────────────────────────────────────
    // COMPONENT 2: Project Evidence Score (0–100)
    // Based on number of projects + ratio of demonstrated skills.
    // ─────────────────────────────────────────────────────────────
    int calculateProjectEvidenceScore(ResumeAnalysisResult resume, List<SkillMatchInfo> matches) {
        // Sub-component A: project count (up to 45 points)
        int projectCount = resume.projectCount();
        double projectComponent = Math.min(projectCount * 12.0, 45.0);

        // Sub-component B: demonstrated skills ratio (up to 55 points)
        if (matches == null || matches.isEmpty()) {
            return clamp((int) Math.round(projectComponent + 30.0), 0, 100);
        }

        long demonstratedCount = matches.stream()
                .filter(m -> m.evidenceLevel() == EvidenceLevel.STRONG_EVIDENCE
                          || m.evidenceLevel() == EvidenceLevel.DEMONSTRATED)
                .count();

        double demonstratedRatio = (double) demonstratedCount / matches.size();
        double evidenceComponent = demonstratedRatio * 55.0;

        return clamp((int) Math.round(projectComponent + evidenceComponent), 0, 100);
    }

    // ─────────────────────────────────────────────────────────────
    // COMPONENT 3: Experience Alignment Score (0–100)
    // Compare resume years vs job required years.
    // ─────────────────────────────────────────────────────────────
    int calculateExperienceAlignmentScore(ResumeAnalysisResult resume, JobAnalysisResult job) {
        int requiredYears = job.requiredYearsOfExperience();
        int resumeYears   = resume.estimatedYearsOfExperience();

        if (requiredYears <= 0) {
            // Can't assess — use years as a quality indicator
            if (resumeYears >= 3) return 80;
            if (resumeYears >= 1) return 65;
            return 50;
        }

        double ratio = (double) resumeYears / requiredYears;
        if (ratio >= 1.0) {
            // Meets or exceeds — bonus up to 100
            return clamp((int) Math.round(75.0 + Math.min((ratio - 1.0) * 20.0, 25.0)), 0, 100);
        } else {
            // Below required — penalty proportional to gap
            return clamp((int) Math.round(ratio * 75.0), 10, 74);
        }
    }

    // ─────────────────────────────────────────────────────────────
    // COMPONENT 4: Role Alignment Score (0–100)
    // Based on % of mandatory skills that are DEMONSTRATED or STRONG.
    // ─────────────────────────────────────────────────────────────
    int calculateRoleAlignmentScore(List<SkillMatchInfo> matches, JobAnalysisResult job) {
        if (matches == null || matches.isEmpty()) return 50;

        long mandatoryTotal = matches.stream().filter(SkillMatchInfo::isMandatory).count();
        if (mandatoryTotal == 0) return 70; // no mandatory skills specified

        long mandatoryMet = matches.stream()
                .filter(SkillMatchInfo::isMandatory)
                .filter(m -> m.evidenceLevel() == EvidenceLevel.STRONG_EVIDENCE
                          || m.evidenceLevel() == EvidenceLevel.DEMONSTRATED)
                .count();

        double ratio = (double) mandatoryMet / mandatoryTotal;
        // Scale: 0 mandatory met = 20, all mandatory met = 100
        return clamp((int) Math.round(20.0 + ratio * 80.0), 0, 100);
    }

    // ─────────────────────────────────────────────────────────────
    // COMPONENT 5: Resume Quality Score (0–100)
    // Heuristic: projects, summary, skills count, certs, achievements.
    // ─────────────────────────────────────────────────────────────
    int calculateResumeQualityScore(ResumeAnalysisResult resume) {
        double score = 0;

        // Projects (up to 36 pts)
        score += Math.min(resume.projectCount() * 12.0, 36.0);

        // Has summary (15 pts)
        if (resume.summary() != null && !resume.summary().isBlank()) score += 15.0;

        // Years of experience as quality signal (up to 10 pts)
        if (resume.estimatedYearsOfExperience() >= 2) score += 10.0;
        else if (resume.estimatedYearsOfExperience() >= 1) score += 5.0;

        // Technical skills breadth (up to 20 pts)
        int skillCount = resume.allTechnicalSkills().size();
        score += Math.min(skillCount * 2.0, 20.0);

        // Certifications (up to 10 pts)
        score += Math.min(resume.certificationCount() * 5.0, 10.0);

        // Achievements (up to 9 pts)
        int achievementCount = resume.achievements() == null ? 0 : resume.achievements().size();
        score += Math.min(achievementCount * 3.0, 9.0);

        return clamp((int) Math.round(score), 0, 100);
    }

    // ─────────────────────────────────────────────────────────────
    // COMPONENT 6: Education Score (0–100)
    // Based on presence, relevance of education, and certifications.
    // ─────────────────────────────────────────────────────────────
    int calculateEducationScore(ResumeAnalysisResult resume, JobAnalysisResult job) {
        double score = 0;

        boolean hasEducation = resume.education() != null && !resume.education().isEmpty();
        if (hasEducation) {
            score += 50.0;
            // Check for relevant field
            boolean relevantField = resume.education().stream()
                    .anyMatch(e -> {
                        String lower = e.toLowerCase();
                        return lower.contains("computer") || lower.contains("software")
                                || lower.contains("information") || lower.contains("engineering")
                                || lower.contains("technology") || lower.contains("it ")
                                || lower.contains("data") || lower.contains("science");
                    });
            if (relevantField) score += 25.0;
        }

        // Certifications (up to 25 pts)
        score += Math.min(resume.certificationCount() * 10.0, 25.0);

        return clamp((int) Math.round(score), 0, 100);
    }

    // ─────────────────────────────────────────────────────────────
    // Strength/Weakness/Gap identification
    // ─────────────────────────────────────────────────────────────

    private List<String> identifyStrengths(List<SkillMatchInfo> matches, ResumeAnalysisResult resume) {
        List<String> strengths = new ArrayList<>();
        if (matches != null) {
            matches.stream()
                    .filter(m -> m.evidenceLevel() == EvidenceLevel.STRONG_EVIDENCE
                              || m.evidenceLevel() == EvidenceLevel.DEMONSTRATED)
                    .map(SkillMatchInfo::requiredSkill)
                    .forEach(strengths::add);
        }
        return strengths;
    }

    private List<String> identifyWeaknesses(List<SkillMatchInfo> matches, ResumeAnalysisResult resume) {
        List<String> weaknesses = new ArrayList<>();
        if (matches != null) {
            matches.stream()
                    .filter(m -> m.evidenceLevel() == EvidenceLevel.CLAIMED_ONLY
                              || m.evidenceLevel() == EvidenceLevel.WEAK_EVIDENCE)
                    .map(m -> m.requiredSkill() + " (claimed, not demonstrated)")
                    .forEach(weaknesses::add);
        }
        return weaknesses;
    }

    private List<String> identifyMandatoryGaps(List<SkillMatchInfo> matches, JobAnalysisResult job) {
        List<String> gaps = new ArrayList<>();
        if (matches != null) {
            matches.stream()
                    .filter(SkillMatchInfo::isMandatory)
                    .filter(m -> m.evidenceLevel() == EvidenceLevel.NOT_FOUND)
                    .map(SkillMatchInfo::requiredSkill)
                    .forEach(gaps::add);
        }
        return gaps;
    }

    // ─────────────────────────────────────────────────────────────
    // Utility
    // ─────────────────────────────────────────────────────────────

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
