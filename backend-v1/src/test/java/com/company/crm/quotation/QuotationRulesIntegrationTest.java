package com.company.crm.quotation;

import com.company.crm.support.PostgresIntegrationTest;
import com.company.crm.support.TestTenants.TestTenant;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.company.crm.common.enums.RoleType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** FR-4.1, FR-4.3 and FR-4.5: numbering, the lock on answered quotations, and discount approval on every path. */
class QuotationRulesIntegrationTest extends PostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private TestTenant tenant;
    private String admin;
    private String exec;
    private String finance;
    private long customerId;

    @BeforeEach
    void setUp() throws Exception {
        tenant = testTenants.tenantWithAllRoles("Rules Co " + System.nanoTime());
        admin = tenant.token(ADMIN);
        exec = tenant.token(SALES_EXECUTIVE);
        finance = tenant.token(FINANCE_APPROVER);
        customerId = idOf(send(post("/api/customers"), admin, "{\"companyName\":\"Buyer Ltd\",\"industry\":\"trading\",\"email\":\"buyer@rules.test\"}"));
    }

    // ==================== FR-4.3 / FR-4.5 ====================

    @Test
    void aResponseCanOnlyBeRecordedOnASentQuotation() throws Exception {
        long id = create(exec, 0);
        respond(id, "approved").andExpect(status().isConflict());
        respond(id, "draft").andExpect(status().isBadRequest());
        respond(id, "pending").andExpect(status().isBadRequest());

        sendToCustomer(id).andExpect(status().isOk());
        respond(id, "approved").andExpect(status().isOk());
        respond(id, "expired").andExpect(status().isConflict());
        // FR-1.3: an approval may still be withdrawn.
        respond(id, "rejected").andExpect(status().isOk());
    }

    @Test
    void anUnapprovedDiscountCannotBecomeAnApprovedQuotation() throws Exception {
        long id = create(exec, 40);
        sendToCustomer(id).andExpect(status().isBadRequest());
        respond(id, "approved").andExpect(status().isConflict());

        // Even a row that was already sent when the discount came to need approval.
        jdbc.update("UPDATE quotations SET status = 'pending', view_token = ? WHERE id = ?", "token-" + id, id);
        respond(id, "approved").andExpect(status().isConflict());
        send(post("/api/public/quotations/token-" + id + "/respond"), null, "{\"decision\":\"accept\"}").andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT status FROM quotations WHERE id = ?", String.class, id)).isNotEqualTo("approved");
    }

    // ==================== FR-4.1 / FR-4.5 ====================

    @Test
    void anApprovedQuotationCannotBeChangedOrSentAgain() throws Exception {
        long id = create(exec, 0);
        sendToCustomer(id).andExpect(status().isOk());
        respond(id, "approved").andExpect(status().isOk());

        edit(id, 5).andExpect(status().isConflict());
        sendToCustomer(id).andExpect(status().isConflict());
        send(get("/api/quotations/" + id), exec, null)
                .andExpect(jsonPath("$.data.status").value("approved"))
                .andExpect(jsonPath("$.data.grandTotal").value(1000.0));
    }

    @Test
    void editingASentQuotationTakesItBackUntilItIsSentAgain() throws Exception {
        long id = create(exec, 0);
        String body = sendToCustomer(id).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$.data.viewUrl");
        String link = "/api/public/quotations/" + url.substring(url.lastIndexOf('/') + 1);
        send(get(link), null, null).andExpect(jsonPath("$.data.status").value("viewed"));

        edit(id, 40).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("draft"))
                .andExpect(jsonPath("$.data.viewedAt").doesNotExist())
                .andExpect(jsonPath("$.data.discountApprovalStatus").value("pending"));
        // The customer sees neither the unapproved discount nor the outdated offer.
        send(get(link), null, null).andExpect(status().isConflict());
        send(get(link + "/pdf"), null, null).andExpect(status().isConflict());
        send(post(link + "/respond"), null, "{\"decision\":\"accept\"}").andExpect(status().isConflict());

        approveDiscount(id, finance).andExpect(status().isOk());
        sendToCustomer(id).andExpect(status().isOk());
        send(post(link + "/respond"), null, "{\"decision\":\"accept\"}").andExpect(status().isOk());
        send(get("/api/quotations/" + id), exec, null)
                .andExpect(jsonPath("$.data.status").value("approved"))
                .andExpect(jsonPath("$.data.grandTotal").value(600.0));
    }

    @Test
    void aDeclinedQuotationCanBeRevisedWithoutTheOldAnswer() throws Exception {
        long id = create(exec, 0);
        sendToCustomer(id).andExpect(status().isOk());
        String token = jdbc.queryForObject("SELECT view_token FROM quotations WHERE id = ?", String.class, id);
        send(post("/api/public/quotations/" + token + "/respond"), null, "{\"decision\":\"decline\",\"comment\":\"Too expensive\"}").andExpect(status().isOk());

        edit(id, 10).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("draft"))
                .andExpect(jsonPath("$.data.customerRespondedAt").doesNotExist())
                .andExpect(jsonPath("$.data.customerResponseComment").doesNotExist());
        sendToCustomer(id).andExpect(status().isOk());
    }

    // ==================== FR-4.3 ====================

    @Test
    void nobodyApprovesTheDiscountOnTheirOwnQuotation() throws Exception {
        long authored = create(admin, 40);
        approveDiscount(authored, admin).andExpect(status().isForbidden());
        approveDiscount(authored, finance).andExpect(status().isOk());

        // Writing it for someone else doesn't help.
        long forExec = idOf(send(post("/api/quotations"), admin, body(40, ",\"ownerId\":" + tenant.user(SALES_EXECUTIVE).getId())));
        approveDiscount(forExec, admin).andExpect(status().isForbidden());
    }

    @Test
    void theOnlyApproverOfACompanyIsNotLockedOut() throws Exception {
        jdbc.update("UPDATE users SET status = 'deactivated' WHERE id IN (?, ?)",
                tenant.user(SALES_MANAGER).getId(), tenant.user(FINANCE_APPROVER).getId());
        long id = create(admin, 40);
        approveDiscount(id, admin).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT details FROM audit_events WHERE entity_type = 'quotation' AND entity_id = ? AND action = 'DISCOUNT_APPROVED'",
                String.class, id)).contains("no other approver");
    }

    @Test
    void aManagerOnlyApprovesDiscountsOfTheirTeam() throws Exception {
        long team = idOf(send(post("/api/sales-teams"), admin, "{\"name\":\"West\",\"managerId\":" + tenant.user(SALES_MANAGER).getId() + "}"));
        String manager = tenant.token(SALES_MANAGER);
        long id = create(exec, 40);
        approveDiscount(id, manager).andExpect(status().isForbidden());
        send(patch("/api/quotations/" + id + "/discount/reject"), manager, "{\"reason\":\"no\"}").andExpect(status().isForbidden());

        send(put("/api/sales-teams/" + team + "/members"), admin, "{\"userIds\":[" + tenant.user(SALES_EXECUTIVE).getId() + "]}").andExpect(status().isOk());
        approveDiscount(id, manager).andExpect(status().isOk());
    }

    // ==================== FR-4.1 numbering ====================

    @Test
    void quotationsCreatedAtTheSameMomentGetDifferentNumbers() throws Exception {
        int count = 6;
        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return send(post("/api/quotations"), admin, body(0, "")).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(numbers()).containsExactly("QTN-000001", "QTN-000002", "QTN-000003", "QTN-000004", "QTN-000005", "QTN-000006");

        // A gap (a removed quotation) must not lead to a number that is still in use.
        jdbc.update("DELETE FROM quotations WHERE tenant_id = ? AND quotation_number = 'QTN-000002'", tenant.tenant().getId());
        create(admin, 0);
        assertThat(numbers()).hasSize(6).endsWith("QTN-000007");
    }

    // ==================== Helpers ====================

    private List<String> numbers() {
        return jdbc.queryForList("SELECT quotation_number FROM quotations WHERE tenant_id = ? ORDER BY quotation_number", String.class, tenant.tenant().getId());
    }

    private String body(int discount, String extra) {
        return "{\"customerId\":" + customerId + extra + ",\"lineItems\":[{\"productName\":\"Crane\",\"quantity\":1,\"unitPrice\":1000,\"discountPercent\":" + discount + "}]}";
    }

    private long create(String token, int discount) throws Exception {
        return idOf(send(post("/api/quotations"), token, body(discount, "")));
    }

    private ResultActions edit(long id, int discount) throws Exception {
        return send(put("/api/quotations/" + id), exec, body(discount, ""));
    }

    private ResultActions sendToCustomer(long id) throws Exception {
        return send(patch("/api/quotations/" + id + "/send"), exec, null);
    }

    private ResultActions respond(long id, String status) throws Exception {
        return send(patch("/api/quotations/" + id + "/customer-status"), exec, "{\"status\":\"" + status + "\"}");
    }

    private ResultActions approveDiscount(long id, String token) throws Exception {
        return send(patch("/api/quotations/" + id + "/discount/approve"), token, null);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request);
    }

    private long idOf(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }
}
