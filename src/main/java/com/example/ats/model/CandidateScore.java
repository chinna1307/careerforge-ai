package com.example.ats.model;

import java.util.List;

public record CandidateScore(
        String candidateName,
        double overallScore,
        int rank,
        ScoreBreakdown breakdown,
        List<String> matchedMandatorySkills,
        List<String> missingMandatorySkills,
        List<String> matchedPreferredSkills,
        List<String> missingPreferredSkills,
        List<String> strengths,
        List<String> gaps,
        List<CertificationRecommendation> certifications
) {}
