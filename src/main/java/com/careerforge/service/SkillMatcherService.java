package com.careerforge.service;

import com.careerforge.dto.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Matches resume skills against job required skills.
 * Uses SkillNormalizerService for alias resolution.
 * Evidence levels are assigned based on resume context (projects vs skills list).
 */
@Service
public class SkillMatcherService {

    private static final Logger log = LoggerFactory.getLogger(SkillMatcherService.class);

    private final SkillNormalizerService normalizer;

    public SkillMatcherService(SkillNormalizerService normalizer) {
        this.normalizer = normalizer;
    }

    /**
     * Match all required skills (mandatory + preferred) against resume skills.
     * Returns one SkillMatchInfo per required skill.
     */
    public List<SkillMatchInfo> match(ResumeAnalysisResult resume, JobAnalysisResult job) {
        List<SkillMatchInfo> results = new ArrayList<>();

        // Match mandatory skills (weighted 2x in scoring)
        for (String required : job.allMandatorySkills()) {
            results.add(matchSkill(required, resume, true));
        }

        // Match preferred skills
        for (String required : job.allPreferredSkills()) {
            results.add(matchSkill(required, resume, false));
        }

        log.info("[SkillMatcher] Matched {} skills: {} strong, {} partial, {} missing",
                results.size(),
                results.stream().filter(m -> m.status() == SkillMatchInfo.MatchStatus.STRONG).count(),
                results.stream().filter(m -> m.status() == SkillMatchInfo.MatchStatus.PARTIAL).count(),
                results.stream().filter(m -> m.status() == SkillMatchInfo.MatchStatus.MISSING).count());

        return results;
    }

    private SkillMatchInfo matchSkill(String requiredSkill, ResumeAnalysisResult resume, boolean isMandatory) {
        String normalized = normalizer.normalize(requiredSkill);

        // 1. Check if used in projects → STRONG_EVIDENCE or DEMONSTRATED
        if (isInProjects(normalized, resume)) {
            return new SkillMatchInfo(requiredSkill, normalized,
                    SkillMatchInfo.MatchStatus.STRONG, EvidenceLevel.DEMONSTRATED, isMandatory,
                    "Used in projects listed on resume");
        }

        // 2. Check if in work experience → DEMONSTRATED
        if (isInExperience(normalized, resume)) {
            return new SkillMatchInfo(requiredSkill, normalized,
                    SkillMatchInfo.MatchStatus.STRONG, EvidenceLevel.DEMONSTRATED, isMandatory,
                    "Mentioned in work experience");
        }

        // 3. Check if in skills/language sections → CLAIMED_ONLY
        if (isInSkillSections(normalized, resume)) {
            return new SkillMatchInfo(requiredSkill, normalized,
                    SkillMatchInfo.MatchStatus.PARTIAL, EvidenceLevel.CLAIMED_ONLY, isMandatory,
                    "Listed in skills section only — no project evidence");
        }

        // 4. Not found
        return new SkillMatchInfo(requiredSkill, normalized,
                SkillMatchInfo.MatchStatus.MISSING, EvidenceLevel.NOT_FOUND, isMandatory,
                "Not found in resume");
    }

    private boolean isInProjects(String normalizedSkill, ResumeAnalysisResult resume) {
        if (resume.projects() == null) return false;
        return resume.projects().stream()
                .anyMatch(p -> containsSkill(p, normalizedSkill));
    }

    private boolean isInExperience(String normalizedSkill, ResumeAnalysisResult resume) {
        if (resume.experience() == null) return false;
        return resume.experience().stream()
                .anyMatch(exp -> {
                    if (exp.responsibilities() == null) return false;
                    return exp.responsibilities().stream()
                            .anyMatch(r -> containsSkill(r, normalizedSkill));
                });
    }

    private boolean isInSkillSections(String normalizedSkill, ResumeAnalysisResult resume) {
        List<String> all = resume.allTechnicalSkills();
        return all.stream().anyMatch(s -> normalizer.isSameSkill(s, normalizedSkill));
    }

    /**
     * Check if a text string contains the skill using word-boundary matching
     * (prevents false positives like "Java" matching "JavaScript" or "REST" matching "interest"),
     * plus common alias equivalents.
     */
    private boolean containsSkill(String text, String skill) {
        if (text == null || skill == null || skill.isBlank()) return false;
        if (containsWordBoundary(text, skill)) {
            return true;
        }
        String norm = normalizer.normalize(skill);
        if (norm != null && !norm.equalsIgnoreCase(skill) && containsWordBoundary(text, norm)) {
            return true;
        }
        // Check common short aliases inside prose
        if ("Kubernetes".equalsIgnoreCase(norm) && containsWordBoundary(text, "k8s")) return true;
        if ("PostgreSQL".equalsIgnoreCase(norm) && containsWordBoundary(text, "postgres")) return true;
        if ("MongoDB".equalsIgnoreCase(norm) && containsWordBoundary(text, "mongo")) return true;
        if ("Spring Boot".equalsIgnoreCase(norm) && containsWordBoundary(text, "springboot")) return true;
        if ("JavaScript".equalsIgnoreCase(norm) && containsWordBoundary(text, "js")) return true;
        if ("TypeScript".equalsIgnoreCase(norm) && containsWordBoundary(text, "ts")) return true;
        return normalizer.isSameSkill(text, skill);
    }

    private static boolean containsWordBoundary(String text, String term) {
        String pattern = "(?<![A-Za-z0-9+#])" + java.util.regex.Pattern.quote(term) + "(?![A-Za-z0-9+#])";
        return java.util.regex.Pattern.compile(pattern, java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text).find();
    }

    /** Filter only STRONG matches. */
    public List<SkillMatchInfo> strongMatches(List<SkillMatchInfo> matches) {
        return matches.stream()
                .filter(m -> m.status() == SkillMatchInfo.MatchStatus.STRONG)
                .toList();
    }

    /** Filter only PARTIAL matches. */
    public List<SkillMatchInfo> partialMatches(List<SkillMatchInfo> matches) {
        return matches.stream()
                .filter(m -> m.status() == SkillMatchInfo.MatchStatus.PARTIAL)
                .toList();
    }

    /** Filter only MISSING matches. */
    public List<SkillMatchInfo> missingSkills(List<SkillMatchInfo> matches) {
        return matches.stream()
                .filter(m -> m.status() == SkillMatchInfo.MatchStatus.MISSING)
                .toList();
    }
}
