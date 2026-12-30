package com.example.ats.service;

import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Service
public class DocumentParser {
    private final Tika tika = new Tika();

    public String extractText(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }

        String type = tika.detect(file.getInputStream());
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();

        boolean supported = type.equals("application/pdf")
                || type.contains("wordprocessingml")
                || type.equals("text/plain")
                || type.equals("application/octet-stream")
                || name.endsWith(".pdf")
                || name.endsWith(".docx")
                || name.endsWith(".txt")
                || name.endsWith(".doc");

        if (!supported) {
            throw new IllegalArgumentException("Unsupported file type: " + type);
        }

        String text;
        try {
            text = tika.parseToString(file.getInputStream());
        } catch (org.apache.tika.exception.TikaException e) {
            throw new IOException("Failed to parse document: " + e.getMessage(), e);
        }
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("No readable text found in " + name);
        }
        return text;
    }
}
