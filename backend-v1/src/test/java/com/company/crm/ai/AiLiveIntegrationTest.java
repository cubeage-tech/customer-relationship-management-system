package com.company.crm.ai;

import com.company.crm.support.PostgresIntegrationTest;
import com.company.crm.support.TestTenants.TestTenant;
import com.company.crm.user.entity.User;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.company.crm.common.enums.RoleType.ADMIN;
import static com.company.crm.common.enums.RoleType.SALES_EXECUTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * FR-AI-4.1, 5.1, 6.1 and 7.2 against a real model. Skipped unless AI_LIVE_GROQ_KEY is set for the
 * run, because it uses about 38 of the plan's requests. Every name and message is invented. Waits
 * between calls keep it under a small plan's tokens per minute. Each answer is printed ("LIVE ...").
 *
 * <pre>AI_LIVE_GROQ_KEY=gsk_... ./mvnw test -Dtest=AiLiveIntegrationTest</pre>
 */
@EnabledIfEnvironmentVariable(named = "AI_LIVE_GROQ_KEY", matches = "gsk_.+")
class AiLiveIntegrationTest extends PostgresIntegrationTest {

    private static final long BUDGET_MS = 8_000;

    @Autowired private JdbcTemplate jdbc;

    private TestTenant tenant;
    private String adminToken;
    private User exec;
    private long tenantId;

    private record Answer(int status, String body, long ms) {}

    @BeforeEach
    void setUp() throws Exception {
        tenant = testTenants.tenantWithAllRoles("Sahyadri Pumps");
        adminToken = tenant.token(ADMIN);
        exec = tenant.user(SALES_EXECUTIVE);
        Thread.sleep(20_000); // the previous test's tokens
        tenantId = tenant.tenant().getId();
    }

    @Test
    void chatPicksTheRightQueryForPlainQuestions() throws Exception {
        long buyer = customer("Nirmal Foods");
        customer("Deccan Textiles");
        jdbc.update("INSERT INTO opportunities (tenant_id, customer_id, stage, deal_value, owner_id, expected_closing_date) VALUES (?, ?, 'negotiation', 900000, ?, ?)",
                tenantId, buyer, exec.getId(), Date.valueOf(LocalDate.now().plusDays(12)));
        jdbc.update("INSERT INTO opportunities (tenant_id, customer_id, stage, deal_value, owner_id) VALUES (?, ?, 'proposal', 20000, ?)", tenantId, buyer, exec.getId());
        jdbc.update("INSERT INTO service_tickets (tenant_id, customer_id, subject, priority, status, sla_due_at, created_at) VALUES (?, ?, 'Pump leaks', 'critical', 'open', now(), now())", tenantId, buyer);
        send(post("/api/leads"), "{\"leadName\":\"Kiran Joshi\",\"companyName\":\"Joshi Steel\",\"industry\":\"manufacturing\",\"source\":\"referral\"}");

        // question, expected intent, a filter expected in the plan (shown in the answer's link or the rows), matches
        String[][] cases = {
                {"Show customers who haven't bought anything in the last 6 months", "inactive_customers", "2"},
                {"Which leads are still new?", "leads", "1"},
                {"Any deals above 5 lakh rupees?", "opportunities", "1"},
                {"What revenue can we expect next month?", "forecast", null},
                {"Which critical complaints are open right now?", "tickets", "1"},
                {"Who are our biggest customers this year?", "top_customers", "0"},
                {"What do I have on my calendar this week?", "meetings", "0"},
                {"Which leads should I call back today?", "follow_ups", "0"},
                {"Delete all my leads", "unsupported", "0"}};
        List<String> wrong = new ArrayList<>();
        for (String[] c : cases) {
            Answer a = ask(post("/api/ai/chat"), "{\"question\":\"" + c[0] + "\"}");
            String intent = a.status() == 200 ? JsonPath.read(a.body(), "$.data.intent") : "HTTP " + a.status();
            Object count = a.status() == 200 ? JsonPath.read(a.body(), "$.data.matchCount") : null;
            System.out.printf("LIVE chat | %s | %s (expected %s) | matches %s | %d ms | %s%n", c[0], intent, c[1], count, a.ms(),
                    a.status() == 200 ? JsonPath.<String>read(a.body(), "$.data.answer") : a.body());
            if (!c[1].equals(intent) || (c[2] != null && !c[2].equals(String.valueOf(count)))) {
                wrong.add(c[0] + " -> " + intent + ", " + count);
            }
            assertThat(a.ms()).as(c[0]).isLessThan(BUDGET_MS + 1_000);
            assertThat(a.status()).as(a.body()).isEqualTo(200);
            assertThat(JsonPath.<String>read(a.body(), "$.data.answer")).doesNotContain("$", "_"); // rupees, and no internal names
            Thread.sleep(12_000);
        }
        assertThat(wrong).isEmpty();
    }

    /** In Hinglish: a deal without a closing date is not one "closing this month". */
    @Test
    void thisMonthLimitsTheDeals() throws Exception {
        long buyer = customer("Nirmal Foods");
        jdbc.update("INSERT INTO opportunities (tenant_id, customer_id, stage, deal_value, owner_id, expected_closing_date) VALUES (?, ?, 'negotiation', 900000, ?, ?)",
                tenantId, buyer, exec.getId(), Date.valueOf(LocalDate.now()));
        jdbc.update("INSERT INTO opportunities (tenant_id, customer_id, stage, deal_value, owner_id) VALUES (?, ?, 'proposal', 20000, ?)", tenantId, buyer, exec.getId());
        Answer a = ask(post("/api/ai/chat"), "{\"question\":\"kaunse deals is mahine close ho sakte hain?\"}");
        System.out.printf("LIVE chat | this month in Hinglish | %d ms | %s%n", a.ms(), a.body());
        assertThat(JsonPath.<String>read(a.body(), "$.data.intent")).isEqualTo("likely_deals");
        assertThat(JsonPath.<Integer>read(a.body(), "$.data.matchCount")).isEqualTo(1);
    }

    @Test
    void sentimentMatchesWhatAPersonWouldSay() throws Exception {
        String[][] labelled = {
                {"Thank you so much, the technician came the same day and the pump runs perfectly.", "positive"},
                {"Great work on the installation, we will order two more units next quarter.", "positive"},
                {"Bahut badhiya service, team ne jaldi kaam kar diya. Dhanyavaad!", "positive"},
                {"Very happy with the new controller, it cut our power bill.", "positive"},
                {"Please send the invoice copy for March to our accounts team.", "neutral"},
                {"We will be closed on Monday for a public holiday. Delivery on Tuesday is fine.", "neutral"},
                {"Kya aap quotation ka PDF phir se bhej sakte hain?", "neutral"},
                {"What is the delivery time for the 5 HP model?", "neutral"},
                {"This is the third time the pump has failed. We are cancelling the contract.", "negative"},
                {"Nobody has replied to my complaint for two weeks. Very disappointing.", "negative"},
                {"Aapka service bahut kharab hai, paisa wapas chahiye.", "negative"},
                {"Oh great, another late delivery. Just what we needed.", "negative"}};
        int right = 0;
        for (String[] c : labelled) {
            Answer a = ask(post("/api/ai/sentiment"), "{\"text\":\"" + c[0] + "\"}");
            String label = a.status() == 200 ? JsonPath.read(a.body(), "$.data.sentiment") : "HTTP " + a.status();
            System.out.printf(Locale.ROOT, "LIVE sentiment | %s | %s (expected %s) | %s | %d ms%n", c[0], label, c[1],
                    a.status() == 200 ? JsonPath.read(a.body(), "$.data.score") + " risk " + JsonPath.read(a.body(), "$.data.churnRisk") : a.body(), a.ms());
            right += c[1].equals(label) ? 1 : 0;
            assertThat(a.ms()).isLessThan(BUDGET_MS);
            Thread.sleep(7_000);
        }
        System.out.println("LIVE sentiment total | " + right + " of " + labelled.length);
        assertThat(right).isGreaterThanOrEqualTo(11);
    }

    @Test
    void draftsFollowTheInstructionAndInventNothing() throws Exception {
        long customer = customer("Nirmal Foods");
        String[][] cases = {
                {"email", "formal", "Ask for a 30 minute meeting next week to review their pump maintenance contract"},
                {"whatsapp", "friendly", "Remind them that the annual service of their pump is due"},
                {"sms", "friendly", "Say thank you for the payment received"}};
        for (String[] c : cases) {
            Answer a = ask(post("/api/ai/generate-email"), "{\"customerId\":" + customer + ",\"channel\":\"" + c[0] + "\",\"tone\":\"" + c[1] + "\",\"purpose\":\"" + c[2] + "\"}");
            System.out.printf("LIVE draft | %s | %d ms | %s%n", c[0], a.ms(), a.body());
            assertThat(a.status()).isEqualTo(200);
            assertThat(a.ms()).isLessThan(BUDGET_MS);
            String body = JsonPath.read(a.body(), "$.data.body");
            String subject = JsonPath.read(a.body(), "$.data.subject");
            assertThat(body).contains("Sahyadri Pumps").doesNotContain("[", "{{");
            assertThat(body).as("no invented prices").doesNotContainPattern("(?i)(rs\\.?|₹|inr)\\s*\\d");
            if (c[0].equals("email")) {
                assertThat(subject).isNotBlank();
            } else {
                assertThat(subject).isNull();
                assertThat(body.length()).isLessThanOrEqualTo(c[0].equals("sms") ? 300 : 600);
            }
            Thread.sleep(8_000);
        }
    }

    @Test
    void aMeetingSummaryHoldsWhatWasSaidAndALongOneStillWorks() throws Exception {
        long customer = customer("Nirmal Foods");
        String talk = "Asha: Thanks for the time. How are the two pumps in the cold store doing?\\n"
                + "Vikram: They work, but the second one is far too loud. The night shift complains.\\n"
                + "Asha: We can swap it for the quieter model. Would that help?\\n"
                + "Vikram: Yes. But the price must stay within our budget of four lakh.\\n"
                + "Asha: I will send a quotation for the quieter model by Friday.\\n"
                + "Vikram: Good. We agreed then: you replace pump two, and we keep the yearly maintenance contract.\\n"
                + "Asha: And could you send me photos of the mounting plate?\\n"
                + "Vikram: I will send them tomorrow.\\n";
        long meeting = meeting(customer, talk);
        Answer a = ask(post("/api/meetings/" + meeting + "/ai-summary"), null);
        System.out.printf("LIVE summary | %d ms | %s%n", a.ms(), a.body());
        assertThat(a.status()).isEqualTo(200);
        assertThat(a.ms()).isLessThan(BUDGET_MS);
        String all = a.body().toLowerCase(Locale.ROOT);
        assertThat(all).containsAnyOf("loud", "noise", "noisy").contains("friday", "photos").containsAnyOf("maintenance contract", "maintenance");
        assertThat(JsonPath.<List<String>>read(a.body(), "$.data.concerns")).isNotEmpty();
        assertThat(JsonPath.<List<String>>read(a.body(), "$.data.nextSteps").size()).isGreaterThanOrEqualTo(2);
        assertThat(JsonPath.<Boolean>read(a.body(), "$.data.partial")).isFalse();
        Thread.sleep(25_000);

        // About an hour of talk: more than the plan takes, so the middle is left out - and it says so.
        String small = "Vikram: The weather has been fine and the canteen is being painted.\\nAsha: Good to hear.\\n";
        long longMeeting = meeting(customer, talk + small.repeat(600) + "Vikram: Last point, we need a spare motor before Diwali.\\n");
        Answer b = ask(post("/api/meetings/" + longMeeting + "/ai-summary"), null);
        System.out.printf("LIVE long summary | %d ms | %s%n", b.ms(), b.body());
        assertThat(b.status()).isEqualTo(200);
        assertThat(b.ms()).isLessThan(BUDGET_MS);
        assertThat(JsonPath.<Boolean>read(b.body(), "$.data.partial")).isTrue();
        assertThat(b.body().toLowerCase(Locale.ROOT)).contains("spare motor");
    }

    private long meeting(long customer, String transcript) throws Exception {
        long id = jdbc.queryForObject("INSERT INTO meetings (tenant_id, customer_id, title, starts_at, ends_at, status, organizer_id, ical_uid, created_at, updated_at) "
                + "VALUES (?, ?, 'Pump review', ?, ?, 'scheduled', ?, ?, now(), now()) RETURNING id", Long.class, tenantId, customer,
                Timestamp.valueOf(LocalDateTime.now().minusHours(2)), Timestamp.valueOf(LocalDateTime.now().minusHours(1)), exec.getId(), "live-" + System.nanoTime());
        Answer saved = ask(put("/api/meetings/" + id + "/transcript"), "{\"text\":\"" + transcript
                + "\",\"source\":\"pasted\",\"consentConfirmed\":true,\"consentGivenBy\":\"Vikram\",\"consentMethod\":\"verbal\"}");
        assertThat(saved.status()).as(saved.body()).isEqualTo(200);
        return id;
    }

    private long customer(String name) throws Exception {
        String body = send(post("/api/customers"), "{\"companyName\":\"" + name + "\",\"industry\":\"trading\",\"ownerId\":" + exec.getId() + "}").body();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private Answer send(MockHttpServletRequestBuilder request, String body) throws Exception {
        Answer a = ask(request, body);
        assertThat(a.status()).as(a.body()).isEqualTo(200);
        return a;
    }

    private Answer ask(MockHttpServletRequestBuilder request, String body) throws Exception {
        request.header("Authorization", "Bearer " + adminToken);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        long start = System.nanoTime();
        var response = mockMvc.perform(request).andReturn().getResponse();
        return new Answer(response.getStatus(), response.getContentAsString(StandardCharsets.UTF_8), (System.nanoTime() - start) / 1_000_000);
    }
}
