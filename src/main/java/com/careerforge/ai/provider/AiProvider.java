package com.careerforge.ai.provider;

/**
 * AI provider abstraction.
 * Implementations: GroqAiProvider (Spring AI), OpenRouterAiProvider (REST fallback).
 * Allows swapping providers (including future Ollama) without changing calling code.
 */
public interface AiProvider {

    /**
     * Send a prompt and return the text response.
     * Must throw an exception (not return null) on failure, so the chain can fall through.
     */
    String generate(String prompt);

    /** Provider name used for logging. */
    String getProviderName();

    /** True if the provider is configured with a valid API key. */
    boolean isAvailable();
}
