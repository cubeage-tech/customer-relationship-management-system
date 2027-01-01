package com.company.crm.ai.llm;

import com.company.crm.ai.privacy.AiRedactor;
import com.company.crm.common.exception.ApiException;
import com.company.crm.integration.calllog.IntegrationCallLog;
import com.company.crm.integration.health.IntegrationHealthService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Optional;

/**
 * API-G11: a language model behind an OpenAI-style REST API (chat completions with a strict
 * JSON-schema answer, so it comes back in the shape of a Java record). xAI and Groq both speak it.
 * The same rules as every provider: SEC-5 redaction of the prompt, INT-8 credential health, INT-9
 * call log, and the NFR-7.1c 8-second budget (hard timeout; only a "try again in N seconds" answer
 * is followed, once, and only when that still fits in the budget).
 */
@Slf4j
abstract class OpenAiCompatibleGateway implements LlmProvider {

    /** What differs between the providers. {@code name}: for messages and logs, e.g. "Groq". */
    record Settings(String key, String name, String apiKey, String model, String baseUrl, long maxTokens, long timeoutSeconds) {}

    /** The least time left for the second attempt after waiting. */
    private static final long MIN_RETRY_MS = 2_000;

    private final ObjectMapper objectMapper;
    private final Settings settings;
    private final String baseUrl;
    private final Duration timeout;
    private final HttpClient http;

    /** INT-8 (optional so the class can be built without Spring). */
    @Autowired(required = false)
    private IntegrationHealthService integrationHealth;

    /** INT-9 (optional, like the health tracker). */
    @Autowired(required = false)
    private IntegrationCallLog callLog;

    OpenAiCompatibleGateway(ObjectMapper objectMapper, Settings settings) {
        this.objectMapper = objectMapper;
        this.settings = settings;
        this.baseUrl = settings.baseUrl().endsWith("/") ? settings.baseUrl().substring(0, settings.baseUrl().length() - 1) : settings.baseUrl();
        this.timeout = Duration.ofSeconds(settings.timeoutSeconds());
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(Math.min(5, settings.timeoutSeconds()))).build();
    }

    @Override
    public String key() {
        return settings.key();
    }

    @Override
    public boolean isConfigured() {
        return settings.apiKey() != null && !settings.apiKey().isBlank();
    }

    /** Provider-specific request fields. */
    void customize(ObjectNode request) {
    }

    @Override
    public <T> Optional<T> structured(String system, String prompt, Class<T> type) {
        if (!isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI is not configured for this CRM", "AI_NOT_CONFIGURED");
        }
        String body;
        try {
            body = objectMapper.writeValueAsString(request(system, prompt, type));
        } catch (Exception e) {
            throw new IllegalStateException("Could not build the AI request", e);
        }
        long deadline = System.nanoTime() + timeout.toNanos();
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .header("Authorization", "Bearer " + settings.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        IntegrationCallLog.Call call = IntegrationCallLog.start(callLog, settings.key(), "chat.completions");
        HttpResponse<String> response;
        try {
            response = http.send(request.timeout(timeout).build(), HttpResponse.BodyHandlers.ofString());
            long waitMs = response.statusCode() == 429 ? retryAfterMs(response) : -1;
            long leftMs = (deadline - System.nanoTime()) / 1_000_000 - waitMs;
            if (waitMs >= 0 && leftMs >= MIN_RETRY_MS) {
                log.info("{} is at its rate limit - trying again in {} ms", settings.name(), waitMs);
                Thread.sleep(waitMs);
                response = http.send(request.timeout(Duration.ofMillis(leftMs)).build(), HttpResponse.BodyHandlers.ofString());
            }
        } catch (HttpTimeoutException e) {
            log.warn("{} request timed out after {} s", settings.name(), timeout.toSeconds());
            call.failed(null, "timed out after " + timeout.toSeconds() + " s");
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "The AI took too long to answer — try again", "AI_TIMEOUT");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            call.failed(null, "interrupted");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI service could not be reached — try again", "AI_UNAVAILABLE");
        } catch (Exception e) {
            log.warn("{} request error: {}", settings.name(), e.getMessage());
            call.failed(null, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI service could not be reached — try again", "AI_UNAVAILABLE");
        }

        int status = response.statusCode();
        if (status == 429) {
            call.failed(429, "rate limited");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "The AI service is busy — try again in a moment", "AI_RATE_LIMITED");
        }
        if (status >= 300) {
            String error = errorMessage(response.body());
            log.warn("{} request failed ({}): {}", settings.name(), status, error);
            call.failed(status, error);
            if ((status == 401 || status == 403) && integrationHealth != null) {
                integrationHealth.authFailed(settings.key(), settings.name() + " answered HTTP " + status);
            }
            if (status == 413) {
                throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "This is too long for the AI plan in use — shorten it and try again", "AI_TOO_LONG");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI service could not answer — try again", "AI_UNAVAILABLE");
        }
        call.ok(status);
        if (integrationHealth != null) {
            integrationHealth.ok(settings.key());
        }
        return parse(response.body(), type);
    }

    /** The wait the provider asks for, or -1 when it doesn't say. */
    private static long retryAfterMs(HttpResponse<?> response) {
        try {
            return response.headers().firstValue("retry-after").map(v -> (long) (Double.parseDouble(v.trim()) * 1000)).filter(ms -> ms >= 0).orElse(-1L);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** The chat-completions request: system + redacted user message, a strict JSON-schema answer, a capped output. */
    ObjectNode request(String system, String prompt, Class<?> type) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", settings.model());
        root.put("max_tokens", settings.maxTokens());
        var messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", system);
        // SEC-5: contact, identity and account details never leave the CRM, whatever the caller built.
        messages.addObject().put("role", "user").put("content", AiRedactor.redact(prompt));
        ObjectNode format = root.putObject("response_format");
        format.put("type", "json_schema");
        ObjectNode schema = format.putObject("json_schema");
        schema.put("name", type.getSimpleName());
        schema.set("schema", JsonSchemas.of(type));
        schema.put("strict", true);
        customize(root);
        return root;
    }

    private <T> Optional<T> parse(String body, Class<T> type) {
        try {
            JsonNode message = objectMapper.readTree(body).path("choices").path(0).path("message");
            JsonNode refusal = message.path("refusal");
            if (refusal.isTextual() && !refusal.asText().isBlank()) {
                log.info("AI request declined by the model");
                return Optional.empty();
            }
            String content = message.path("content").asText("");
            if (content.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(content, type));
        } catch (Exception e) {
            log.warn("{} answer could not be read: {}", settings.name(), e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The AI answer was incomplete — try again", "AI_UNAVAILABLE");
        }
    }

    private String errorMessage(String body) {
        try {
            JsonNode node = objectMapper.readTree(body);
            JsonNode error = node.path("error");
            String text = error.isTextual() ? error.asText() : error.path("message").asText(node.path("message").asText(""));
            return text.isBlank() ? "HTTP error" : text;
        } catch (Exception e) {
            return body == null ? "HTTP error" : body.length() > 200 ? body.substring(0, 200) : body;
        }
    }
}
