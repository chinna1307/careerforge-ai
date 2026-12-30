package com.careerforge.service;

import com.careerforge.dto.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Identifies and prioritizes skill gaps from match results.
 * Priority logic is deterministic Java — not LLM-based.
 *
 * Priority rules:
 *   HIGH   = mandatory skill AND (NOT_FOUND or CLAIMED_ONLY)
 *   MEDIUM = mandatory + WEAK_EVIDENCE, OR preferred + NOT_FOUND
 *   LOW    = preferred + (CLAIMED_ONLY or WEAK_EVIDENCE)
 */
@Service
public class SkillGapService {

    public List<SkillGap> identifyGaps(List<SkillMatchInfo> matches) {
        List<SkillGap> gaps = new ArrayList<>();

        for (SkillMatchInfo match : matches) {
            if (match.evidenceLevel() == EvidenceLevel.STRONG_EVIDENCE
                    || match.evidenceLevel() == EvidenceLevel.DEMONSTRATED) {
                continue; // Not a gap
            }

            SkillGap.Priority priority = determinePriority(match);
            String reason = buildReason(match);

            gaps.add(new SkillGap(
                    match.requiredSkill(),
                    match.normalizedSkill(),
                    priority,
                    match.isMandatory(),
                    match.evidenceLevel(),
                    reason
            ));
        }

        // Sort: HIGH → MEDIUM → LOW, mandatory first within same priority
        gaps.sort(Comparator
                .comparing(SkillGap::priority)
                .thenComparing((g) -> g.isMandatory() ? 0 : 1));

        return gaps;
    }

    private SkillGap.Priority determinePriority(SkillMatchInfo match) {
        if (match.isMandatory()) {
            if (match.evidenceLevel() == EvidenceLevel.NOT_FOUND
                    || match.evidenceLevel() == EvidenceLevel.CLAIMED_ONLY) {
                return SkillGap.Priority.HIGH;
            }
            return SkillGap.Priority.MEDIUM; // WEAK_EVIDENCE
        } else {
            if (match.evidenceLevel() == EvidenceLevel.NOT_FOUND) {
                return SkillGap.Priority.MEDIUM;
            }
            return SkillGap.Priority.LOW; // CLAIMED_ONLY or WEAK_EVIDENCE for preferred
        }
    }

    private String buildReason(SkillMatchInfo match) {
        String mandatory = match.isMandatory() ? "MANDATORY" : "PREFERRED";
        return switch (match.evidenceLevel()) {
            case NOT_FOUND     -> mandatory + " skill not found in resume.";
            case CLAIMED_ONLY  -> mandatory + " skill listed in skills section only — no demonstrated project evidence.";
            case WEAK_EVIDENCE -> mandatory + " skill mentioned briefly — strengthen with a dedicated project.";
            default            -> mandatory + " skill — insufficient evidence.";
        };
    }
}
