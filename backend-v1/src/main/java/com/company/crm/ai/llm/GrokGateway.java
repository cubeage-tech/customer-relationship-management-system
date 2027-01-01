package com.company.crm.ai.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * API-G11: xAI Grok. Key: XAI_API_KEY (from the xAI console, starts with "xai-"); model: XAI_MODEL.
 * Not to be confused with {@link GroqGateway}, a different company whose keys start with "gsk_".
 */
@Component
public class GrokGateway extends OpenAiCompatibleGateway {

    public static final String KEY = "xai";

    public GrokGateway(ObjectMapper objectMapper,
                       @Value("${app.ai.xai.api-key:}") String apiKey,
                       @Value("${app.ai.xai.model:grok-4.20-0309-non-reasoning}") String model,
                       @Value("${app.ai.xai.base-url:https://api.x.ai/v1}") String baseUrl,
                       @Value("${app.ai.max-tokens:4096}") long maxTokens,
                       @Value("${app.ai.timeout-seconds:8}") long timeoutSeconds) {
        super(objectMapper, new Settings(KEY, "xAI", apiKey, model, baseUrl, maxTokens, timeoutSeconds));
    }
}
