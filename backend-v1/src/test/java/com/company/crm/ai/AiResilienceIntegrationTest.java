package com.company.crm.ai;

import com.company.crm.ai.dto.AiDtos.ChatPlan;
import com.company.crm.ai.dto.AiDtos.ChatWording;
import com.company.crm.ai.dto.AiDtos.SentimentJudgement;
import com.company.crm.ai.llm.LlmGateway;
import com.company.crm.ai.service.AiAssistantService;
import com.company.crm.ai.service.MeetingSummaryService;
import com.company.crm.ai.service.SentimentService;
import com.company.crm.common.enums.CommunicationChannel;
import com.company.crm.common.exception.ApiException;
import com.company.crm.communication.service.CommunicationService;
import com.company.crm.communication.service.CommunicationService.InboundMessage;
import com.company.crm.support.PostgresIntegrationTest;
import com.company.crm.support.TestTenants.TestTenant;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.company.crm.common.enums.RoleType.ADMIN;
import static com.company.crm.common.enums.RoleType.SALES_EXECUTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * What happens when the AI is slow or busy: FR-AI-4.1 (chat stays within one time budget and holds no
 * transaction), FR-AI-6.1 (a message is classified later instead of never), FR-AI-7.2 (a long
 * conversation is fitted to the provider's limit).
 */
class AiResilienceIntegrationTest extends PostgresIntegrationTest {

    @MockitoBean private LlmGateway llm;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private AiAssistantService assistant;
    @Autowired private SentimentService sentiment;
    @Autowired private CommunicationService communicationService;

    private TestTenant tenant;
    private String adminToken;
    private Object originalRetry;
    private final String buyer = "retry" + System.nanoTime() + "@buyer.test";

    @BeforeEach
    void setUp() {
        tenant = testTenants.tenantWithAllRoles("Resilient Co " + System.nanoTime());
        adminToken = tenant.token(ADMIN);
        when(llm.isConfigured()).thenReturn(true);
        originalRetry = ReflectionTestUtils.getField(sentiment, "retryAfterMs");
    }

    @AfterEach
    void restore() {
        ReflectionTestUtils.setField(assistant, "budgetSeconds", 8L);
        ReflectionTestUtils.setField(sentiment, "retryAfterMs", originalRetry);
    }

    @Test
    void aSlowWordingStillGivesTheRecordsWithinTheBudget() throws Exception {
        lead("Asha");
        ReflectionTestUtils.setField(assistant, "budgetSeconds", 2L);
        AtomicBoolean inTransaction = new AtomicBoolean();
        when(llm.structured(anyString(), anyString(), eq(ChatPlan.class))).thenAnswer(i -> {
            inTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            return Optional.of(new ChatPlan("leads", null, null, null, null, null, null, null, null, null));
        });
        when(llm.structured(anyString(), anyString(), eq(ChatWording.class))).thenAnswer(i -> {
            Thread.sleep(6000);
            return Optional.of(new ChatWording("late", null));
        });

        long start = System.nanoTime();
        send(post("/api/ai/chat"), "{\"question\":\"Show my leads\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer").value("Found 1: leads."))
                .andExpect(jsonPath("$.data.recommendedAction").value(startsWith("Start with the first leads")))
                .andExpect(jsonPath("$.data.rows[0].label").value("Asha"));
        assertThat((System.nanoTime() - start) / 1_000_000).isBetween(1900L, 3500L);
        assertThat(inTransaction).isFalse(); // no database connection held while the AI thinks
    }

    /** Found with the live model: "closing this month" listed deals without a closing date. */
    @Test
    void dealsClosingInAPeriodAreOnlyThoseDatedInIt() throws Exception {
        long customer = idOf(send(post("/api/customers"), "{\"companyName\":\"Period Co\",\"industry\":\"trading\"}"));
        java.time.LocalDate first = java.time.LocalDate.now().withDayOfMonth(1);
        for (Object date : new Object[]{first, first.plusMonths(1), null}) {
            jdbc.update("INSERT INTO opportunities (tenant_id, customer_id, stage, deal_value, expected_closing_date) VALUES (?, ?, 'proposal', 100, CAST(? AS date))",
                    tenant.tenant().getId(), customer, date == null ? null : date.toString());
        }
        when(llm.structured(anyString(), anyString(), eq(ChatWording.class))).thenReturn(Optional.empty());
        for (String period : List.of("this_month", "next_month")) {
            when(llm.structured(anyString(), anyString(), eq(ChatPlan.class)))
                    .thenReturn(Optional.of(new ChatPlan("likely_deals", null, null, null, null, null, null, null, period, null)));
            send(post("/api/ai/chat"), "{\"question\":\"Deals closing?\"}").andExpect(jsonPath("$.data.matchCount").value(1))
                    .andExpect(jsonPath("$.data.rows[0].detail").value(org.hamcrest.Matchers.endsWith("closing " + (period.startsWith("this") ? first : first.plusMonths(1)))));
        }
    }

    @Test
    void aBusyAiForTheWordingIsNotAnErrorButForTheQuestionItIs() throws Exception {
        when(llm.structured(anyString(), anyString(), eq(ChatPlan.class)))
                .thenReturn(Optional.of(new ChatPlan("leads", null, "contacted", null, null, null, null, null, null, null)));
        when(llm.structured(anyString(), anyString(), eq(ChatWording.class))).thenThrow(busy());
        send(post("/api/ai/chat"), "{\"question\":\"Contacted leads?\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answer").value("Nothing found: leads (contacted)."));

        when(llm.structured(anyString(), anyString(), eq(ChatPlan.class))).thenThrow(busy());
        send(post("/api/ai/chat"), "{\"question\":\"Contacted leads?\"}").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("AI_RATE_LIMITED"));
    }

    @Test
    void aMessageIsClassifiedLaterWhenTheAiWasBusy() throws Exception {
        ReflectionTestUtils.setField(sentiment, "retryAfterMs", new long[]{100, 100});
        send(post("/api/customers"), "{\"companyName\":\"Retry Buyer\",\"industry\":\"trading\",\"email\":\"" + buyer + "\",\"ownerId\":"
                + tenant.user(SALES_EXECUTIVE).getId() + "}").andExpect(status().isOk());
        send(put("/api/ai/settings"), "{\"aiEnabled\":true,\"messageContent\":true,\"autoSentiment\":true}").andExpect(status().isOk());
        when(llm.structured(anyString(), anyString(), eq(SentimentJudgement.class))).thenThrow(busy()).thenThrow(busy())
                .thenReturn(Optional.of(new SentimentJudgement("positive", 0.8, "low", "Happy")));

        long message = inbound("Thank you, the new pumps work very well.");
        verify(llm, timeout(5000).times(3)).structured(anyString(), anyString(), eq(SentimentJudgement.class));
        assertThat(storedSentiment(message)).isEqualTo("positive");
    }

    @Test
    void retryingStopsAfterTheLastWaitAndNeverStartsForALastingProblem() throws Exception {
        ReflectionTestUtils.setField(sentiment, "retryAfterMs", new long[]{50});
        send(post("/api/customers"), "{\"companyName\":\"Retry Buyer\",\"industry\":\"trading\",\"email\":\"" + buyer + "\"}").andExpect(status().isOk());
        send(put("/api/ai/settings"), "{\"aiEnabled\":true,\"messageContent\":true,\"autoSentiment\":true}").andExpect(status().isOk());
        when(llm.structured(anyString(), anyString(), eq(SentimentJudgement.class))).thenThrow(busy());
        inbound("The first message of this test.");
        Thread.sleep(1000);
        verify(llm, times(2)).structured(anyString(), anyString(), eq(SentimentJudgement.class));

        when(llm.structured(anyString(), anyString(), eq(SentimentJudgement.class)))
                .thenThrow(new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "too long", "AI_TOO_LONG"));
        inbound("The second message of this test.");
        Thread.sleep(1000);
        verify(llm, times(3)).structured(anyString(), anyString(), eq(SentimentJudgement.class));
    }

    @Test
    void aLongConversationIsFittedToTheProvidersLimit() throws Exception {
        when(llm.maxPromptChars()).thenReturn(12_000);
        when(llm.structured(anyString(), anyString(), eq(MeetingSummaryService.SummaryPlan.class))).thenReturn(Optional.of(
                new MeetingSummaryService.SummaryPlan("Overview", List.of("a"), List.of(), List.of(), "neutral", List.of())));
        long customer = idOf(send(post("/api/customers"), "{\"companyName\":\"Long Talk\",\"industry\":\"trading\"}"));
        long meeting = idOf(send(post("/api/meetings"), "{\"customerId\":" + customer + ",\"title\":\"Review\",\"startsAt\":\"2027-03-01T10:00:00\",\"endsAt\":\"2027-03-01T11:00:00\"}"));
        String text = "START " + "Ravi: we talked about pumps. ".repeat(2000) + " FINISH";
        send(put("/api/meetings/" + meeting + "/transcript"), "{\"text\":\"" + text
                + "\",\"source\":\"pasted\",\"consentConfirmed\":true,\"consentGivenBy\":\"Ravi\",\"consentMethod\":\"verbal\"}").andExpect(status().isOk());

        send(post("/api/meetings/" + meeting + "/ai-summary"), null).andExpect(status().isOk()).andExpect(jsonPath("$.data.partial").value(true));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).structured(anyString(), prompt.capture(), eq(MeetingSummaryService.SummaryPlan.class));
        assertThat(prompt.getValue().length()).isLessThanOrEqualTo(12_000);
        assertThat(prompt.getValue()).contains("START", "FINISH", "middle of the conversation left out");
    }

    private static ApiException busy() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "The AI service is busy", "AI_RATE_LIMITED");
    }

    private long inbound(String text) {
        return communicationService.recordInbound(new InboundMessage(CommunicationChannel.EMAIL, buyer, "Hello", text,
                "<r" + System.nanoTime() + "@buyer>", List.of(), null)).orElseThrow().getId();
    }

    private String storedSentiment(long message) throws InterruptedException {
        String value = null;
        for (int i = 0; i < 50 && value == null; i++) {
            Thread.sleep(50);
            value = jdbc.queryForObject("SELECT sentiment FROM communication_logs WHERE id = ?", String.class, message);
        }
        return value;
    }

    private void lead(String name) throws Exception {
        send(post("/api/leads"), "{\"leadName\":\"" + name + "\",\"companyName\":\"" + name + " Co\",\"industry\":\"trading\",\"source\":\"referral\"}")
                .andExpect(status().isOk());
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        request.header("Authorization", "Bearer " + adminToken);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request);
    }

    private static long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }
}
