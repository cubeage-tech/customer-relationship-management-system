package com.company.crm.ai;

import com.company.crm.ai.dto.AiDtos.ChatPlan;
import com.company.crm.ai.dto.AiDtos.SentimentJudgement;
import com.company.crm.ai.llm.GrokGateway;
import com.company.crm.ai.llm.GroqGateway;
import com.company.crm.ai.llm.JsonSchemas;
import com.company.crm.ai.llm.LlmRouter;
import com.company.crm.common.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** API-G11: Groq as the language model, against a local stand-in for its API. */
class GroqGatewayTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicInteger status = new AtomicInteger(200);
    private final java.util.Queue<String> busyFor = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private HttpServer server;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/openai/v1/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String wait = busyFor.poll();
            if (wait != null) {
                exchange.getResponseHeaders().add("Retry-After", wait);
                exchange.sendResponseHeaders(429, -1);
                exchange.close();
                return;
            }
            byte[] body = ("{\"choices\":[{\"message\":{\"content\":\"{\\\"sentiment\\\":\\\"positive\\\",\\\"score\\\":0.9,"
                    + "\\\"churnRisk\\\":\\\"low\\\",\\\"reason\\\":\\\"Thanks\\\"}\"}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private GroqGateway gateway(String key, String model) {
        return new GroqGateway(mapper, key, model, "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/v1", 12000, "low", 4096, 8);
    }

    @Test
    void asksWithAStrictSchemaAndReasoningEffortOnlyWhereTheModelTakesIt() throws Exception {
        assertThat(gateway("gsk_test", "openai/gpt-oss-120b").structured("s", "mail buyer@acme.test", SentimentJudgement.class))
                .contains(new SentimentJudgement("positive", 0.9, "low", "Thanks"));
        JsonNode sent = mapper.readTree(requestBody.get());
        assertThat(sent.path("reasoning_effort").asText()).isEqualTo("low");
        assertThat(sent.path("response_format").path("json_schema").path("strict").asBoolean()).isTrue();
        assertThat(requestBody.get()).doesNotContain("buyer@acme.test"); // SEC-5

        gateway("gsk_test", "qwen/qwen3.8-27b").structured("s", "p", SentimentJudgement.class);
        assertThat(mapper.readTree(requestBody.get()).has("reasoning_effort")).isFalse();
    }

    /** Found with the live model: a strict provider rejects a null the schema doesn't allow, so every chat question failed. */
    @Test
    void filtersTheQuestionDoesNotMentionMayBeNull() {
        JsonNode plan = JsonSchemas.of(ChatPlan.class).path("properties");
        assertThat(plan.path("days").path("type").toString()).isEqualTo("[\"integer\",\"null\"]");
        assertThat(plan.path("minValue").path("type").toString()).isEqualTo("[\"number\",\"null\"]");
        assertThat(plan.path("intent").path("type").asText()).isEqualTo("string");
    }

    @Test
    void aShortWaitIsFollowedOnceAndALongOneIsNot() {
        busyFor.add("1");
        assertThat(gateway("gsk_test", "openai/gpt-oss-120b").structured("s", "p", SentimentJudgement.class)).isPresent();

        for (List<String> waits : List.of(List.of("1", "1"), List.of("30"))) {
            busyFor.addAll(waits);
            assertThatThrownBy(() -> gateway("gsk_test", "openai/gpt-oss-120b").structured("s", "p", SentimentJudgement.class))
                    .isInstanceOf(ApiException.class).extracting("errorCode").isEqualTo("AI_RATE_LIMITED");
            assertThat(busyFor).isEmpty();
        }
    }

    @Test
    void aPromptTooLongForThePlanIsSaidClearly() {
        status.set(413);
        assertThatThrownBy(() -> gateway("gsk_test", "openai/gpt-oss-120b").structured("s", "p", SentimentJudgement.class))
                .isInstanceOf(ApiException.class).extracting("errorCode").isEqualTo("AI_TOO_LONG");
    }

    @Test
    void theRouterFallsBackToGroqAndPassesItsPromptLimit() {
        GrokGateway noGrok = new GrokGateway(mapper, "", "m", "http://127.0.0.1:1", 10, 1);
        LlmRouter auto = new LlmRouter(List.of(noGrok, gateway("gsk_test", "openai/gpt-oss-120b")), "auto");
        assertThat(auto.provider()).isEqualTo("groq");
        assertThat(auto.maxPromptChars()).isEqualTo(12000);
        assertThat(new LlmRouter(List.of(noGrok, gateway("", "m")), "groq").isConfigured()).isFalse();
    }
}
