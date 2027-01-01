package com.company.crm.lead;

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

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static com.company.crm.common.enums.RoleType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** FR-2.6: converting a lead keeps its history and value, and follows the rules for adding a customer. */
class LeadConversionIntegrationTest extends PostgresIntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private TestTenant tenant;
    private String admin;

    @BeforeEach
    void setUp() {
        tenant = testTenants.tenantWithAllRoles("Convert Co " + System.nanoTime());
        admin = tenant.token(ADMIN);
    }

    @Test
    void historyAndBudgetMoveToTheCustomer() throws Exception {
        long lead = lead("Orion Metals", ",\"budget\":250000");
        send(post("/api/communications/calls"), admin, "{\"leadId\":" + lead + ",\"direction\":\"outbound\",\"outcome\":\"connected\",\"notes\":\"Before conversion\"}")
                .andExpect(status().isOk());
        LocalDateTime start = LocalDateTime.now().plusDays(1).truncatedTo(ChronoUnit.SECONDS);
        send(post("/api/meetings"), admin, "{\"leadId\":" + lead + ",\"title\":\"Site visit\",\"startsAt\":\""
                + start + "\",\"endsAt\":\"" + start.plusMinutes(30) + "\"}").andExpect(status().isOk());

        long customer = convert(lead, "");
        send(post("/api/communications/calls"), admin, "{\"customerId\":" + customer + ",\"direction\":\"outbound\",\"outcome\":\"connected\",\"notes\":\"After conversion\"}")
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT deal_value FROM opportunities WHERE customer_id = ?", java.math.BigDecimal.class, customer))
                .isEqualByComparingTo("250000");
        send(get("/api/communications").param("customerId", String.valueOf(customer)), admin, null)
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[*].body").value(hasItems("Before conversion", "After conversion")));
        send(get("/api/meetings").param("customerId", String.valueOf(customer)), admin, null)
                .andExpect(jsonPath("$.data[*].title").value(contains("Site visit")));
        send(get("/api/customers/" + customer + "/history"), admin, null)
                .andExpect(jsonPath("$.data[?(@.type == 'message')]", hasSize(2)))
                .andExpect(jsonPath("$.data[?(@.type == 'meeting')].detail").value(contains("Site visit")));
        // Other customers are unaffected.
        long other = idOf(send(post("/api/customers"), admin, "{\"companyName\":\"Unrelated Foods\",\"industry\":\"trading\"}"));
        send(get("/api/communications").param("customerId", String.valueOf(other)), admin, null).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void aPossibleDuplicateHasToBeConfirmed() throws Exception {
        send(post("/api/customers"), admin, "{\"companyName\":\"Orion Metals Pvt Ltd\",\"industry\":\"trading\"}").andExpect(status().isOk());
        long lead = lead("ORION METALS", "");
        stage(lead, "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_CUSTOMER"))
                .andExpect(jsonPath("$.message").value(containsString("Orion Metals Pvt Ltd")));
        send(get("/api/leads/" + lead), admin, null).andExpect(jsonPath("$.data.stage").value("new_lead"));

        convert(lead, ",\"confirmDuplicate\":true");
    }

    @Test
    void conversionRespectsThePlansCustomerLimit() throws Exception {
        long first = lead("First Forge", "");
        long second = lead("Second Textiles", "");
        Integer limit = jdbc.queryForObject("SELECT p.max_customers FROM plans p JOIN subscriptions s ON s.plan_id = p.id WHERE s.tenant_id = ?", Integer.class, tenant.tenant().getId());
        jdbc.update("INSERT INTO customers (tenant_id, company_name, industry, status) SELECT ?, 'Filler ' || g, 'trading', 'active' FROM generate_series(1, ?) g",
                tenant.tenant().getId(), limit - 1);
        convert(first, ",\"confirmDuplicate\":true");
        stage(second, ",\"confirmDuplicate\":true").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(containsString("customers")));
        send(get("/api/leads/" + second), admin, null)
                .andExpect(jsonPath("$.data.stage").value("new_lead"))
                .andExpect(jsonPath("$.data.convertedCustomerId").doesNotExist());
    }

    private long lead(String company, String extra) throws Exception {
        return idOf(send(post("/api/leads"), admin, "{\"leadName\":\"Asha\",\"companyName\":\"" + company
                + "\",\"industry\":\"trading\",\"source\":\"website\"" + extra + "}"));
    }

    private ResultActions stage(long lead, String extra) throws Exception {
        return send(patch("/api/leads/" + lead + "/stage"), admin, "{\"stage\":\"converted\",\"force\":true" + extra + "}");
    }

    private long convert(long lead, String extra) throws Exception {
        String body = stage(lead, extra).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.convertedCustomerId")).longValue();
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
