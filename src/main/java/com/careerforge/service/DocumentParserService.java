package com.careerforge.service;

import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * Parses uploaded resume files (PDF, DOCX, TXT) to plain text.
 * Uses Apache Tika as the universal parser — no Python required.
 *
 * Extension points: OCR support can be added via Tika + Tesseract integration.
 */
@Service
public class DocumentParserService {

    private static final Logger log = LoggerFactory.getLogger(DocumentParserService.class);

    private static final long MAX_SIZE_BYTES = 10 * 1024 * 1024; // 10 MB
    private final Tika tika = new Tika();

    /**
     * Parse a multipart file upload to plain text.
     *
     * @param file the uploaded file
     * @return extracted plain text
     * @throws IllegalArgumentException if file type or size is invalid
     * @throws IOException if parsing fails
     */
    public String parse(MultipartFile file) throws IOException {
        validateFile(file);

        log.info("[DocumentParser] Parsing file: {} ({} bytes, type: {})",
                file.getOriginalFilename(), file.getSize(), file.getContentType());

        try (InputStream inputStream = file.getInputStream()) {
            String text = tika.parseToString(inputStream);
            log.info("[DocumentParser] Extracted {} characters from {}", text.length(), file.getOriginalFilename());
            return text;
        } catch (TikaException e) {
            log.error("[DocumentParser] Tika parsing failed for {}: {}", file.getOriginalFilename(), e.getMessage());
            throw new IOException("Failed to parse document: " + e.getMessage(), e);
        }
    }

    /**
     * Parse plain text input directly (e.g. when user pastes resume text).
     */
    public String parseText(String resumeText) {
        if (resumeText == null || resumeText.isBlank()) {
            throw new IllegalArgumentException("Resume text cannot be empty");
        }
        return resumeText.strip();
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("No file uploaded or file is empty");
        }

        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new IllegalArgumentException("File too large. Maximum allowed size is 10 MB");
        }

        String contentType = file.getContentType();
        if (contentType != null && !isAllowedType(contentType)) {
            throw new IllegalArgumentException(
                    "Unsupported file type: " + contentType +
                    ". Supported types: PDF, DOCX, TXT");
        }

        String filename = file.getOriginalFilename();
        if (filename != null) {
            String lower = filename.toLowerCase();
            if (!lower.endsWith(".pdf") && !lower.endsWith(".docx")
                    && !lower.endsWith(".txt") && !lower.endsWith(".doc")) {
                throw new IllegalArgumentException(
                        "Unsupported file extension. Supported: .pdf, .docx, .txt");
            }
        }
    }

    private boolean isAllowedType(String contentType) {
        return contentType.equals("application/pdf")
                || contentType.equals("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                || contentType.equals("application/msword")
                || contentType.equals("text/plain")
                || contentType.equals("application/octet-stream"); // some browsers send this
    }
}
