package com.example.ats.service;

import com.example.ats.model.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class ScoringService {
    private final SkillNormalizer normalizer;
    private final double technical, responsibilities, relevantExperience,
            yearsExperience, domain, education, certifications, tools, seniority;

    public ScoringService(
            SkillNormalizer normalizer,
            @Value("${app.scoring.technical-skills:25}") double technical,
            @Value("${app.scoring.responsibilities:20}") double responsibilities,
            @Value("${app.scoring.relevant-experience:15}") double relevantExperience,
            @Value("${app.scoring.years-experience:10}") double yearsExperience,
            @Value("${app.scoring.domain-experience:10}") double domain,
            @Value("${app.scoring.education:5}") double education,
            @Value("${app.scoring.certifications:5}") double certifications,
            @Value("${app.scoring.tools:5}") double tools,
            @Value("${app.scoring.seniority:5}") double seniority) {
        this.normalizer = normalizer;
        this.technical = technical;
        this.responsibilities = responsibilities;
        this.relevantExperience = relevantExperience;
        this.yearsExperience = yearsExperience;
        this.domain = domain;
        this.education = education;
        this.certifications = certifications;
        this.tools = tools;
        this.seniority = seniority;
    }

    public CandidateScore score(JobDescriptionProfile jd, CandidateProfile c) {
        Set<String> skills = normalize(c.skills());
        Set<String> mandatory = normalize(jd.mandatorySkills());
        Set<String> preferred = normalize(jd.preferredSkills());

        List<String> matchedMandatory = intersection(mandatory, skills);
        List<String> missingMandatory = difference(mandatory, skills);
        List<String> matchedPreferred = intersection(preferred, skills);
        List<String> missingPreferred = difference(preferred, skills);

        double mandatoryRate = mandatory.isEmpty() ? 100
                : matchedMandatory.size() * 100.0 / mandatory.size();
        double preferredRate = preferred.isEmpty() ? 100
                : matchedPreferred.size() * 100.0 / preferred.size();

        double technicalMatch;
        if (mandatory.isEmpty()) {
            technicalMatch = preferredRate;
        } else if (preferred.isEmpty()) {
            // Do not award free 25% credit when the JD lists no preferred skills
            technicalMatch = mandatoryRate;
        } else {
            technicalMatch = mandatoryRate * 0.75 + preferredRate * 0.25;
        }

        double responsibilityMatch = keywordMatch(jd.responsibilities(), c.responsibilities());
        double relevant = ratio(c.relevantYearsExperience(), jd.requiredYearsOfExperience());
        double years = ratio(c.totalYearsExperience(), jd.requiredYearsOfExperience());
        double domainScore = keywordMatch(jd.domains(), c.domains());
        double educationScore = keywordMatch(jd.education(), c.education());
        double certScore = keywordMatch(jd.certifications(), c.certifications());
        double toolScore = keywordMatch(jd.tools(), c.tools());

        ScoreBreakdown breakdown = new ScoreBreakdown(
                weighted(technicalMatch, technical),
                weighted(responsibilityMatch, responsibilities),
                weighted(relevant, relevantExperience),
                weighted(years, yearsExperience),
                weighted(domainScore, domain),
                weighted(educationScore, education),
                weighted(certScore, certifications),
                weighted(toolScore, tools),
                weighted(years, seniority)
        );

        List<String> strengths = new ArrayList<>();
        if (!matchedMandatory.isEmpty())
            strengths.add("Matched mandatory skills: " + String.join(", ", matchedMandatory));
        if (c.relevantYearsExperience() >= jd.requiredYearsOfExperience())
            strengths.add("Meets or exceeds required relevant experience");
        if (!matchedPreferred.isEmpty())
            strengths.add("Preferred skills: " + String.join(", ", matchedPreferred));

        List<String> gaps = new ArrayList<>();
        if (!missingMandatory.isEmpty())
            gaps.add("Missing mandatory skills: " + String.join(", ", missingMandatory));
        if (!missingPreferred.isEmpty())
            gaps.add("Missing preferred skills: " + String.join(", ", missingPreferred));

        return new CandidateScore(
                c.candidateName(), breakdown.total(), 0, breakdown,
                matchedMandatory, missingMandatory, matchedPreferred,
                missingPreferred, strengths, gaps, List.of());
    }

    private double weighted(double raw, double weight) {
        return raw * weight / 100.0;
    }

    private double ratio(double actual, double required) {
        if (required <= 0) return 100;
        return Math.min(100, actual * 100 / required);
    }

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "using", "from", "into", "that", "this",
            "are", "was", "were", "will", "have", "has", "related", "field", "work",
            "build", "built", "develop", "developed", "manage", "managed", "use", "used"
    );

    private double keywordMatch(Collection<String> required, Collection<String> actual) {
        if (required == null || required.isEmpty()) return 100;
        if (actual == null || actual.isEmpty()) return 0;

        Set<String> normalizedActual = normalize(actual);
        List<Set<String>> actualTokensList = normalizedActual.stream()
                .map(ScoringService::tokenize)
                .filter(s -> !s.isEmpty())
                .toList();

        double totalCredit = 0.0;
        for (String req : required) {
            if (req == null || req.isBlank()) continue;
            String reqNorm = normalizer.normalize(req);
            if (normalizedActual.contains(reqNorm)) {
                totalCredit += 1.0;
                continue;
            }
            // Substring fallback only when it covers a substantial portion of the text
            boolean substringMatch = reqNorm.length() >= 4 && normalizedActual.stream()
                    .anyMatch(a -> {
                        if (a.length() < 4) return false;
                        int shorter = Math.min(a.length(), reqNorm.length());
                        int longer = Math.max(a.length(), reqNorm.length());
                        return (a.contains(reqNorm) || reqNorm.contains(a)) && (shorter * 1.0 / longer) >= 0.45;
                    });
            if (substringMatch) {
                totalCredit += 1.0;
                continue;
            }
            // Token-overlap credit for descriptive responsibilities/education/certs
            Set<String> reqTokens = tokenize(reqNorm);
            if (reqTokens.isEmpty()) continue;
            double bestRatio = 0.0;
            for (Set<String> actTokens : actualTokensList) {
                long overlap = reqTokens.stream().filter(actTokens::contains).count();
                if (overlap > 0) {
                    double ratio = (double) overlap / reqTokens.size();
                    if (ratio > bestRatio) bestRatio = ratio;
                }
            }
            if (bestRatio >= 0.5) {
                totalCredit += Math.min(1.0, bestRatio);
            }
        }
        return totalCredit * 100.0 / required.size();
    }

    private static Set<String> tokenize(String text) {
        if (text == null || text.isBlank()) return Set.of();
        return Arrays.stream(text.toLowerCase().split("[^a-z0-9+#.]+"))
                .map(t -> t.replaceAll("^\\.+|\\.+$", ""))
                .filter(t -> t.length() >= 2 && !STOP_WORDS.contains(t))
                .collect(Collectors.toSet());
    }

    private Set<String> normalize(Collection<String> values) {
        if (values == null) return Set.of();
        return values.stream().filter(Objects::nonNull)
                .map(normalizer::normalize).filter(s -> !s.isBlank())
                .collect(Collectors.toSet());
    }

    private List<String> intersection(Set<String> a, Set<String> b) {
        return a.stream().filter(b::contains).sorted().toList();
    }

    private List<String> difference(Set<String> a, Set<String> b) {
        return a.stream().filter(x -> !b.contains(x)).sorted().toList();
    }
}
