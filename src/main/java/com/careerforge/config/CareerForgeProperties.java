package com.careerforge.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Binds careerforge.* properties from application.yml
 */
@ConfigurationProperties(prefix = "careerforge")
public record CareerForgeProperties(
        AiProperties ai,
        ScoringProperties scoring,
        UploadProperties upload,
        GoogleChatProperties googleChat,
        InterviewProperties interview,
        DemoProperties demo,
        RagProperties rag
) {

    public record AiProperties(
            String providerOrder,
            boolean fallbackEnabled,
            int timeoutSeconds
    ) {}

    public record ScoringProperties(WeightProperties weights) {
        public record WeightProperties(
                double technicalSkills,
                double projectEvidence,
                double experienceAlignment,
                double roleAlignment,
                double resumeQuality,
                double educationCertification
        ) {}
    }

    public record UploadProperties(
            long maxSizeBytes,
            List<String> allowedMimeTypes
    ) {}

    public record GoogleChatProperties(
            String serviceAccountKey,
            String projectNumber,
            boolean verifyRequests
    ) {}

    public record InterviewProperties(
            int maxQuestions,
            String defaultDifficulty
    ) {}

    public record DemoProperties(boolean enabled) {}

    public record RagProperties(
            boolean enabled,
            int topK,
            double similarityThreshold
    ) {}
}
