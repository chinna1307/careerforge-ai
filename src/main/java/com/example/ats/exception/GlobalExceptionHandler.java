package com.example.ats.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> notFound(NoResourceFoundException e) {
        log.debug("[GlobalException] Resource not found: {}", e.getResourcePath());
        return Map.of("error", "Not found");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(IllegalArgumentException e) {
        log.warn("[GlobalException] Bad request: {}", e.getMessage());
        return Map.of("error", e.getMessage() != null ? e.getMessage() : "Bad request");
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public Map<String, String> stateError(IllegalStateException e) {
        log.warn("[GlobalException] Unprocessable entity: {}", e.getMessage());
        return Map.of("error", e.getMessage() != null ? e.getMessage() : "Unprocessable entity");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> uploadSizeExceeded(MaxUploadSizeExceededException e) {
        log.warn("[GlobalException] File size exceeded: {}", e.getMessage());
        return Map.of("error", "File too large. Maximum allowed request size is 50 MB");
    }

    @ExceptionHandler(MultipartException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> multipartError(MultipartException e) {
        log.warn("[GlobalException] Multipart error: {}", e.getMessage());
        return Map.of("error", e.getMessage() != null ? e.getMessage() : "Failed to parse multipart request");
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String, String> internal(Exception e) {
        log.error("[GlobalException] Internal error", e);
        return Map.of("error", "Internal processing error");
    }
}
