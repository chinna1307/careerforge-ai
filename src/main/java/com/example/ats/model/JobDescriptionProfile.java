package com.example.ats.model;

import java.util.List;

public record JobDescriptionProfile(
        String jobTitle,
        int requiredYearsOfExperience,
        List<String> mandatorySkills,
        List<String> preferredSkills,
        List<String> responsibilities,
        List<String> certifications,
        List<String> education,
        List<String> domains,
        List<String> tools
) {}
