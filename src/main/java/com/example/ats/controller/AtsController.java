package com.example.ats.controller;

import com.example.ats.model.*;
import com.example.ats.service.AtsService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/ats")
public class AtsController {
    private final AtsService ats;

    public AtsController(AtsService ats) {
        this.ats = ats;
    }

    @PostMapping(value = "/{sessionId}/jd", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JobDescriptionProfile uploadJd(
            @PathVariable String sessionId,
            @RequestPart("file") MultipartFile file) throws IOException {
        return ats.createSession(sessionId, file);
    }

    @PostMapping(value = "/{sessionId}/resumes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<CandidateScore> uploadResumes(
            @PathVariable String sessionId,
            @RequestPart("files") List<MultipartFile> files) throws IOException {
        return ats.analyzeResumes(sessionId, files);
    }

    @GetMapping("/{sessionId}/ranking")
    public List<CandidateScore> ranking(@PathVariable String sessionId) {
        return ats.getResults(sessionId);
    }
}
