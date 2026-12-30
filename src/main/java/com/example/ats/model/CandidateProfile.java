package com.example.ats.model;

import java.util.List;

public record CandidateProfile(
        String candidateName,
        double totalYearsExperience,
        double relevantYearsExperience,
        List<String> skills,
        List<String> responsibilities,
        List<String> certifications,
        List<String> education,
        List<String> domains,
        List<String> tools
) {}
