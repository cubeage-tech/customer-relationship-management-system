package com.company.crm.customer.service;

import com.company.crm.support.PostgresIntegrationTest;
import com.company.crm.support.TestTenants.TestTenant;
import com.company.crm.user.entity.User;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.company.crm.common.enums.RoleType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** FR-AI-9.2 (duplicate contacts), FR-AI-9.3 (incorrect and incomplete data), FR-AI-9.4 (guided merge), and FR-6.3 / FR-8.5 rules. */
class DataQualityAndMergeIntegrationTest extends PostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private TestTenant tenant;
    private String adminToken;
    private User exec;
    private long tenantId;

    @BeforeEach
    void setUp() {
        tenant = testTenants.tenantWithAllRoles("Quality Co " + System.nanoTime());
        adminToken = tenant.token(ADMIN);
        exec = tenant.user(SALES_EXECUTIVE);
        tenantId = tenant.tenant().getId();
    }

    // ==================== FR-AI-9.2 ====================

    @Test
    void duplicateContactsAreFoundByEmailPhoneAndNameInTheStoredData() throws Exception {
        long acme = customer("Acme Pumps", null, null, exec);
        long other = customer("Zenith Foods", null, null, null);
        long ravi = contact(acme, "Mr. Ravi Patil", "ravi@acme.test", null);
        long ravi2 = contact(acme, "Patil Ravi", null, "9820011111");
        long meena = contact(acme, "Meena Shah", "meena@acme.test", "9820022222");
        long meenaElsewhere = contact(other, "M Shah", "MEENA@acme.test", null);
        contact(other, "Ravi Patil", "ravi@zenith.test", null); // the same name elsewhere is not enough

        String body = body(get("/api/ai/duplicates/contacts"), adminToken);
        assertThat(JsonPath.<List<Integer>>read(body, "$.data[*].first.id")).containsExactly((int) meena, (int) ravi);
        assertThat(JsonPath.<List<Integer>>read(body, "$.data[*].second.id")).containsExactly((int) meenaElsewhere, (int) ravi2);
        assertThat(JsonPath.<List<Boolean>>read(body, "$.data[*].sameCustomer")).containsExactly(false, true);
        assertThat(JsonPath.<List<String>>read(body, "$.data[1].reasons")).containsExactly("Same name", "Both at Acme Pumps");

        // A salesperson sees only pairs at their own customers.
        send(get("/api/ai/duplicates/contacts"), tenant.token(SALES_EXECUTIVE), null).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].first.id").value(ravi));
        send(get("/api/ai/duplicates/contacts"), tenant.token(SERVICE_AGENT), null).andExpect(status().isForbidden());

        send(post("/api/ai/duplicates/contacts/dismiss"), adminToken, pair(ravi2, ravi)).andExpect(status().isOk());
        send(get("/api/ai/duplicates/contacts"), adminToken, null).andExpect(jsonPath("$.data.length()").value(1));
        send(post("/api/ai/duplicates/contacts/dismiss"), testTenants.tenantWithAllRoles("Else " + System.nanoTime()).token(ADMIN), pair(ravi, meena))
                .andExpect(status().isNotFound());

        // On entry: the phone number is checked too - but sharing the number of one's own company is normal.
        long withPhone = customer("Desk Number Ltd", null, "9820033333", null);
        send(post("/api/duplicates/check"), adminToken, "{\"type\":\"contact\",\"phone\":\"+91 98200 22222\",\"customerId\":" + withPhone + "}")
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].matchedOn").value("phone"));
        send(post("/api/duplicates/check"), adminToken, "{\"type\":\"contact\",\"phone\":\"9820033333\",\"customerId\":" + withPhone + "}")
                .andExpect(jsonPath("$.data").isEmpty());
        send(post("/api/duplicates/check"), adminToken, "{\"type\":\"contact\",\"phone\":\"9820033333\",\"customerId\":" + acme + "}")
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    // ==================== FR-AI-9.3 ====================

    @Test
    void wrongAndMissingDataInStoredRecordsIsListed() throws Exception {
        long good = customer("Good Ltd", "buyer@good.co.in", "9820044444", exec);
        jdbc.update("UPDATE customers SET website = 'https://good.co.in/about' WHERE id = ?", good);
        // Written straight to the table, as imported or older data would be.
        long bad = raw("Test 2", "not-an-email", "12345", "no website");
        long empty = raw("Nirmal Traders", null, null, null);
        long contact = contact(good, "Asha Rao", null, null);
        jdbc.update("INSERT INTO leads (tenant_id, lead_name, company_name, industry, source, stage, owner_id, contact_email, created_at, updated_at) "
                + "VALUES (?, 'Kiran Joshi', 'Joshi Steel', 'trading', 'referral', 'new_lead', ?, ?, now(), now())", tenantId, exec.getId(), "kiran@example.com");

        String body = body(get("/api/ai/data-quality"), adminToken);
        assertThat(JsonPath.<Integer>read(body, "$.data.recordsChecked")).isEqualTo(5);
        assertThat(JsonPath.<Integer>read(body, "$.data.recordsWithIssues")).isEqualTo(4);
        assertThat(JsonPath.<List<String>>read(body, "$.data.items[?(@.recordId == " + bad + " && @.recordType == 'customer')].field"))
                .containsExactlyInAnyOrder("name", "email", "phone", "website", "owner");
        assertThat(JsonPath.<List<String>>read(body, "$.data.items[?(@.recordId == " + empty + " && @.recordType == 'customer')].field"))
                .containsExactlyInAnyOrder("contact", "owner");
        assertThat(JsonPath.<List<String>>read(body, "$.data.items[?(@.recordId == " + contact + " && @.recordType == 'contact')].problem"))
                .containsExactly("No email address and no phone number");
        assertThat(JsonPath.<List<String>>read(body, "$.data.items[?(@.recordType == 'lead')].problem"))
                .containsExactly("The email address looks like a placeholder");
        assertThat(JsonPath.<Integer>read(body, "$.data.incorrect")).isEqualTo(5);
        assertThat(JsonPath.<Integer>read(body, "$.data.incomplete")).isEqualTo(4);

        send(get("/api/ai/data-quality").param("kind", "incomplete").param("recordType", "customer"), adminToken, null)
                .andExpect(jsonPath("$.data.items.length()").value(3)).andExpect(jsonPath("$.data.items[*].kind", everyItem(is("incomplete"))));
        // Only records the salesperson can open: their customer's contact and their lead.
        send(get("/api/ai/data-quality"), tenant.token(SALES_EXECUTIVE), null).andExpect(jsonPath("$.data.recordsWithIssues").value(2));
        send(get("/api/ai/data-quality").param("kind", "odd"), adminToken, null).andExpect(status().isBadRequest());
        send(get("/api/ai/data-quality"), tenant.token(FINANCE_APPROVER), null).andExpect(status().isForbidden());
    }

    // ==================== FR-AI-9.4 ====================

    /** A new table that refers to customers must be added to the merge, or its rows would block it. */
    @Test
    void everyTableThatRefersToACustomerIsHandledByTheMerge() {
        List<String> referring = jdbc.queryForList("SELECT DISTINCT conrelid::regclass::text FROM pg_constraint WHERE contype = 'f' "
                + "AND confrelid = 'customers'::regclass", String.class);
        Set<String> handled = new HashSet<>(RecordMergeService.MOVED.keySet());
        handled.addAll(RecordMergeService.SPECIAL);
        assertThat(handled).containsExactlyInAnyOrderElementsOf(referring);
        assertThat(jdbc.queryForList("SELECT DISTINCT conrelid::regclass::text FROM pg_constraint WHERE contype = 'f' "
                + "AND confrelid = 'customer_contacts'::regclass", String.class)).isEmpty();
    }

    @Test
    void twoCustomersBecomeOneWithEverythingThatBelongedToThem() throws Exception {
        long keep = customer("Acme Pumps", "info@acme.test", "9820011111", exec);
        long dup = customer("Acme Pumps Pvt Ltd", "sales@acme.test", "9820099999", null);
        jdbc.update("UPDATE customers SET website = 'acme.test', notes = 'Pays late', marketing_opt_out = true, marketing_opt_out_at = now(), ai_excluded = true, "
                + "whatsapp_opt_in = true, erp_code = 'ERP-7', created_at = '2020-01-01' WHERE id = ?", dup);
        jdbc.update("UPDATE customers SET notes = 'Likes email' WHERE id = ?", keep);
        long deal = jdbc.queryForObject("INSERT INTO opportunities (tenant_id, customer_id, stage, deal_value, owner_id) VALUES (?, ?, 'won', 500, ?) RETURNING id",
                Long.class, tenantId, dup, exec.getId());
        jdbc.update("INSERT INTO quotations (tenant_id, customer_id, quotation_number, status, owner_id) VALUES (?, ?, ?, 'draft', ?)", tenantId, dup, "Q" + System.nanoTime(), exec.getId());
        jdbc.update("INSERT INTO service_tickets (tenant_id, customer_id, subject, priority, status, sla_due_at, created_at) VALUES (?, ?, 'Leak', 'high', 'open', now(), now())", tenantId, dup);
        jdbc.update("INSERT INTO communication_logs (tenant_id, customer_id, channel, direction, status, occurred_at, created_at) VALUES (?, ?, 'email', 'inbound', 'received', now(), now())", tenantId, dup);
        contact(dup, "Meena Shah", "meena@acme.test", null);
        jdbc.update("INSERT INTO leads (tenant_id, lead_name, company_name, industry, source, stage, converted_customer_id, created_at, updated_at) "
                + "VALUES (?, 'Old lead', 'Acme', 'trading', 'referral', 'converted', ?, now(), now())", tenantId, dup);
        // Both got the same campaign: both links must go on working.
        long campaign = jdbc.queryForObject("INSERT INTO campaigns (tenant_id, name, channel, status) VALUES (?, 'Mailer', 'email', 'active') RETURNING id", Long.class, tenantId);
        String keptToken = "k" + System.nanoTime();
        String otherToken = "o" + System.nanoTime();
        recipient(campaign, keep, keptToken, "sent");
        recipient(campaign, dup, otherToken, "queued");
        jdbc.update("INSERT INTO custom_field_values (tenant_id, entity_type, record_id, field_values) VALUES (?, 'customer', ?, '{\"a\":\"kept\"}'), "
                + "(?, 'customer', ?, '{\"a\":\"other\",\"b\":\"only here\"}')", tenantId, keep, tenantId, dup);
        long third = customer("Third Co", null, null, null);
        send(post("/api/ai/duplicates/customers/dismiss"), adminToken, pair(dup, third)).andExpect(status().isOk());

        String url = "/api/ai/duplicates/customers/";
        send(get(url + "merge-preview").param("keepId", "" + keep).param("mergeId", "" + dup), adminToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fields[?(@.field == 'email')].other").value(contains("sales@acme.test")))
                .andExpect(jsonPath("$.data.fields[?(@.field == 'website')].filled").value(contains(true)))
                .andExpect(jsonPath("$.data.moves[?(@.what == 'deals')].count").value(contains(1)))
                .andExpect(jsonPath("$.data.notes", hasItem(startsWith("One of them unsubscribed"))));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers WHERE id IN (?, ?)", Integer.class, keep, dup)).isEqualTo(2); // a preview changes nothing

        String merge = "{\"keepId\":" + keep + ",\"mergeId\":" + dup + ",\"takeFromOther\":[\"email\"]}";
        send(post(url + "merge"), tenant.token(SALES_EXECUTIVE), merge).andExpect(status().isForbidden());
        send(post(url + "merge"), testTenants.tenantWithAllRoles("Else " + System.nanoTime()).token(ADMIN), merge).andExpect(status().isNotFound());
        send(post(url + "merge"), adminToken, merge.replace("\"email\"", "\"password\"")).andExpect(status().isBadRequest());
        send(post(url + "merge"), adminToken, merge).andExpect(status().isOk()).andExpect(jsonPath("$.data.keptId").value(keep));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers WHERE id = ?", Integer.class, dup)).isZero();
        String detail = body(get("/api/customers/" + keep), adminToken);
        assertThat(JsonPath.<String>read(detail, "$.data.companyName")).isEqualTo("Acme Pumps");
        assertThat(JsonPath.<String>read(detail, "$.data.email")).isEqualTo("sales@acme.test");     // chosen
        assertThat(JsonPath.<String>read(detail, "$.data.phone")).contains("9820011111");            // kept
        assertThat(JsonPath.<String>read(detail, "$.data.website")).isEqualTo("acme.test");          // filled
        assertThat(JsonPath.<String>read(detail, "$.data.notes")).contains("Likes email", "Pays late");
        // The address and number that were not chosen still lead to this customer.
        assertThat(JsonPath.<List<String>>read(detail, "$.data.contacts[*].email")).contains("meena@acme.test", "info@acme.test");
        assertThat(JsonPath.<List<String>>read(detail, "$.data.contacts[*].phone").toString()).contains("9820099999");
        assertThat(jdbc.queryForMap("SELECT marketing_opt_out, ai_excluded, whatsapp_opt_in, erp_code, created_at::date::text AS created FROM customers WHERE id = ?", keep))
                .containsEntry("marketing_opt_out", true).containsEntry("ai_excluded", true)
                .containsEntry("whatsapp_opt_in", false) // that consent was for the other number
                .containsEntry("erp_code", "ERP-7").containsEntry("created", "2020-01-01");
        for (String table : List.of("opportunities", "quotations", "service_tickets", "communication_logs")) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE customer_id = ?", Integer.class, keep)).as(table).isOne();
        }
        assertThat(jdbc.queryForObject("SELECT customer_id FROM opportunities WHERE id = ?", Long.class, deal)).isEqualTo(keep);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM leads WHERE converted_customer_id = ?", Integer.class, keep)).isOne();
        assertThat(jdbc.queryForList("SELECT tracking_token || ':' || status || ':' || from_merge FROM campaign_recipients WHERE customer_id = ? ORDER BY id", String.class, keep))
                .containsExactly(keptToken + ":sent:false", otherToken + ":skipped:true"); // not sent a second time
        assertThat(jdbc.queryForObject("SELECT field_values->>'a' || '/' || (field_values->>'b') FROM custom_field_values WHERE entity_type = 'customer' AND record_id = ?",
                String.class, keep)).isEqualTo("kept/only here");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM duplicate_dismissals WHERE first_id = ? AND second_id = ?", Integer.class, Math.min(keep, third), Math.max(keep, third))).isOne();

        // Recorded: in the audit log without names, in the customer's history with them, and encrypted in the table.
        assertThat(jdbc.queryForObject("SELECT details FROM audit_events WHERE action = 'CUSTOMERS_MERGED' AND entity_id = ?", String.class, keep))
                .contains("customer #" + dup + " merged into #" + keep, "taken from it: email", "1 deals").doesNotContain("Acme");
        assertThat(jdbc.queryForObject("SELECT merged_data FROM record_merges WHERE merged_id = ?", String.class, dup)).startsWith("enc:v1:");
        send(get("/api/customers/" + keep + "/history"), adminToken, null)
                .andExpect(jsonPath("$.data[*].title", hasItem("Duplicate customer merged: Acme Pumps Pvt Ltd")));

        // Erasing the customer's data later also clears what the merge kept.
        long request = idOf(send(post("/api/data-requests"), adminToken, "{\"subjectType\":\"customer\",\"subjectId\":" + keep + ",\"requestType\":\"erasure\"}"));
        send(post(url + "merge"), adminToken, "{\"keepId\":" + third + ",\"mergeId\":" + keep + "}").andExpect(status().isConflict());
        send(post("/api/data-requests/" + request + "/erase"), adminToken, "{\"confirm\":\"ERASE\"}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT merged_data FROM record_merges WHERE merged_id = ?", String.class, dup)).isNull();
        send(post(url + "merge"), adminToken, "{\"keepId\":" + third + ",\"mergeId\":" + keep + "}").andExpect(status().isBadRequest());
    }

    @Test
    void twoContactsOfOneCustomerBecomeOne() throws Exception {
        long acme = customer("Acme Pumps", null, null, exec);
        long zen = customer("Zenith", null, null, exec);
        long ravi = contact(acme, "Ravi Patil", "ravi@acme.test", null);
        long ravi2 = contact(acme, "Ravi K Patil", "rk@acme.test", "9820011111");
        long elsewhere = contact(zen, "Ravi Patil", "ravi@acme.test", null);
        String url = "/api/ai/duplicates/contacts/";

        send(get(url + "merge-preview").param("keepId", "" + ravi).param("mergeId", "" + ravi2), adminToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.notes[0]").value(startsWith("The email or phone number that isn't chosen is removed")));
        send(post(url + "merge"), adminToken, "{\"keepId\":" + ravi + ",\"mergeId\":" + elsewhere + "}").andExpect(status().isBadRequest());
        send(post(url + "merge"), adminToken, "{\"keepId\":" + ravi + ",\"mergeId\":" + ravi + "}").andExpect(status().isBadRequest());
        send(post(url + "merge"), adminToken, "{\"keepId\":" + ravi + ",\"mergeId\":" + ravi2 + ",\"takeFromOther\":[\"name\"]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.keptName").value("Ravi K Patil"));

        String detail = body(get("/api/customers/" + acme), adminToken);
        assertThat(JsonPath.<List<String>>read(detail, "$.data.contacts[*].name")).containsExactly("Ravi K Patil");
        assertThat(JsonPath.<String>read(detail, "$.data.contacts[0].email")).isEqualTo("ravi@acme.test");
        assertThat(JsonPath.<String>read(detail, "$.data.contacts[0].phone")).contains("9820011111");
        send(post(url + "merge"), adminToken, "{\"keepId\":" + ravi + ",\"mergeId\":" + ravi2 + "}").andExpect(status().isNotFound());
    }

    // ==================== FR-6.3 ====================

    @Test
    void onlyAnActiveServiceAgentCanBeTheTechnician() throws Exception {
        long customer = customer("Ticket Co", null, null, null);
        long ticket = idOf(send(post("/api/tickets"), adminToken, "{\"customerId\":" + customer + ",\"subject\":\"Leak\",\"description\":\"Leaks\",\"priority\":\"high\"}"));
        User agent = testTenants.createUser(tenant.tenant(), SERVICE_AGENT);
        String url = "/api/tickets/" + ticket + "/assign";

        send(patch(url), adminToken, "{\"technicianId\":" + exec.getId() + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("A ticket can only be assigned to an active service agent"));
        jdbc.update("UPDATE users SET status = 'suspended' WHERE id = ?", agent.getId());
        send(patch(url), adminToken, "{\"technicianId\":" + agent.getId() + "}").andExpect(status().isBadRequest());
        jdbc.update("UPDATE users SET status = 'active' WHERE id = ?", agent.getId());
        send(patch(url), adminToken, "{\"technicianId\":" + agent.getId() + "}").andExpect(status().isOk());
    }

    // ==================== FR-8.5 ====================

    @Test
    void aDealWithACommissionIsNeverDeleted() throws Exception {
        long customer = customer("Commission Co", null, null, null);
        send(post("/api/commission-rules"), adminToken, "{\"name\":\"All\",\"priority\":1,\"ratePercent\":10}").andExpect(status().isOk());
        long deal = idOf(send(post("/api/opportunities"), adminToken, "{\"customerId\":" + customer + ",\"dealValue\":1000,\"ownerId\":" + exec.getId() + "}"));
        send(patch("/api/opportunities/" + deal + "/stage"), adminToken, "{\"stage\":\"won\",\"force\":true,\"overrideReason\":\"Signed\"}").andExpect(status().isOk());
        assertThat(commissions(deal)).isOne();

        send(delete("/api/opportunities/" + deal), adminToken, null).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(startsWith("A won deal can't be deleted")));
        send(patch("/api/opportunities/" + deal + "/stage"), adminToken, "{\"stage\":\"lost\",\"lossReason\":\"Cancelled\"}").andExpect(status().isOk());
        send(delete("/api/opportunities/" + deal), adminToken, null).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(startsWith("This deal has a commission record")));
        assertThat(commissions(deal)).isOne();

        // The database refuses too, whoever asks.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update("DELETE FROM opportunities WHERE id = ?", deal))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);

        long open = idOf(send(post("/api/opportunities"), adminToken, "{\"customerId\":" + customer + ",\"dealValue\":10}"));
        send(delete("/api/opportunities/" + open), adminToken, null).andExpect(status().isOk());
    }

    // ==================== helpers ====================

    private int commissions(long deal) {
        return jdbc.queryForObject("SELECT count(*) FROM commission_entries WHERE opportunity_id = ?", Integer.class, deal);
    }

    private void recipient(long campaign, long customer, String token, String status) {
        jdbc.update("INSERT INTO campaign_recipients (tenant_id, campaign_id, customer_id, status, tracking_token, created_at) VALUES (?, ?, ?, ?, ?, now())",
                tenantId, campaign, customer, status, token);
    }

    private static String pair(long a, long b) {
        return "{\"firstId\":" + a + ",\"secondId\":" + b + "}";
    }

    private long customer(String name, String email, String phone, User owner) throws Exception {
        return idOf(send(post("/api/customers"), adminToken, "{\"companyName\":\"" + name + "\",\"industry\":\"trading\""
                + (email != null ? ",\"email\":\"" + email + "\"" : "") + (phone != null ? ",\"phone\":\"" + phone + "\"" : "")
                + (owner != null ? ",\"ownerId\":" + owner.getId() : "") + "}"));
    }

    private long raw(String name, String email, String phone, String website) {
        return jdbc.queryForObject("INSERT INTO customers (tenant_id, company_name, industry, status, email, phone, website, created_at, updated_at) "
                + "VALUES (?, ?, 'trading', 'active', ?, ?, ?, now(), now()) RETURNING id", Long.class, tenantId, name, email, phone, website);
    }

    private long contact(long customer, String name, String email, String phone) throws Exception {
        send(post("/api/customers/" + customer + "/contacts"), adminToken, "{\"name\":\"" + name + "\"" + (email != null ? ",\"email\":\"" + email + "\"" : "")
                + (phone != null ? ",\"phone\":\"" + phone + "\"" : "") + "}").andExpect(status().isOk());
        return jdbc.queryForObject("SELECT max(id) FROM customer_contacts WHERE customer_id = ?", Long.class, customer);
    }

    private String body(MockHttpServletRequestBuilder request, String token) throws Exception {
        return send(request, token, null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request);
    }

    private static long idOf(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
    }
}
