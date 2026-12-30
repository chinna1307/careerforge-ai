package com.careerforge.chatbot;

import com.careerforge.dto.JobAnalysisResult;
import com.careerforge.dto.ResumeAnalysisResult;
import com.careerforge.dto.SkillMatchInfo;
import com.careerforge.service.JobAnalysisService;
import com.careerforge.service.ResumeAnalysisService;
import com.careerforge.service.ScoringEngine;
import com.careerforge.service.SkillGapService;
import com.careerforge.service.SkillMatcherService;
import com.careerforge.service.SkillNormalizerService;
import com.example.ats.model.CandidateProfile;
import com.example.ats.model.CandidateScore;
import com.example.ats.model.CertificationRecommendation;
import com.example.ats.model.JobDescriptionProfile;
import com.example.ats.service.CertificationService;
import com.example.ats.service.JdAnalyzer;
import com.example.ats.service.ScoringService;
import com.example.ats.service.SkillNormalizer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class AccuracyAndCachingTest {

    @Test
    void wordBoundaryPreventsFalsePositives() {
        assertTrue(JdAnalyzer.containsTerm("Experienced with Java and Spring Boot", "Java"));
        assertFalse(JdAnalyzer.containsTerm("Experienced with JavaScript and React", "Java"));
        assertFalse(JdAnalyzer.containsTerm("Strong interest in digital marketing", "REST"));
        assertFalse(JdAnalyzer.containsTerm("Strong interest in digital marketing", "Git"));
        assertTrue(JdAnalyzer.containsTerm("Used Git, GitHub Actions, and Docker", "Git"));
    }

    @Test
    void skillMatcherUsesWordBoundaryMatching() {
        SkillNormalizerService normalizer = new SkillNormalizerService();
        SkillMatcherService matcher = new SkillMatcherService(normalizer);

        ResumeAnalysisResult resume = new ResumeAnalysisResult(
                "Test User", null, null, null, null,
                List.of(),
                List.of(new ResumeAnalysisResult.WorkExperience(
                        "Acme", "Frontend Dev", "2y",
                        List.of("Built UI with JavaScript and React")
                )),
                List.of(),
                List.of("JavaScript", "React"),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), 2
        );
        JobAnalysisResult job = new JobAnalysisResult(
                "Backend Dev", "Mid", 2, JobAnalysisResult.SourceType.JOB_DESCRIPTION,
                List.of("Java"), List.of("React"),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), "Technology", "summary"
        );

        List<SkillMatchInfo> matches = matcher.match(resume, job);
        assertEquals(SkillMatchInfo.MatchStatus.MISSING, matches.get(0).status());
        assertEquals(SkillMatchInfo.MatchStatus.STRONG, matches.get(1).status());
    }

    @Test
    void scoringServiceSupportsTokenOverlapForResponsibilitiesAndEducation() {
        SkillNormalizer normalizer = new SkillNormalizer();
        ScoringService scoring = new ScoringService(normalizer, 25, 20, 15, 10, 10, 5, 5, 5, 5);

        JobDescriptionProfile jd = new JobDescriptionProfile(
                "Java Backend Developer", 2,
                List.of("Java", "Spring Boot"),
                List.of("Docker"),
                List.of("Develop backend applications using Java and Spring Boot"),
                List.of(),
                List.of("B.Tech in Computer Science or related field"),
                List.of(),
                List.of("Git", "Docker")
        );

        CandidateProfile candidate = new CandidateProfile(
                "Chinna", 2, 2,
                List.of("Java", "Spring Boot", "Docker"),
                List.of("Developed backend applications with Java and Spring Boot"),
                List.of(),
                List.of("B.Tech in Computer Science"),
                List.of(),
                List.of("Git", "Docker")
        );

        CandidateScore score = scoring.score(jd, candidate);
        assertTrue(score.breakdown().responsibilities() >= 15.0,
                "Expected partial/token-overlap match for responsibilities, got " + score.breakdown().responsibilities());
        assertTrue(score.breakdown().education() >= 4.0,
                "Expected strong match for education, got " + score.breakdown().education());
    }

    @Test
    void certificationServiceIsRoleAware() {
        SkillNormalizer normalizer = new SkillNormalizer();
        CertificationService certService = new CertificationService(normalizer);

        JobDescriptionProfile javaJd = new JobDescriptionProfile(
                "Java Backend Developer", 2,
                List.of("Java", "Spring Boot", "PostgreSQL"),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        );
        CandidateProfile novice = new CandidateProfile(
                "New Dev", 0, 0, List.of("Java"),
                List.of(), List.of(), List.of(), List.of(), List.of()
        );

        List<CertificationRecommendation> recs = certService.recommend(javaJd, novice);
        assertEquals(3, recs.size());
        assertTrue(recs.stream().anyMatch(r -> r.certification().contains("Java") || r.certification().contains("Spring")));
    }

    @Test
    void coordinatorCachesUnchangedJdAndRunsUnifiedPipeline() {
        AtomicInteger jdCalls = new AtomicInteger();
        AtomicInteger resumeCalls = new AtomicInteger();

        JobAnalysisService jobService = new JobAnalysisService(null, null) {
            @Override
            public JobAnalysisResult analyze(String jobTitle, String jobDescription) {
                jdCalls.incrementAndGet();
                return new JobAnalysisResult(
                        "Java Developer", "Junior", 2, JobAnalysisResult.SourceType.JOB_DESCRIPTION,
                        List.of("Java", "Spring Boot"), List.of("Docker"),
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of("Git"),
                        List.of("Build REST APIs"), List.of("B.Tech CS"), List.of(), "FinTech", "desc"
                );
            }
        };

        ResumeAnalysisService resumeService = new ResumeAnalysisService(null, null) {
            @Override
            public ResumeAnalysisResult analyze(String resumeText) {
                resumeCalls.incrementAndGet();
                return new ResumeAnalysisResult(
                        "Candidate " + resumeCalls.get(), "Summary", null, null, null,
                        List.of("B.Tech CS"),
                        List.of(new ResumeAnalysisResult.WorkExperience("Org", "Dev", "2y", List.of("Build REST APIs"))),
                        List.of("REST API Project using Java and Spring Boot"),
                        List.of("Java", "Spring Boot"),
                        List.of(), List.of(), List.of(), List.of(), List.of("Git"),
                        List.of(), List.of(), 2
                );
            }
        };

        SkillNormalizer atsNorm = new SkillNormalizer();
        TelegramAtsCoordinatorService coordinator = new TelegramAtsCoordinatorService(
                null, null,
                new ScoringService(atsNorm, 25, 20, 15, 10, 10, 5, 5, 5, 5),
                new CertificationService(atsNorm),
                resumeService, jobService,
                new SkillMatcherService(new SkillNormalizerService()),
                new ScoringEngine(),
                new SkillGapService(),
                null, null
        );

        String chatId = "cache-test-1";
        coordinator.handleTextMessage(chatId, "/jd Java Developer requiring 2 years Java, Spring Boot");
        String report1 = coordinator.handleTextMessage(chatId, "/resume First Resume with Java and Spring Boot");
        assertTrue(report1.contains("DETAILED ATS REPORT"));
        assertTrue(report1.contains("CAREERFORGE READINESS"));
        assertFalse(report1.contains("<code>0 / 100</code>"), "CareerForge Readiness score should be non-zero");
        assertEquals(1, jdCalls.get());
        assertEquals(1, resumeCalls.get());

        // Upload a second resume without changing the JD -> JD must NOT be re-analyzed
        String report2 = coordinator.handleTextMessage(chatId, "/resume Second Resume with Java and Spring Boot");
        assertTrue(report2.contains("DETAILED ATS REPORT"));
        assertEquals(1, jdCalls.get(), "Unchanged JD should be served from session cache");
        assertEquals(2, resumeCalls.get(), "New resume should be re-analyzed");
    }

    @Test
    void googleChatPlainTextHandlesMultilineTags() {
        GoogleChatService service = new GoogleChatService();
        String plain = service.toGoogleChatPlainText("<b>Hello\nWorld</b><br><i>Tip</i> &amp; <code>/score</code>");
        assertEquals("*Hello\nWorld*\n_Tip_ & `/score`", plain);
    }

    @Test
    void combinedJobDescriptionAndResumeMarkerWorks() {
        SkillNormalizer atsNorm = new SkillNormalizer();
        TelegramAtsCoordinatorService coordinator = new TelegramAtsCoordinatorService(
                new JdAnalyzer(null, new com.fasterxml.jackson.databind.ObjectMapper()),
                new com.example.ats.service.ResumeAnalyzer(null, new com.fasterxml.jackson.databind.ObjectMapper()),
                new ScoringService(atsNorm, 25, 20, 15, 10, 10, 5, 5, 5, 5),
                new CertificationService(atsNorm),
                null, null, null, null, null, null, null
        );
        String msg = "Job Description: Java Developer\nMandatory: Java, Spring Boot\n\nResume: Alice\nSkills: Java, Spring Boot";
        String reply = coordinator.handleTextMessage("combined-1", msg);
        assertTrue(reply.contains("DETAILED ATS REPORT"));
    }

    @Test
    void resumeEnrichmentRecoversExplicitYearsAndBulletResponsibilities() {
        ResumeAnalysisResult raw = new ResumeAnalysisResult(
                "Test Candidate", null, null, null, null,
                List.of("B.Tech Computer Science"), List.of(), List.of(),
                List.of("Java", "Spring Boot", "PostgreSQL"),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), 0
        );
        String text = """
                Test Candidate
                Java Backend Engineer with 3 years experience.
                Skills: Java, Spring Boot, PostgreSQL
                Responsibilities:
                - Built REST APIs with Spring Boot and PostgreSQL
                """;
        ResumeAnalysisResult enriched = invokeEnrich(raw, text);
        assertEquals(3, enriched.estimatedYearsOfExperience());
        assertEquals(1, enriched.experience().size());
        assertTrue(enriched.experience().get(0).responsibilities().get(0).contains("Spring Boot"));
    }

    private ResumeAnalysisResult invokeEnrich(ResumeAnalysisResult r, String text) {
        try {
            var m = ResumeAnalysisService.class.getDeclaredMethod("enrichFromExplicitText", ResumeAnalysisResult.class, String.class);
            m.setAccessible(true);
            return (ResumeAnalysisResult) m.invoke(null, r, text);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void ambiguousJdResumeFilenameDecidedByContentNotBlindJdMatch() {
        SkillNormalizer atsNorm = new SkillNormalizer();
        TelegramAtsCoordinatorService coordinator = new TelegramAtsCoordinatorService(
                new JdAnalyzer(null, new com.fasterxml.jackson.databind.ObjectMapper()),
                new com.example.ats.service.ResumeAnalyzer(null, new com.fasterxml.jackson.databind.ObjectMapper()),
                new ScoringService(atsNorm, 25, 20, 15, 10, 10, 5, 5, 5, 5),
                new CertificationService(atsNorm),
                null, null, null, null, null, null, null
        );
        String resumeText = "Rohan Desai\nrohan@example.com\nEducation: B.E. Mechanical Engineering\nSkills Summary: AutoCAD, SolidWorks\nProjects: Gear Box";
        String reply = coordinator.handleDocumentUpload("ambig-1", resumeText, "JD2_Resume3_L_RohanDesai.docx", null);
        assertTrue(reply.contains("RESUME LOADED SUCCESSFULLY"), "Expected Resume classification, got: " + reply);
    }

    @Test
    void scoringServiceGivesZeroTechScoreWhenZeroMandatoryMatchedAndNoPreferred() {
        SkillNormalizer norm = new SkillNormalizer();
        ScoringService scoring = new ScoringService(norm, 25, 20, 15, 10, 10, 5, 5, 5, 5);
        JobDescriptionProfile jd = new JobDescriptionProfile(
                "Mechanical Design Engineer", 2,
                List.of("GD&T", "3D Modeling"), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of()
        );
        CandidateProfile c = new CandidateProfile(
                "Software Dev", 2, 2,
                List.of("Java", "Spring Boot"), List.of(), List.of(), List.of(), List.of(), List.of()
        );
        CandidateScore score = scoring.score(jd, c);
        assertEquals(0.0, score.breakdown().technicalSkills());
    }

    @Test
    void certificationServiceRecommendsCadCertsForMechanicalRole() {
        SkillNormalizer norm = new SkillNormalizer();
        CertificationService certService = new CertificationService(norm);
        JobDescriptionProfile mechJd = new JobDescriptionProfile(
                "Mechanical Design Engineer", 2,
                List.of("3D Modeling", "GD&T", "BOM Creation"), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of()
        );
        CandidateProfile c = new CandidateProfile(
                "Candidate", 1, 1, List.of(), List.of(), List.of(), List.of(), List.of(), List.of()
        );
        List<CertificationRecommendation> recs = certService.recommend(mechJd, c);
        assertEquals(3, recs.size());
        assertTrue(recs.stream().noneMatch(r -> r.certification().contains("AWS") || r.certification().contains("Prometheus")));
        assertTrue(recs.stream().anyMatch(r -> r.certification().contains("SolidWorks") || r.certification().contains("AutoCAD")));
    }
}
