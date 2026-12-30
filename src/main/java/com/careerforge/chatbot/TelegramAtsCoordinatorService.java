package com.careerforge.chatbot;

import com.careerforge.dto.*;
import com.careerforge.service.*;
import com.example.ats.model.*;
import com.example.ats.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

@Service
public class TelegramAtsCoordinatorService {
    private static final Logger log = LoggerFactory.getLogger(TelegramAtsCoordinatorService.class);

    public enum InputMode {
        AUTO,
        AWAITING_JD,
        AWAITING_RESUME,
        INTERVIEW_ACTIVE
    }

    public static class ChatSession {
        private final String chatId;
        private InputMode mode = InputMode.AUTO;
        private String jdText;
        private String resumeText;
        private String resumeFileName;
        private String cachedJdText;
        private String cachedResumeText;

        private JobDescriptionProfile atsJdProfile;
        private CandidateProfile atsCandidateProfile;
        private CandidateScore atsCandidateScore;

        private ResumeAnalysisResult cfResumeAnalysis;
        private JobAnalysisResult cfJobAnalysis;
        private List<SkillMatchInfo> cfMatches;
        private CareerScore cfCareerScore;
        private List<SkillGap> cfSkillGaps;
        private SessionStore.InterviewState interviewState;

        public ChatSession(String chatId) {
            this.chatId = chatId;
        }

        public void reset() {
            this.mode = InputMode.AUTO;
            this.jdText = null;
            this.resumeText = null;
            this.resumeFileName = null;
            this.cachedJdText = null;
            this.cachedResumeText = null;
            this.atsJdProfile = null;
            this.atsCandidateProfile = null;
            this.atsCandidateScore = null;
            this.cfResumeAnalysis = null;
            this.cfJobAnalysis = null;
            this.cfMatches = null;
            this.cfCareerScore = null;
            this.cfSkillGaps = null;
            this.interviewState = null;
        }

        public boolean hasJd() {
            return jdText != null && !jdText.isBlank();
        }

        public boolean hasResume() {
            return resumeText != null && !resumeText.isBlank();
        }
    }

    private final Map<String, ChatSession> sessions = new ConcurrentHashMap<>();

    private final JdAnalyzer jdAnalyzer;
    private final ResumeAnalyzer resumeAnalyzer;
    private final ScoringService scoringService;
    private final CertificationService certificationService;

    private final ResumeAnalysisService resumeAnalysisService;
    private final JobAnalysisService jobAnalysisService;
    private final SkillMatcherService skillMatcherService;
    private final ScoringEngine scoringEngine;
    private final SkillGapService skillGapService;
    private final RoadmapService roadmapService;
    private final InterviewService interviewService;

    @Autowired
    public TelegramAtsCoordinatorService(
            @Autowired(required = false) JdAnalyzer jdAnalyzer,
            @Autowired(required = false) ResumeAnalyzer resumeAnalyzer,
            @Autowired(required = false) ScoringService scoringService,
            @Autowired(required = false) CertificationService certificationService,
            @Autowired(required = false) ResumeAnalysisService resumeAnalysisService,
            @Autowired(required = false) JobAnalysisService jobAnalysisService,
            @Autowired(required = false) SkillMatcherService skillMatcherService,
            @Autowired(required = false) ScoringEngine scoringEngine,
            @Autowired(required = false) SkillGapService skillGapService,
            @Autowired(required = false) RoadmapService roadmapService,
            @Autowired(required = false) InterviewService interviewService
    ) {
        this.jdAnalyzer = jdAnalyzer;
        this.resumeAnalyzer = resumeAnalyzer;
        this.scoringService = scoringService;
        this.certificationService = certificationService;
        this.resumeAnalysisService = resumeAnalysisService;
        this.jobAnalysisService = jobAnalysisService;
        this.skillMatcherService = skillMatcherService;
        this.scoringEngine = scoringEngine;
        this.skillGapService = skillGapService;
        this.roadmapService = roadmapService;
        this.interviewService = interviewService;
    }

    public ChatSession getOrCreateSession(String chatId) {
        return sessions.computeIfAbsent(chatId, ChatSession::new);
    }

    public String handleTextMessage(String chatId, String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return "\u26A0\uFE0F Please send a valid command, text, or document.";
        }

        String text = rawText.trim();
        ChatSession session = getOrCreateSession(chatId);

        if (text.equals("/start") || text.startsWith("/start ") || text.startsWith("/start@")) {
            session.reset();
            return "\uD83D\uDD25 <b>CAREERFORGE AI \u2014 ATS ENGINE</b> \uD83D\uDD25\n"
                    + "\uD83D\uDE80 CareerForge AI is online!\n\n"
                    + "I can help with:\n"
                    + "\u2022 Resume Analysis\n"
                    + "\u2022 Job Matching\n"
                    + "\u2022 Skill Gap Analysis\n"
                    + "\u2022 Mock Interviews\n\n"
                    + "\uD83D\uDCF2 <b>HOW TO GET YOUR ATS SCORE?</b>\n\n"
                    + "1\uFE0F\u20E3 Send <b>/jd</b> or upload your Job Description file \u2705\n"
                    + "2\uFE0F\u20E3 Upload your Resume (<b>PDF / DOCX / TXT</b>) \uD83D\uDCC4\n"
                    + "3\uFE0F\u20E3 Get an instant <b>ATS Match Score &amp; Breakdown</b> \uD83C\uDF81\n\n"
                    + "\uD83D\uDEE0 <b>QUICK COMMANDS</b>\n\n"
                    + "\uD83D\uDCDD <b>/jd</b> \u2014 Set or paste Job Description\n"
                    + "\uD83D\uDCC4 <b>/resume</b> \u2014 Upload or paste Resume\n"
                    + "\uD83C\uDFC6 <b>/score</b> \u2014 Re-run ATS evaluation\n"
                    + "\uD83D\uDDFA <b>/roadmap</b> \u2014 14-Day Personalized Study Plan\n"
                    + "\uD83C\uDFA4 <b>/interview</b> \u2014 Start AI Mock Interview\n"
                    + "\uD83D\uDCCC <b>/status</b> \u2014 Check uploaded files\n"
                    + "\uD83D\uDD04 <b>/reset</b> \u2014 Clear current session\n\n"
                    + "\u26A1 <i>Drop your Resume PDF or JD file below to begin!</i>";
        }

        if (text.equals("/help") || text.startsWith("/help@")) {
            return "\uD83D\uDCA1 <b>CAREERFORGE AI \u2014 QUICK GUIDE</b> \uD83D\uDCA1\n\n"
                    + "1\uFE0F\u20E3 <b>Upload a Document Anytime</b>\n"
                    + "\uD83D\uDCCE Send any <code>.pdf</code>, <code>.docx</code>, or <code>.txt</code> file directly in chat.\n\n"
                    + "2\uFE0F\u20E3 <b>Set Job Description</b>\n"
                    + "\uD83D\uDCDD Type <code>/jd</code> followed by the job description text, or upload a JD file.\n\n"
                    + "3\uFE0F\u20E3 <b>Boost Your Readiness</b>\n"
                    + "\uD83D\uDDFA Use <b>/roadmap</b> for a 2-week action plan or <b>/interview</b> to practice technical questions!";
        }

        if (text.equals("/reset") || text.startsWith("/reset@")) {
            session.reset();
            return "\uD83D\uDD04 <b>SESSION CLEARED!</b>\n\n"
                    + "1\uFE0F\u20E3 Send <b>/jd</b> or upload a Job Description\n"
                    + "2\uFE0F\u20E3 Upload your Resume (<b>PDF / DOCX</b>) to start a fresh evaluation!";
        }

        if (text.equals("/status") || text.startsWith("/status@")) {
            return "\uD83D\uDCCC <b>CURRENT SESSION STATUS</b>\n\n"
                    + "\uD83D\uDCC4 <b>Resume:</b> " + (session.hasResume() ? "\u2705 Loaded (<code>" + esc(session.resumeFileName != null ? session.resumeFileName : session.resumeText.length() + " chars") + "</code>)" : "\u274C Not Uploaded") + "\n"
                    + "\uD83D\uDCBC <b>Job Description:</b> " + (session.hasJd() ? "\u2705 Loaded (<code>" + session.jdText.length() + " chars</code>)" : "\u274C Not Uploaded") + "\n"
                    + "\u2699\uFE0F <b>Mode:</b> <code>" + session.mode + "</code>\n\n"
                    + ((session.hasResume() && session.hasJd())
                        ? "\u26A1 <i>Both files are ready! Send <b>/score</b> to view your report.</i>"
                        : "\uD83D\uDCA1 <i>Upload the missing item above to automatically generate your ATS score!</i>");
        }

        if (text.equals("/jd") || text.startsWith("/jd ") || text.startsWith("/jd\n")) {
            String inlineJd = text.replaceFirst("^/jd(@\\S+)?\\s*", "").trim();
            if (!inlineJd.isEmpty()) {
                session.jdText = inlineJd;
                session.mode = InputMode.AUTO;
                if (session.hasResume()) {
                    return runFullEvaluation(session);
                }
                return "\u2705 <b>JOB DESCRIPTION SAVED!</b> (<code>" + inlineJd.length() + " chars</code>)\n\n"
                        + "\uD83D\uDC49 Next Step: Upload your <b>Resume (PDF / DOCX / TXT)</b> or paste your resume text!";
            } else {
                session.mode = InputMode.AWAITING_JD;
                return "\uD83D\uDCDD <b>SEND JOB DESCRIPTION</b>\n\n"
                        + "Please paste the Job Description text below (or upload a JD document):";
            }
        }

        if (text.equals("/resume") || text.startsWith("/resume ") || text.startsWith("/resume\n")) {
            String inlineResume = text.replaceFirst("^/resume(@\\S+)?\\s*", "").trim();
            if (!inlineResume.isEmpty()) {
                session.resumeText = inlineResume;
                session.resumeFileName = "Pasted Resume";
                session.mode = InputMode.AUTO;
                if (session.hasJd()) {
                    return runFullEvaluation(session);
                }
                return "\u2705 <b>RESUME SAVED!</b> (<code>" + inlineResume.length() + " chars</code>)\n\n"
                        + "\uD83D\uDC49 Next Step: Send the Job Description using <b>/jd</b> or upload a JD file!";
            } else {
                session.mode = InputMode.AWAITING_RESUME;
                return "\uD83D\uDCC4 <b>UPLOAD YOUR RESUME</b>\n\n"
                        + "Please upload your Resume file (<b>PDF, DOCX, TXT</b>) or paste your resume text below:";
            }
        }

        if (text.equals("/score") || text.startsWith("/score@")) {
            if (!session.hasResume() && !session.hasJd()) {
                return "\u26A0\uFE0F <b>MISSING INPUTS</b>\n\n"
                        + "1\uFE0F\u20E3 Upload your Resume (<b>PDF / DOCX</b>) or send <b>/resume</b>\n"
                        + "2\uFE0F\u20E3 Paste the Job Description or send <b>/jd</b>";
            }
            if (!session.hasResume()) {
                session.mode = InputMode.AWAITING_RESUME;
                return "\u26A0\uFE0F <b>RESUME MISSING!</b>\n\nPlease upload your Resume PDF/DOCX or paste your resume text.";
            }
            if (!session.hasJd()) {
                session.mode = InputMode.AWAITING_JD;
                return "\u26A0\uFE0F <b>JOB DESCRIPTION MISSING!</b>\n\nPlease paste the Job Description text or send <b>/jd</b>.";
            }
            return runFullEvaluation(session);
        }

        if (text.equals("/roadmap") || text.startsWith("/roadmap@")) {
            if (!session.hasResume() || !session.hasJd()) {
                return "\u26A0\uFE0F <b>EVALUATION REQUIRED</b>\n\nPlease provide both your Resume and Job Description first to generate a personalized roadmap.";
            }
            if (session.cfCareerScore == null || session.cfSkillGaps == null || session.cfJobAnalysis == null) {
                runFullEvaluation(session);
            }
            if (roadmapService != null && session.cfCareerScore != null) {
                String rawRoadmap = roadmapService.generateRoadmap(session.cfCareerScore, session.cfSkillGaps, session.cfJobAnalysis);
                return formatCleanRoadmap(rawRoadmap, session.cfJobAnalysis.jobTitle(), session.cfCareerScore.totalScore());
            }
            return "\u26A0\uFE0F Roadmap service is not available in this configuration.";
        }

        if (text.equals("/interview") || text.startsWith("/interview@")) {
            if (!session.hasResume() || !session.hasJd()) {
                return "\u26A0\uFE0F <b>EVALUATION REQUIRED</b>\n\nPlease provide both your Resume and Job Description first before starting a mock interview.";
            }
            if (session.cfResumeAnalysis == null || session.cfJobAnalysis == null) {
                runFullEvaluation(session);
            }
            if (interviewService != null && session.cfResumeAnalysis != null && session.cfJobAnalysis != null) {
                session.interviewState = new SessionStore.InterviewState();
                session.mode = InputMode.INTERVIEW_ACTIVE;
                String firstQ = interviewService.generateFirstQuestion(
                        session.cfResumeAnalysis,
                        session.cfJobAnalysis,
                        session.cfSkillGaps != null ? session.cfSkillGaps : List.of()
                );
                session.interviewState.setCurrentQuestion(firstQ);
                return "\uD83C\uDFA4 <b>AI MOCK INTERVIEW STARTED</b> \uD83C\uDFA4\n\n"
                        + "\uD83D\uDCBC <b>Target Role:</b> " + esc(session.cfJobAnalysis.jobTitle()) + "\n"
                        + "\uD83D\uDED1 <i>Send /stop at any time to exit interview mode.</i>\n\n"
                        + "1\uFE0F\u20E3 <b>QUESTION 1</b>\n"
                        + esc(firstQ);
            }
            return "\u26A0\uFE0F Interview service is unavailable.";
        }

        if (text.equals("/stop") || text.startsWith("/stop@")) {
            session.mode = InputMode.AUTO;
            return "\uD83D\uDED1 <b>INTERVIEW MODE ENDED</b>\n\nYou can now send a new JD (<b>/jd</b>), upload a new Resume (<b>/resume</b>), or re-run <b>/score</b>.";
        }

        if (session.mode == InputMode.INTERVIEW_ACTIVE && session.interviewState != null && interviewService != null) {
            return handleInterviewAnswer(session, text);
        }

        if (containsCombinedMarkers(text)) {
            String[] extracted = splitCombinedInput(text);
            if (extracted != null) {
                session.jdText = extracted[0];
                session.resumeText = extracted[1];
                session.resumeFileName = "Pasted Resume";
                session.mode = InputMode.AUTO;
                return runFullEvaluation(session);
            }
        }

        if (session.mode == InputMode.AWAITING_JD) {
            session.jdText = text;
            session.mode = InputMode.AUTO;
            if (session.hasResume()) {
                return runFullEvaluation(session);
            }
            return "\u2705 <b>JOB DESCRIPTION SAVED!</b>\n\n\uD83D\uDC49 Now upload your <b>Resume (PDF / DOCX / TXT)</b> or paste your resume text.";
        }

        if (session.mode == InputMode.AWAITING_RESUME) {
            session.resumeText = text;
            session.resumeFileName = "Pasted Resume";
            session.mode = InputMode.AUTO;
            if (session.hasJd()) {
                return runFullEvaluation(session);
            }
            return "\u2705 <b>RESUME SAVED!</b>\n\n\uD83D\uDC49 Now paste the Job Description (or send <b>/jd</b>).";
        }

        if (looksLikeStructuredResumeOrJd(text)) {
            if (looksLikeJobDescription(text) && (!session.hasJd() || session.hasResume())) {
                session.jdText = text;
                if (session.hasResume()) {
                    return runFullEvaluation(session);
                }
                return "\uD83D\uDCDD <b>JOB DESCRIPTION DETECTED &amp; SAVED!</b> (<code>" + text.length() + " chars</code>)\n\n"
                        + "\uD83D\uDC49 Now upload your <b>Resume (PDF / DOCX / TXT)</b> or paste it with <b>/resume</b>!";
            } else {
                session.resumeText = text;
                session.resumeFileName = "Pasted Resume";
                if (session.hasJd()) {
                    return runFullEvaluation(session);
                }
                return "\uD83D\uDCC4 <b>RESUME TEXT DETECTED &amp; SAVED!</b> (<code>" + text.length() + " chars</code>)\n\n"
                        + "\uD83D\uDC49 Now paste the Job Description or send <b>/jd</b>!";
            }
        }

        return "CareerForge AI received: " + text;
    }

    public String handleDocumentUpload(String chatId, String extractedText, String fileName, String caption) {
        if (extractedText == null || extractedText.isBlank()) {
            return "\u274C <b>READ ERROR</b>\nCould not extract readable text from <code>" + esc(fileName) + "</code>. Please upload a valid PDF, DOCX, or TXT file.";
        }

        ChatSession session = getOrCreateSession(chatId);
        String lowerCaption = caption != null ? caption.toLowerCase().trim() : "";
        String lowerFileName = fileName != null ? fileName.toLowerCase().trim() : "";

        boolean isJdUpload;
        if (session.mode == InputMode.AWAITING_JD
                || lowerCaption.startsWith("/jd")
                || lowerCaption.contains("job description")) {
            isJdUpload = true;
        } else if (session.mode == InputMode.AWAITING_RESUME
                || lowerCaption.startsWith("/resume")
                || lowerCaption.contains("my resume")) {
            isJdUpload = false;
        } else {
            boolean fileLooksLikeResume = lowerFileName.matches(".*(^|[^a-z])(resume|cv|biodata)([^a-z]|$).*");
            boolean fileLooksLikeJd = lowerFileName.matches(".*(^|[^a-z])(jd|job[-_ ]?description|job[-_ ]?desc)([^a-z]|$).*");

            if (fileLooksLikeResume && !fileLooksLikeJd) {
                isJdUpload = false;
            } else if (fileLooksLikeJd && !fileLooksLikeResume) {
                isJdUpload = true;
            } else if (fileLooksLikeResume && fileLooksLikeJd) {
                // Ambiguous filenames like "JD2_Resume3_L_RohanDesai.docx" — decide by document content
                isJdUpload = looksLikeJobDescription(extractedText);
            } else {
                isJdUpload = looksLikeJobDescription(extractedText);
            }
        }

        if (isJdUpload) {
            session.jdText = extractedText;
            session.mode = InputMode.AUTO;
            if (session.hasResume()) {
                return runFullEvaluation(session);
            }
            return "\u2705 <b>JOB DESCRIPTION LOADED!</b>\n"
                    + "\uD83D\uDCCE <b>File:</b> <code>" + esc(fileName) + "</code> (<code>" + extractedText.length() + " chars</code>)\n\n"
                    + "\uD83D\uDC49 <b>Next Step:</b> Upload your <b>Resume (PDF / DOCX / TXT)</b> to get your ATS score!";
        } else {
            session.resumeText = extractedText;
            session.resumeFileName = fileName != null ? fileName : "Uploaded Resume";
            session.mode = InputMode.AUTO;

            if (!session.hasJd() && caption != null && caption.trim().length() > 40 && !lowerCaption.startsWith("/resume")) {
                session.jdText = caption.trim();
            }

            if (session.hasJd()) {
                return runFullEvaluation(session);
            }
            return "\u2705 <b>RESUME LOADED SUCCESSFULLY!</b>\n"
                    + "\uD83D\uDCC4 <b>File:</b> <code>" + esc(session.resumeFileName) + "</code> (<code>" + extractedText.length() + " chars</code>)\n\n"
                    + "\uD83D\uDC49 <b>Next Step:</b> Send the <b>Job Description</b> (paste text, send <b>/jd</b>, or upload a JD file) to calculate your ATS score!";
        }
    }

    private static final List<String> COMMON_TOOLS = List.of(
            "GitHub Actions", "GitLab CI", "Jenkins", "Git", "Docker", "ArgoCD",
            "Prometheus", "Grafana", "Jira", "Postman", "Maven", "Gradle", "Ansible", "Terraform"
    );

    public String runFullEvaluation(ChatSession session) {
        try {
            String resumeText = session.resumeText;
            String jdText = session.jdText;

            boolean jdChanged = !Objects.equals(jdText, session.cachedJdText)
                    || (session.atsJdProfile == null && session.cfJobAnalysis == null);
            boolean resumeChanged = !Objects.equals(resumeText, session.cachedResumeText)
                    || (session.atsCandidateProfile == null && session.cfResumeAnalysis == null);

            boolean useUnifiedCfPipeline = (resumeAnalysisService != null && jobAnalysisService != null);

            if (jdChanged || resumeChanged) {
                try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                    CompletableFuture<Void> jdFuture = CompletableFuture.completedFuture(null);
                    CompletableFuture<Void> resumeFuture = CompletableFuture.completedFuture(null);

                    if (jdChanged) {
                        jdFuture = CompletableFuture.runAsync(() -> {
                            if (useUnifiedCfPipeline) {
                                String initialTitle = extractFirstLineTitle(jdText);
                                JobAnalysisResult cfJob = jobAnalysisService.analyze(initialTitle, jdText);
                                session.cfJobAnalysis = cfJob;
                                session.atsJdProfile = toJobDescriptionProfile(cfJob, jdText);
                            } else if (jdAnalyzer != null) {
                                session.atsJdProfile = jdAnalyzer.analyze(jdText);
                            }
                            session.cachedJdText = jdText;
                        }, executor);
                    }

                    if (resumeChanged) {
                        resumeFuture = CompletableFuture.runAsync(() -> {
                            if (useUnifiedCfPipeline) {
                                ResumeAnalysisResult cfResume = resumeAnalysisService.analyze(resumeText);
                                session.cfResumeAnalysis = cfResume;
                                session.atsCandidateProfile = toCandidateProfile(cfResume, resumeText, session.resumeFileName);
                            } else if (resumeAnalyzer != null) {
                                CandidateProfile raw = resumeAnalyzer.analyze(resumeText);
                                session.atsCandidateProfile = applyFilenameFallback(raw, session.resumeFileName);
                            }
                            session.cachedResumeText = resumeText;
                        }, executor);
                    }

                    CompletableFuture.allOf(jdFuture, resumeFuture).join();
                }
            }

            if (session.atsJdProfile != null && session.atsCandidateProfile != null && scoringService != null) {
                CandidateScore rawScore = scoringService.score(session.atsJdProfile, session.atsCandidateProfile);
                List<CertificationRecommendation> certs = certificationService != null
                        ? certificationService.recommend(session.atsJdProfile, session.atsCandidateProfile)
                        : List.of();

                session.atsCandidateScore = new CandidateScore(
                        rawScore.candidateName(),
                        rawScore.overallScore(),
                        1,
                        rawScore.breakdown(),
                        rawScore.matchedMandatorySkills(),
                        rawScore.missingMandatorySkills(),
                        rawScore.matchedPreferredSkills(),
                        rawScore.missingPreferredSkills(),
                        rawScore.strengths(),
                        rawScore.gaps(),
                        certs
                );
            }

            if (session.cfResumeAnalysis != null && session.cfJobAnalysis != null
                    && skillMatcherService != null && scoringEngine != null) {
                List<SkillMatchInfo> matches = skillMatcherService.match(session.cfResumeAnalysis, session.cfJobAnalysis);
                CareerScore careerScore = scoringEngine.calculate(
                        session.cfResumeAnalysis,
                        session.cfJobAnalysis,
                        matches,
                        "Deterministic multi-dimensional evaluation calculated by CareerForge ScoringEngine."
                );
                List<SkillGap> gaps = skillGapService != null
                        ? skillGapService.identifyGaps(matches)
                        : List.of();

                session.cfMatches = matches;
                session.cfCareerScore = careerScore;
                session.cfSkillGaps = gaps;
            }

            return formatComprehensiveReport(session);
        } catch (Exception e) {
            log.error("Error running ATS evaluation for chatId {}: {}", session.chatId, e.getMessage(), e);
            return "\u274C <b>ERROR CALCULATING ATS SCORE</b>\n" + esc(e.getMessage());
        }
    }

    private CandidateProfile applyFilenameFallback(CandidateProfile rawCandidate, String resumeFileName) {
        String candidateName = rawCandidate.candidateName();
        if ((candidateName == null || candidateName.isBlank() || candidateName.equalsIgnoreCase("Candidate"))
                && resumeFileName != null
                && !resumeFileName.equalsIgnoreCase("Pasted Resume")
                && !resumeFileName.equalsIgnoreCase("Uploaded Resume")) {
            candidateName = resumeFileName.replaceFirst("[.][^.]+$", "");
        }
        return new CandidateProfile(
                candidateName != null ? candidateName : "Candidate",
                rawCandidate.totalYearsExperience(),
                rawCandidate.relevantYearsExperience(),
                rawCandidate.skills(),
                rawCandidate.responsibilities(),
                rawCandidate.certifications(),
                rawCandidate.education(),
                rawCandidate.domains(),
                rawCandidate.tools()
        );
    }

    private JobDescriptionProfile toJobDescriptionProfile(JobAnalysisResult cfJob, String jdText) {
        String safeJd = jdText != null ? jdText : "";
        String lower = safeJd.toLowerCase();

        List<String> responsibilities = new ArrayList<>();
        if (cfJob.responsibilities() != null) responsibilities.addAll(cfJob.responsibilities());
        if (responsibilities.isEmpty()) responsibilities.addAll(extractBulletLines(safeJd));

        Set<String> domains = new LinkedHashSet<>();
        if (cfJob.domain() != null && !cfJob.domain().isBlank() && !cfJob.domain().equalsIgnoreCase("Technology")) {
            domains.add(cfJob.domain());
        }
        domains.addAll(JdAnalyzer.extractDomains(lower));

        Set<String> tools = new LinkedHashSet<>();
        if (cfJob.devopsTools() != null) tools.addAll(cfJob.devopsTools());
        for (String tool : COMMON_TOOLS) {
            if (JdAnalyzer.containsTerm(safeJd, tool)) tools.add(tool);
        }

        return new JobDescriptionProfile(
                cfJob.jobTitle() != null && !cfJob.jobTitle().isBlank() ? cfJob.jobTitle() : extractFirstLineTitle(safeJd),
                cfJob.requiredYearsOfExperience(),
                cfJob.allMandatorySkills(),
                cfJob.allPreferredSkills(),
                responsibilities,
                cfJob.certifications() != null ? cfJob.certifications() : List.of(),
                cfJob.educationRequirements() != null ? cfJob.educationRequirements() : List.of(),
                new ArrayList<>(domains),
                new ArrayList<>(tools)
        );
    }

    private CandidateProfile toCandidateProfile(ResumeAnalysisResult cfResume, String resumeText, String resumeFileName) {
        String safeResume = resumeText != null ? resumeText : "";
        String lower = safeResume.toLowerCase();

        Set<String> skills = new LinkedHashSet<>(cfResume.allTechnicalSkills());

        List<String> responsibilities = new ArrayList<>();
        if (cfResume.experience() != null) {
            for (ResumeAnalysisResult.WorkExperience exp : cfResume.experience()) {
                if (exp != null && exp.responsibilities() != null) {
                    responsibilities.addAll(exp.responsibilities());
                }
            }
        }
        if (responsibilities.isEmpty()) {
            responsibilities.addAll(extractBulletLines(safeResume));
        }

        Set<String> tools = new LinkedHashSet<>();
        if (cfResume.devopsTools() != null) tools.addAll(cfResume.devopsTools());
        for (String tool : COMMON_TOOLS) {
            if (JdAnalyzer.containsTerm(safeResume, tool)) tools.add(tool);
        }

        List<String> domains = JdAnalyzer.extractDomains(lower);
        double years = cfResume.estimatedYearsOfExperience();

        CandidateProfile base = new CandidateProfile(
                cfResume.name(),
                years,
                years,
                new ArrayList<>(skills),
                responsibilities,
                cfResume.certifications() != null ? cfResume.certifications() : List.of(),
                cfResume.education() != null ? cfResume.education() : List.of(),
                domains,
                new ArrayList<>(tools)
        );
        return applyFilenameFallback(base, resumeFileName);
    }

    private static List<String> extractBulletLines(String text) {
        List<String> bullets = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("-") || trimmed.startsWith("*") || trimmed.startsWith("•")) {
                String clean = trimmed.replaceFirst("^[-*•]\\s*", "");
                if (!clean.isEmpty()) bullets.add(clean);
            }
        }
        return bullets;
    }

    private String formatComprehensiveReport(ChatSession session) {
        StringBuilder sb = new StringBuilder();
        CandidateScore ats = session.atsCandidateScore;
        CareerScore cf = session.cfCareerScore;

        String candidateName = ats != null ? ats.candidateName()
                : (session.cfResumeAnalysis != null && session.cfResumeAnalysis.name() != null
                ? session.cfResumeAnalysis.name() : "Candidate");

        String jobTitle = session.atsJdProfile != null ? session.atsJdProfile.jobTitle()
                : (session.cfJobAnalysis != null ? session.cfJobAnalysis.jobTitle() : "Target Role");

        sb.append("\uD83D\uDD25 <b>CAREERFORGE AI \u2014 DETAILED ATS REPORT</b> \uD83D\uDD25\n\n");
        sb.append("\uD83D\uDC64 <b>CANDIDATE</b> \u2014 ").append(esc(candidateName)).append("\n");
        sb.append("\uD83D\uDCBC <b>TARGET ROLE</b> \u2014 ").append(esc(jobTitle)).append("\n\n");

        if (ats != null) {
            sb.append(String.format("\uD83C\uDFC6 <b>ATS MATCH SCORE:</b> <code>%.2f / 100</code>\n", ats.overallScore()));
        }
        if (cf != null) {
            sb.append(String.format("%s <b>CAREERFORGE READINESS:</b> <code>%d / 100</code> (<b>%s</b>)\n",
                    cf.getReadinessEmoji(), cf.totalScore(), esc(cf.getReadinessBand())));
        }
        sb.append("\n");

        if (ats != null && ats.breakdown() != null) {
            ScoreBreakdown b = ats.breakdown();
            sb.append("\uD83D\uDCCA <b>ATS WEIGHTED BREAKDOWN</b>\n\n");
            sb.append(String.format("1\uFE0F\u20E3 <b>Technical Skills (25%%):</b> <code>%.2f / 25.00</code>\n", b.technicalSkills()));
            sb.append(String.format("2\uFE0F\u20E3 <b>Responsibilities (20%%):</b> <code>%.2f / 20.00</code>\n", b.responsibilities()));
            sb.append(String.format("3\uFE0F\u20E3 <b>Relevant Exp (15%%):</b> <code>%.2f / 15.00</code>\n", b.relevantExperience()));
            sb.append(String.format("4\uFE0F\u20E3 <b>Total Experience (10%%):</b> <code>%.2f / 10.00</code>\n", b.yearsExperience()));
            sb.append(String.format("5\uFE0F\u20E3 <b>Domain Fit (10%%):</b> <code>%.2f / 10.00</code>\n", b.domainExperience()));
            sb.append(String.format("6\uFE0F\u20E3 <b>Education &amp; Certs (10%%):</b> <code>%.2f / 10.00</code>\n", b.education() + b.certifications()));
            sb.append(String.format("7\uFE0F\u20E3 <b>Tools &amp; Seniority (10%%):</b> <code>%.2f / 10.00</code>\n\n", b.tools() + b.seniority()));
        }

        if (cf != null) {
            sb.append("\u2699\uFE0F <b>SCORING ENGINE COMPONENTS (0\u2013100)</b>\n\n");
            sb.append(String.format("\uD83D\uDCBB <b>Technical Skills:</b> <code>%d/100</code>\n", cf.technicalSkillsScore()));
            sb.append(String.format("\uD83D\uDEE0 <b>Project Evidence:</b> <code>%d/100</code>\n", cf.projectEvidenceScore()));
            sb.append(String.format("\uD83D\uDCC8 <b>Experience Alignment:</b> <code>%d/100</code>\n", cf.experienceAlignmentScore()));
            sb.append(String.format("\uD83C\uDFAF <b>Role Alignment:</b> <code>%d/100</code>\n", cf.roleAlignmentScore()));
            sb.append(String.format("\uD83D\uDCC4 <b>Resume Quality:</b> <code>%d/100</code>\n", cf.resumeQualityScore()));
            sb.append(String.format("\uD83C\uDF93 <b>Education &amp; Certs:</b> <code>%d/100</code>\n\n", cf.educationScore()));
        }

        if (ats != null) {
            sb.append("\uD83D\uDD0D <b>SKILL MATCH ANALYSIS</b>\n\n");
            sb.append("\u2705 <b>Matched Mandatory:</b> ")
              .append(ats.matchedMandatorySkills().isEmpty() ? "<i>None</i>" : esc(String.join(", ", ats.matchedMandatorySkills())))
              .append("\n");
            sb.append("\u274C <b>Missing Mandatory:</b> ")
              .append(ats.missingMandatorySkills().isEmpty() ? "<i>None \uD83C\uDF89</i>" : esc(String.join(", ", ats.missingMandatorySkills())))
              .append("\n");
            sb.append("\uD83C\uDF1F <b>Matched Preferred:</b> ")
              .append(ats.matchedPreferredSkills().isEmpty() ? "<i>None</i>" : esc(String.join(", ", ats.matchedPreferredSkills())))
              .append("\n");
            sb.append("\u26A0\uFE0F <b>Missing Preferred:</b> ")
              .append(ats.missingPreferredSkills().isEmpty() ? "<i>None</i>" : esc(String.join(", ", ats.missingPreferredSkills())))
              .append("\n\n");
        }

        if (ats != null && (!ats.strengths().isEmpty() || !ats.gaps().isEmpty())) {
            sb.append("\uD83D\uDCAA <b>KEY INSIGHTS &amp; GAPS</b>\n\n");
            for (String s : ats.strengths()) {
                sb.append("\u2764\uFE0F ").append(esc(s)).append("\n");
            }
            for (String g : ats.gaps()) {
                sb.append("\uD83D\uDEA8 ").append(esc(g)).append("\n");
            }
            sb.append("\n");
        }

        if (ats != null && ats.certifications() != null && !ats.certifications().isEmpty()) {
            sb.append("\uD83C\uDF93 <b>RECOMMENDED CERTIFICATIONS</b>\n\n");
            int idx = 1;
            for (CertificationRecommendation cert : ats.certifications()) {
                String badge = idx == 1 ? "1\uFE0F\u20E3" : (idx == 2 ? "2\uFE0F\u20E3" : "3\uFE0F\u20E3");
                sb.append(badge).append(" <b>").append(esc(cert.certification())).append("</b>\n");
                sb.append("\uD83D\uDCA1 ").append(esc(cert.reason())).append("\n\n");
                idx++;
            }
        }

        sb.append("\u26A1 <b>NEXT STEPS:</b> Send <b>/roadmap</b> for a 14-day study plan, <b>/interview</b> for a mock interview, or <b>/reset</b> to start over.");
        return sb.toString();
    }

    private String formatCleanRoadmap(String rawRoadmap, String jobTitle, int score) {
        StringBuilder sb = new StringBuilder();
        sb.append("\uD83D\uDD25 <b>14-DAY CAREERFORGE STUDY ROADMAP</b> \uD83D\uDD25\n\n");
        sb.append("\uD83D\uDCBC <b>TARGET ROLE</b> \u2014 ").append(esc(jobTitle)).append("\n");
        sb.append("\uD83C\uDFAF <b>CURRENT SCORE</b> \u2014 <code>").append(score).append(" / 100</code>\n\n");

        if (rawRoadmap == null || rawRoadmap.isBlank()) {
            sb.append("No roadmap generated.");
            return sb.toString();
        }

        String cleaned = rawRoadmap
                .replaceAll("(?i)<br\\s*/?>", "\n   \u2022 ")
                .replace("**", "");

        String[] lines = cleaned.split("\\r?\\n");
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            if (t.matches("^[|:\\-\\s]+$")) continue;
            if (t.toLowerCase().contains("| day |") || t.toLowerCase().contains("|day|")) continue;

            if (t.startsWith("|") && t.endsWith("|")) {
                String[] cells = t.substring(1, t.length() - 1).split("\\|");
                List<String> nonEmpty = new ArrayList<>();
                for (String c : cells) {
                    if (!c.trim().isEmpty()) nonEmpty.add(c.trim());
                }
                if (nonEmpty.size() >= 2) {
                    sb.append("\uD83D\uDCC5 <b>").append(esc(nonEmpty.get(0))).append(" \u2014 ").append(esc(nonEmpty.get(1))).append("</b>\n");
                    for (int i = 2; i < nonEmpty.size(); i++) {
                        sb.append("   \uD83D\uDC49 ").append(esc(nonEmpty.get(i))).append("\n");
                    }
                    sb.append("\n");
                    continue;
                }
            }

            t = t.replaceFirst("^#+\\s*", "");
            String upper = t.toUpperCase();
            if (upper.startsWith("WEEK ") || upper.startsWith("NEXT STEPS")) {
                sb.append("\n\uD83D\uDE80 <b>").append(esc(t)).append("</b>\n\n");
            } else if (upper.startsWith("DAY ")) {
                int colon = t.indexOf(':');
                if (colon > 0 && colon < 10) {
                    String dayPart = t.substring(0, colon).trim();
                    String rest = t.substring(colon + 1).trim();
                    sb.append("\uD83D\uDCC5 <b>").append(esc(dayPart)).append(":</b> ").append(esc(rest)).append("\n\n");
                } else {
                    sb.append("\uD83D\uDCC5 <b>").append(esc(t)).append("</b>\n");
                }
            } else if (t.matches("^[1-9]\\.\\s+.*")) {
                char num = t.charAt(0);
                String body = t.substring(2).trim();
                sb.append(num).append("\uFE0F\u20E3 ").append(esc(body)).append("\n");
            } else {
                sb.append(esc(t)).append("\n");
            }
        }

        sb.append("\n\u26A1 <i>Ready to test your skills? Send <b>/interview</b> to start an AI Mock Interview!</i>");
        return sb.toString();
    }

    private String handleInterviewAnswer(ChatSession session, String answer) {
        SessionStore.InterviewState state = session.interviewState;
        int maxQ = interviewService.getMaxQuestions();
        boolean isLast = state.getQuestionCount() >= maxQ;
        String jobTitle = session.cfJobAnalysis != null ? session.cfJobAnalysis.jobTitle() : "Software Engineer";

        InterviewEvaluationResult eval = interviewService.evaluateAnswer(
                state.getCurrentQuestion(), answer, jobTitle, isLast
        );
        state.recordAnswer(answer, eval);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("\uD83D\uDCCA <b>ANSWER EVALUATION \u2014 %.1f / 10</b>\n\n", eval.overallScore()));
        sb.append(String.format("1\uFE0F\u20E3 <b>Technical:</b> <code>%d/10</code>\n", eval.technicalScore()));
        sb.append(String.format("2\uFE0F\u20E3 <b>Depth:</b> <code>%d/10</code>\n", eval.depthScore()));
        sb.append(String.format("3\uFE0F\u20E3 <b>Clarity:</b> <code>%d/10</code>\n", eval.clarityScore()));
        sb.append(String.format("4\uFE0F\u20E3 <b>Completeness:</b> <code>%d/10</code>\n\n", eval.completenessScore()));

        if (eval.strengths() != null && !eval.strengths().isBlank()) {
            sb.append("\u2705 <b>Strengths:</b> ").append(esc(eval.strengths())).append("\n\n");
        }
        if (eval.feedback() != null && !eval.feedback().isBlank()) {
            sb.append("\uD83D\uDCA1 <b>Feedback:</b> ").append(esc(eval.feedback())).append("\n\n");
        }

        if (isLast) {
            state.setCompleted(true);
            session.mode = InputMode.AUTO;
            sb.append(String.format("\uD83C\uDFC1 <b>MOCK INTERVIEW COMPLETE!</b>\n\uD83C\uDFC6 <b>Average Score:</b> <code>%.1f / 10</code>\n\n", state.getAverageScore()));
            sb.append("\u26A1 Send <b>/interview</b> to practice again or <b>/roadmap</b> for your study plan.");
        } else {
            String nextQ = interviewService.generateNextQuestion(
                    session.cfResumeAnalysis,
                    session.cfJobAnalysis,
                    session.cfSkillGaps != null ? session.cfSkillGaps : List.of(),
                    state.getPreviousQA(),
                    eval.overallScore()
            );
            state.setCurrentQuestion(nextQ);
            sb.append("\uD83C\uDFA4 <b>QUESTION ").append(state.getQuestionCount()).append("</b>\n").append(esc(nextQ));
        }
        return sb.toString();
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static boolean containsCombinedMarkers(String text) {
        String lower = text.toLowerCase();
        return (lower.contains("---jd---") && lower.contains("---resume---"))
                || (lower.contains("job description:") && lower.contains("resume:"));
    }

    private static String[] splitCombinedInput(String text) {
        String lower = text.toLowerCase();
        if (lower.contains("---jd---") && lower.contains("---resume---")) {
            int jdIdx = lower.indexOf("---jd---");
            int resIdx = lower.indexOf("---resume---");
            if (jdIdx < resIdx) {
                String jd = text.substring(jdIdx + 8, resIdx).trim();
                String res = text.substring(resIdx + 12).trim();
                return new String[]{jd, res};
            } else {
                String res = text.substring(resIdx + 12, jdIdx).trim();
                String jd = text.substring(jdIdx + 8).trim();
                return new String[]{jd, res};
            }
        }
        if (lower.contains("job description:") && lower.contains("resume:")) {
            int jdIdx = lower.indexOf("job description:");
            int resIdx = lower.indexOf("resume:");
            if (jdIdx < resIdx) {
                String jd = text.substring(jdIdx + "job description:".length(), resIdx).trim();
                String res = text.substring(resIdx + "resume:".length()).trim();
                return new String[]{jd, res};
            } else {
                String res = text.substring(resIdx + "resume:".length(), jdIdx).trim();
                String jd = text.substring(jdIdx + "job description:".length()).trim();
                return new String[]{jd, res};
            }
        }
        return null;
    }

    private static boolean looksLikeStructuredResumeOrJd(String text) {
        if (text.length() >= 80 || text.contains("\n")) {
            String lower = text.toLowerCase();
            return lower.contains("experience")
                    || lower.contains("skills")
                    || lower.contains("mandatory")
                    || lower.contains("responsibilities")
                    || lower.contains("requirements")
                    || lower.contains("education")
                    || lower.contains("projects")
                    || lower.contains("developer")
                    || lower.contains("engineer");
        }
        return false;
    }

    static boolean looksLikeJobDescription(String text) {
        if (text == null || text.isBlank()) return false;
        String lower = text.toLowerCase();
        int jdSignals = 0;
        if (lower.contains("mandatory") || lower.contains("must have")) jdSignals += 2;
        if (lower.contains("preferred") || lower.contains("nice to have")) jdSignals += 2;
        if (lower.contains("job description") || lower.contains("job title")) jdSignals += 2;
        if (lower.contains("requirements:") || lower.contains("we are looking for") || lower.contains("key responsibilities")) jdSignals += 2;
        if (lower.contains("about the role") || lower.contains("qualifications:")) jdSignals += 1;

        int resumeSignals = 0;
        if (lower.contains("education:") || lower.contains("b.tech") || lower.contains("b.e.") || lower.contains("gpa") || lower.contains("cgpa")) resumeSignals += 2;
        if (lower.contains("projects:") || lower.contains("github.com") || lower.contains("linkedin.com")) resumeSignals += 2;
        if (lower.contains("certifications:") || lower.contains("achievements:") || lower.contains("career objective") || lower.contains("declaration")) resumeSignals += 2;
        if (lower.contains("skills summary") || lower.contains("technical skills:") || lower.contains("work experience:")) resumeSignals += 1;
        if (lower.matches("(?s).*[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}.*")) resumeSignals += 1;

        return jdSignals > resumeSignals;
    }

    private static String extractFirstLineTitle(String jdText) {
        if (jdText == null || jdText.isBlank()) return "Software Engineer";
        for (String line : jdText.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.equalsIgnoreCase("job description")) {
                if (trimmed.toLowerCase().startsWith("job title:")) {
                    return trimmed.substring(10).trim();
                }
                return trimmed.length() <= 70 ? trimmed : trimmed.substring(0, 70);
            }
        }
        return "Software Engineer";
    }
}
