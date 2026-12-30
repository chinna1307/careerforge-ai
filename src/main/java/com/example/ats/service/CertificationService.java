package com.example.ats.service;

import com.example.ats.model.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CertificationService {
    private final SkillNormalizer normalizer;

    public CertificationService(SkillNormalizer normalizer) {
        this.normalizer = normalizer;
    }

    public List<CertificationRecommendation> recommend(
            JobDescriptionProfile jd, CandidateProfile candidate) {

        List<String> rawSkills = candidate.skills() != null ? candidate.skills() : List.of();
        List<String> rawMandatory = jd.mandatorySkills() != null ? jd.mandatorySkills() : List.of();

        String skillsText = String.join(" ", rawSkills).toLowerCase();
        String jdText = String.join(" ", rawMandatory).toLowerCase();
        String jobTitleLower = jd.jobTitle() != null ? jd.jobTitle().toLowerCase() : "";
        String fullJdLower = jobTitleLower + " " + jdText;

        Set<String> normSkills = rawSkills.stream()
                .filter(Objects::nonNull)
                .map(normalizer::normalize)
                .collect(Collectors.toSet());

        Set<String> normMandatory = rawMandatory.stream()
                .filter(Objects::nonNull)
                .map(normalizer::normalize)
                .collect(Collectors.toSet());

        List<CertificationRecommendation> result = new ArrayList<>();

        // Cloud & DevOps gaps
        boolean needsK8s = (jdText.contains("kubernetes") || normMandatory.contains("kubernetes") || jdText.contains("k8s"));
        boolean hasK8s = (skillsText.contains("kubernetes") || skillsText.contains("k8s") || normSkills.contains("kubernetes"));
        if (needsK8s && !hasK8s) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Certified Kubernetes Administrator (CKA)",
                    "Kubernetes is required but is not clearly demonstrated.",
                    "Kubernetes",
                    "Addresses a mandatory JD skill."));
        }

        boolean needsAws = (jdText.contains("aws") || normMandatory.contains("aws") || jdText.contains("amazon web services"));
        boolean hasAws = (skillsText.contains("aws") || normSkills.contains("aws"));
        if (needsAws && !hasAws) {
            addIfAbsent(result, new CertificationRecommendation(
                    "AWS Certified DevOps Engineer – Professional",
                    "AWS is required but is not clearly demonstrated.",
                    "AWS",
                    "Addresses the cloud requirement."));
        }

        boolean needsTf = (jdText.contains("terraform") || normMandatory.contains("terraform"));
        boolean hasTf = (skillsText.contains("terraform") || normSkills.contains("terraform"));
        if (needsTf && !hasTf) {
            addIfAbsent(result, new CertificationRecommendation(
                    "HashiCorp Certified: Terraform Associate",
                    "Terraform is required but is not clearly demonstrated.",
                    "Terraform",
                    "Addresses the infrastructure-as-code requirement."));
        }

        boolean needsAzure = normMandatory.contains("azure") || fullJdLower.contains("azure");
        if (needsAzure && !normSkills.contains("azure")) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Microsoft Certified: Azure Fundamentals (AZ-900)",
                    "Azure cloud skills are requested but missing from the profile.",
                    "Azure",
                    "Addresses the Azure cloud requirement."));
        }

        boolean needsGcp = normMandatory.contains("gcp") || fullJdLower.contains("google cloud");
        if (needsGcp && !normSkills.contains("gcp")) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Google Cloud Associate Cloud Engineer",
                    "GCP skills are requested but missing from the profile.",
                    "GCP",
                    "Addresses the Google Cloud requirement."));
        }

        // Role-specific gaps
        if ((normMandatory.contains("java") || normMandatory.contains("spring boot") || JdAnalyzer.containsTerm(fullJdLower, "java"))
                && (!normSkills.contains("java") || !normSkills.contains("spring boot"))) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Oracle Certified Professional: Java SE 21 Developer",
                    "Deepens core Java and backend engineering credibility.",
                    "Java",
                    "Strongly aligned with Java/Spring backend roles."));
        }
        if ((normMandatory.contains("spring boot") || fullJdLower.contains("spring boot"))
                && !normSkills.contains("spring boot")) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Spring Certified Professional (VMware)",
                    "Validates production Spring Boot and REST API skills.",
                    "Spring Boot",
                    "Directly targets a mandatory backend framework."));
        }
        if ((normMandatory.contains("docker") || fullJdLower.contains("docker"))
                && !normSkills.contains("docker")) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Docker Certified Associate (DCA)",
                    "Demonstrates containerization and deployment proficiency.",
                    "Docker",
                    "Directly addresses containerization requirements."));
        }
        if ((normMandatory.contains("postgresql") || normMandatory.contains("mysql") || fullJdLower.contains("sql"))
                && (!normSkills.contains("postgresql") && !normSkills.contains("mysql") && !normSkills.contains("sql"))) {
            addIfAbsent(result, new CertificationRecommendation(
                    "PostgreSQL Certified Associate",
                    "Builds verifiable relational database and SQL skills.",
                    "PostgreSQL / SQL",
                    "Addresses database design and querying requirements."));
        }
        if (fullJdLower.contains("react") || fullJdLower.contains("frontend") || fullJdLower.contains("front-end")) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Meta Front-End Developer Professional Certificate",
                    "Strengthens React, JavaScript, and modern UI engineering fundamentals.",
                    "Frontend / React",
                    "Relevant to frontend and full-stack roles."));
        }
        if (fullJdLower.contains("python") || fullJdLower.contains("data") || fullJdLower.contains("machine learning")) {
            addIfAbsent(result, new CertificationRecommendation(
                    "AWS Certified Data Engineer – Associate",
                    "Strengthens Python, data pipeline, and analytics engineering credibility.",
                    "Data / Python",
                    "Relevant to Python and data-focused roles."));
        }

        // Mechanical / CAD / Manufacturing engineering roles
        boolean isMechanicalRole = fullJdLower.contains("mechanical")
                || fullJdLower.contains("cad")
                || fullJdLower.contains("solidworks")
                || fullJdLower.contains("autocad")
                || fullJdLower.contains("gd&t")
                || fullJdLower.contains("3d modeling")
                || fullJdLower.contains("manufacturing")
                || fullJdLower.contains("drafting");
        if (isMechanicalRole) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Certified SolidWorks Associate (CSWA)",
                    "Validates 3D CAD modeling, assembly design, and drafting fundamentals.",
                    "3D Modeling / CAD",
                    "Directly aligned with mechanical design roles."));
            addIfAbsent(result, new CertificationRecommendation(
                    "Autodesk Certified Professional: AutoCAD",
                    "Demonstrates manufacturing drawing preparation and component drafting mastery.",
                    "Drafting / CAD",
                    "Industry-recognized credential for design engineers."));
            addIfAbsent(result, new CertificationRecommendation(
                    "ASME GD&T Technologist (Y14.5)",
                    "Verifies geometric dimensioning, tolerancing, and fit analysis skills.",
                    "GD&T / Tolerance Analysis",
                    "Directly targets core mechanical design requirements."));
        }

        // General role-aware fallbacks so exactly 3 recommendations are always returned
        boolean isJavaRole = JdAnalyzer.containsTerm(fullJdLower, "java")
                || fullJdLower.contains("spring")
                || fullJdLower.contains("backend");
        if (isJavaRole) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Oracle Certified Professional: Java SE 21 Developer",
                    "Validates mastery of modern Java APIs and backend development.",
                    "Java",
                    "High-value credential for backend engineering roles."));
            addIfAbsent(result, new CertificationRecommendation(
                    "Spring Certified Professional (VMware)",
                    "Strengthens Spring Boot, Spring Security, and microservice fundamentals.",
                    "Spring Boot",
                    "Directly relevant to Java backend roles."));
        }

        boolean isNonItRole = isMechanicalRole
                || fullJdLower.contains("civil")
                || fullJdLower.contains("electrical")
                || fullJdLower.contains("finance")
                || fullJdLower.contains("marketing")
                || fullJdLower.contains("hr ");
        if (isNonItRole) {
            addIfAbsent(result, new CertificationRecommendation(
                    "Lean Six Sigma Green Belt",
                    "Strengthens process quality, root-cause analysis, and continuous improvement skills.",
                    "Quality / Process",
                    "Broadly valued across engineering and operations roles."));
            addIfAbsent(result, new CertificationRecommendation(
                    "Project Management Professional (PMP) / CAPM",
                    "Builds structured planning, scheduling, and cross-functional delivery credibility.",
                    "Project Management",
                    "Useful for advancing in engineering and business roles."));
        }

        addIfAbsent(result, new CertificationRecommendation(
                "AWS Certified Cloud Practitioner",
                "Strengthens cloud fundamentals.",
                "Cloud fundamentals",
                "Useful for cloud-oriented roles."));
        addIfAbsent(result, new CertificationRecommendation(
                "Linux Foundation Certified System Administrator (LFCS)",
                "Strengthens Linux administration fundamentals.",
                "Linux",
                "Useful for infrastructure and DevOps roles."));
        addIfAbsent(result, new CertificationRecommendation(
                "Prometheus Certified Associate (PCA)",
                "Strengthens observability knowledge.",
                "Observability",
                "Relevant to DevOps/SRE roles."));

        return result.stream().limit(3).toList();
    }

    private void addIfAbsent(List<CertificationRecommendation> list, CertificationRecommendation rec) {
        if (list.size() < 3 && list.stream().noneMatch(r -> r.certification().equals(rec.certification()))) {
            list.add(rec);
        }
    }
}
