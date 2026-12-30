package com.example.ats.service;

import com.example.ats.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

@Service
public class AtsService {
    private static final Logger log = LoggerFactory.getLogger(AtsService.class);

    private final DocumentParser parser;
    private final JdAnalyzer jdAnalyzer;
    private final ResumeAnalyzer resumeAnalyzer;
    private final ScoringService scoringService;
    private final CertificationService certificationService;

    private final Map<String, JobDescriptionProfile> sessions = new ConcurrentHashMap<>();
    private final Map<String, List<CandidateScore>> results = new ConcurrentHashMap<>();

    public AtsService(DocumentParser parser, JdAnalyzer jdAnalyzer,
                      ResumeAnalyzer resumeAnalyzer, ScoringService scoringService,
                      CertificationService certificationService) {
        this.parser = parser;
        this.jdAnalyzer = jdAnalyzer;
        this.resumeAnalyzer = resumeAnalyzer;
        this.scoringService = scoringService;
        this.certificationService = certificationService;
    }

    public JobDescriptionProfile createSession(String sessionId, MultipartFile jd) throws IOException {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Session ID cannot be empty");
        }
        JobDescriptionProfile profile = jdAnalyzer.analyze(parser.extractText(jd));
        sessions.put(sessionId, profile);
        results.remove(sessionId);
        return profile;
    }

    public List<CandidateScore> analyzeResumes(String sessionId, List<MultipartFile> files)
            throws IOException {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Session ID cannot be empty");
        }
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("No resumes provided");
        }
        JobDescriptionProfile jd = sessions.get(sessionId);
        if (jd == null) {
            throw new IllegalStateException("No JD found. Upload a JD first.");
        }

        List<CandidateScore> scored = Collections.synchronizedList(new ArrayList<>());
        List<String> failedFiles = Collections.synchronizedList(new ArrayList<>());

        // Pre-read multipart text on request thread (MultipartFile streams are request-scoped)
        record ExtractedResume(String filename, String text) {}
        List<ExtractedResume> extractedList = new ArrayList<>();
        for (MultipartFile file : files) {
            String filename = file != null ? file.getOriginalFilename() : "unknown";
            try {
                String text = parser.extractText(file);
                extractedList.add(new ExtractedResume(filename, text));
            } catch (Exception e) {
                log.warn("[AtsService] Failed to parse resume '{}': {}", filename, e.getMessage());
                failedFiles.add(filename + " (" + e.getMessage() + ")");
            }
        }

        // Analyze resumes concurrently using Java 21 virtual threads
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<Void>> futures = extractedList.stream()
                    .map(item -> CompletableFuture.runAsync(() -> {
                        try {
                            CandidateProfile candidate = resumeAnalyzer.analyze(item.text());
                            String name = candidate.candidateName();
                            if (name == null || name.isBlank() || name.equalsIgnoreCase("candidate")) {
                                if (item.filename() != null && !item.filename().isBlank()) {
                                    name = item.filename().replaceFirst("[.][^.]+$", "");
                                }
                            }
                            CandidateProfile finalCandidate = new CandidateProfile(
                                    name != null ? name : "Candidate",
                                    candidate.totalYearsExperience(),
                                    candidate.relevantYearsExperience(),
                                    candidate.skills(),
                                    candidate.responsibilities(),
                                    candidate.certifications(),
                                    candidate.education(),
                                    candidate.domains(),
                                    candidate.tools()
                            );

                            CandidateScore score = scoringService.score(jd, finalCandidate);

                            scored.add(new CandidateScore(
                                    score.candidateName(), score.overallScore(), 0, score.breakdown(),
                                    score.matchedMandatorySkills(), score.missingMandatorySkills(),
                                    score.matchedPreferredSkills(), score.missingPreferredSkills(),
                                    score.strengths(), score.gaps(),
                                    certificationService.recommend(jd, finalCandidate)));
                        } catch (Exception e) {
                            log.warn("[AtsService] Failed to process resume '{}': {}", item.filename(), e.getMessage());
                            failedFiles.add(item.filename() + " (" + e.getMessage() + ")");
                        }
                    }, executor))
                    .toList();
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        }

        if (scored.isEmpty()) {
            throw new IllegalArgumentException("Could not extract any valid candidates. Failures: " + String.join(", ", failedFiles));
        }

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

        results.put(sessionId, ranked);
        return ranked;
    }

    public List<CandidateScore> getResults(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("Session ID cannot be empty");
        }
        return results.getOrDefault(sessionId, List.of());
    }
}
