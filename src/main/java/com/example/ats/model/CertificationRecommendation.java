package com.example.ats.model;

public record CertificationRecommendation(
        String certification,
        String reason,
        String skillGap,
        String jdRelevance
) {}
