package com.company.crm.ai.llm;

import java.util.Optional;

/**
 * API-G11: the language model behind the AI features that need one (chat, writing, sentiment) —
 * Anthropic Claude, xAI Grok or a model on Groq, whichever is configured (see {@link LlmRouter}).
 * Lead scoring and forecasting are computed from CRM data and don't use it.
 */
public interface LlmGateway {

    /** False when no model provider is configured — the AI endpoints that need one then answer 503. */
    boolean isConfigured();

    /**
     * Asks the model and returns its answer as {@code type} (JSON constrained to that shape), or
     * empty if the model declined to answer.
     */
    <T> Optional<T> structured(String system, String prompt, Class<T> type);

    /** The longest prompt, in characters, worth sending; 0 or less = no special limit. */
    default int maxPromptChars() {
        return 0;
    }

    /** The provider answering (anthropic | xai | groq), or "none". */
    default String provider() {
        return isConfigured() ? "anthropic" : "none";
    }
}
