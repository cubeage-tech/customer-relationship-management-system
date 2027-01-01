package com.company.crm.ai.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * API-G11: open models hosted by Groq (groq.com). Key: GROQ_API_KEY (from the Groq console, starts
 * with "gsk_"); model: GROQ_MODEL — one that supports strict JSON-schema answers. Groq's smaller
 * plans allow few tokens a minute, so long prompts are kept to GROQ_MAX_PROMPT_CHARS.
 */
@Component
public class GroqGateway extends OpenAiCompatibleGateway {

    public static final String KEY = "groq";

    private final String effort;
    private final int maxPromptChars;

    public GroqGateway(ObjectMapper objectMapper,
                       @Value("${app.ai.groq.api-key:}") String apiKey,
                       @Value("${app.ai.groq.model:openai/gpt-oss-120b}") String model,
                       @Value("${app.ai.groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
                       @Value("${app.ai.groq.max-prompt-chars:12000}") int maxPromptChars,
                       @Value("${app.ai.effort:low}") String effort,
                       @Value("${app.ai.max-tokens:4096}") long maxTokens,
                       @Value("${app.ai.timeout-seconds:8}") long timeoutSeconds) {
        super(objectMapper, new Settings(KEY, "Groq", apiKey, model, baseUrl, maxTokens, timeoutSeconds));
        this.maxPromptChars = maxPromptChars;
        // gpt-oss models take a reasoning effort; other models refuse the field.
        this.effort = model.contains("gpt-oss") && effort != null && effort.matches("low|medium|high") ? effort : null;
    }

    @Override
    public int maxPromptChars() {
        return maxPromptChars;
    }

    @Override
    void customize(ObjectNode request) {
        if (effort != null) {
            request.put("reasoning_effort", effort);
        }
    }
}
