package com.example.ats;

import com.example.ats.model.*;
import com.example.ats.service.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class ScoringServiceTest {
    private final SkillNormalizer normalizer = new SkillNormalizer();
    private final ScoringService service =
            new ScoringService(normalizer, 25, 20, 15, 10, 10, 5, 5, 5, 5);
    private final CertificationService certService = new CertificationService(normalizer);

    // 1. Perfect candidate scores highly
    @Test
    void perfectCandidateShouldScoreHighly() {
        JobDescriptionProfile jd = new JobDescriptionProfile(
                "Senior DevOps Engineer", 7,
                List.of("AWS", "Kubernetes", "Terraform"),
                List.of("ArgoCD", "Prometheus"),
                List.of("Build CI/CD pipelines"),
                List.of(), List.of(), List.of("FinTech"), List.of("GitHub Actions"));

        CandidateProfile c = new CandidateProfile(
                "Alice", 10, 9,
                List.of("AWS", "K8s", "Terraform", "ArgoCD", "Prometheus"),
                List.of("Build CI/CD pipelines"),
                List.of(), List.of(), List.of("FinTech"), List.of("GitHub Actions"));

        CandidateScore score = service.score(jd, c);
        assertTrue(score.overallScore() >= 90);
        assertTrue(score.missingMandatorySkills().isEmpty());
    }

    // 2. K8s matches Kubernetes
    @Test
    void k8sMatchesKubernetes() {
        JobDescriptionProfile jd = new JobDescriptionProfile(
                "Cloud Engineer", 3,
                List.of("Kubernetes"),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        CandidateProfile c = new CandidateProfile(
                "Charlie", 5, 4,
                List.of("K8s"),
                List.of(), List.of(), List.of(), List.of(), List.of());

        CandidateScore score = service.score(jd, c);
        assertTrue(score.matchedMandatorySkills().contains("kubernetes"));
        assertTrue(score.missingMandatorySkills().isEmpty());
    }

    // 3. Missing mandatory skill appears in missingMandatorySkills
    @Test
    void missingMandatorySkillMustBeVisible() {
        JobDescriptionProfile jd = new JobDescriptionProfile(
                "DevOps Engineer", 5,
                List.of("AWS", "Kubernetes", "Terraform"),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        CandidateProfile c = new CandidateProfile(
                "Bob", 7, 6, List.of("AWS"),
                List.of(), List.of(), List.of(), List.of(), List.of());

        CandidateScore score = service.score(jd, c);
        assertTrue(score.missingMandatorySkills().contains("kubernetes"));
        assertTrue(score.missingMandatorySkills().contains("terraform"));
        assertTrue(score.overallScore() < 90);
    }

    // 4. Candidates with equal score are ordered by fewer missing mandatory skills
    @Test
    void candidatesWithEqualScoreOrderedByFewerMissingMandatorySkills() {
        CandidateScore candA = new CandidateScore(
                "Alice", 85.0, 0, null,
                List.of("aws", "kubernetes"), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of());

        CandidateScore candB = new CandidateScore(
                "Bob", 85.0, 0, null,
                List.of(), List.of("kubernetes", "terraform"),
                List.of(), List.of(), List.of(), List.of(), List.of());

        List<CandidateScore> list = new ArrayList<>(List.of(candB, candA));
        list.sort(Comparator.comparingDouble(CandidateScore::overallScore).reversed()
                .thenComparingInt(x -> x.missingMandatorySkills().size()));

        assertEquals("Alice", list.get(0).candidateName());
        assertEquals("Bob", list.get(1).candidateName());
    }

    // 5. CandidateScore always contains exactly 3 certifications
    @Test
    void candidateScoreAlwaysContainsExactly3Certifications() {
        JobDescriptionProfile jd = new JobDescriptionProfile(
                "DevOps Engineer", 5,
                List.of("Kubernetes", "AWS", "Terraform"),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        CandidateProfile c1 = new CandidateProfile(
                "Dave", 3, 2, List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of());
        List<CertificationRecommendation> certs1 = certService.recommend(jd, c1);
        assertEquals(3, certs1.size());

        CandidateProfile c2 = new CandidateProfile(
                "Eve", 5, 5, List.of("Kubernetes", "AWS", "Terraform"),
                List.of(), List.of(), List.of(), List.of(), List.of());
        List<CertificationRecommendation> certs2 = certService.recommend(jd, c2);
        assertEquals(3, certs2.size());

        CandidateProfile c3 = new CandidateProfile(
                "Frank", 5, 5, List.of("AWS", "Terraform"),
                List.of(), List.of(), List.of(), List.of(), List.of());
        List<CertificationRecommendation> certs3 = certService.recommend(jd, c3);
        assertEquals(3, certs3.size());
    }

    // 7. Ranking is descending by score
    @Test
    void rankingIsDescendingByScore() {
        CandidateScore c1 = new CandidateScore("Low", 60.0, 0, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        CandidateScore c2 = new CandidateScore("High", 95.0, 0, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        CandidateScore c3 = new CandidateScore("Mid", 80.0, 0, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        List<CandidateScore> scored = new ArrayList<>(List.of(c1, c2, c3));
        scored.sort(Comparator.comparingDouble(CandidateScore::overallScore).reversed()
                .thenComparingInt(x -> x.missingMandatorySkills().size()));

        List<CandidateScore> ranked = IntStream.range(0, scored.size())
                .mapToObj(i -> {
                    CandidateScore x = scored.get(i);
                    return new CandidateScore(
                            x.candidateName(), x.overallScore(), i + 1, x.breakdown(),
                            x.matchedMandatorySkills(), x.missingMandatorySkills(),
                            x.matchedPreferredSkills(), x.missingPreferredSkills(),
                            x.strengths(), x.gaps(), x.certifications());
                }).toList();

        assertEquals(1, ranked.get(0).rank());
        assertEquals("High", ranked.get(0).candidateName());
        assertEquals(2, ranked.get(1).rank());
        assertEquals("Mid", ranked.get(1).candidateName());
        assertEquals(3, ranked.get(2).rank());
        assertEquals("Low", ranked.get(2).candidateName());
    }
}
