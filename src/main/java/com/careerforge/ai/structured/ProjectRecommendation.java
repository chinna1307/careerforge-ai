package com.careerforge.ai.structured;

import java.util.List;

/**
 * Personalized project recommendation targeting specific skill gaps.
 * Does NOT claim the user has built this project.
 */
public record ProjectRecommendation(
        String projectName,
        String description,
        List<String> techStack,
        List<String> skillGapsAddressed,
        List<String> features,
        String estimatedBuildTime,
        String githubTemplate,
        String whyThisProject
) {}
