package com.careerforge.dto;

import java.util.List;

/**
 * Complete analysis response — resume + job match + deterministic score + gaps.
 * This is the primary response from POST /api/match.
 */
public record FullAnalysisResponse(
        String sessionId,
        ResumeAnalysisResult resumeAnalysis,
        JobAnalysisResult jobAnalysis,
        List<SkillMatchInfo> strongMatches,
        List<SkillMatchInfo> partialMatches,
        List<SkillMatchInfo> missingSkills,
        CareerScore careerScore,
        List<SkillGap> skillGaps
) {}
