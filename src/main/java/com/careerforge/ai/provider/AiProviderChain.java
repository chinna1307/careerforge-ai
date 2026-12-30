package com.careerforge.ai.provider;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * AI Provider Chain — tries providers in order: Groq → OpenRouter.
 * This is the single @Primary AiProvider injected everywhere.
 *
 * Provider order is configured by the constructor parameter list.
 * Any provider that throws an exception is skipped.
 * If all providers fail, throws AiProviderException.
 */
@Component
@Primary
public class AiProviderChain implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(AiProviderChain.class);

    private final List<AiProvider> providers;

    public AiProviderChain(GroqAiProvider groq, OpenRouterAiProvider openRouter) {
        // Order: Groq first, OpenRouter fallback
        this.providers = List.of(groq, openRouter);
    }

    @Override
    public String generate(String prompt) {
        Exception lastException = null;

        for (AiProvider provider : providers) {
            if (!provider.isAvailable()) {
                log.info("[AiChain] Skipping {} — not configured", provider.getProviderName());
                continue;
            }

            try {
                log.info("[AiChain] Trying provider: {}", provider.getProviderName());
                String result = provider.generate(prompt);
                log.info("[AiChain] Success with provider: {}", provider.getProviderName());
                return result;
            } catch (Exception e) {
                log.warn("[AiChain] Provider {} failed: {} — trying next",
                        provider.getProviderName(), e.getMessage());
                lastException = e;
            }
        }

        String errorMsg = "All AI providers failed or are not configured. " +
                "Please set GROQ_API_KEY or OPENROUTER_API_KEY environment variables.";
        log.error("[AiChain] {}", errorMsg);
        if (lastException != null) {
            throw new AiProviderException(errorMsg, lastException);
        }
        throw new AiProviderException(errorMsg);
    }

    @Override
    public String getProviderName() {
        return "AiProviderChain[Groq→OpenRouter]";
    }

    @Override
    public boolean isAvailable() {
        return providers.stream().anyMatch(AiProvider::isAvailable);
    }
}
