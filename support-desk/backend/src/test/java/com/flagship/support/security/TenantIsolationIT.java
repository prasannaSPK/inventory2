package com.flagship.support.security;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.flagship.support.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** IDOR / cross-tenant tests: Acme users must never see or touch Globex data. */
class TenantIsolationIT extends AbstractIntegrationTest {

    String acmeAgent;
    String acmeAdmin;
    long globexTicket;

    @BeforeEach
    void setUp() {
        acmeAgent = tokenFor("agent@acme.test");
        acmeAdmin = tokenFor("admin@acme.test");
        globexTicket = ticketIdByTitlePrefix("Globex SSO misconfigured");
    }

    @Test
    void crossTenantReadIs404() throws Exception {
        mvc.perform(get("/api/tickets/" + globexTicket).header("Authorization", bearer(acmeAgent)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void crossTenantUpdatesAre404() throws Exception {
        mvc.perform(put("/api/tickets/" + globexTicket + "/status").header("Authorization", bearer(acmeAgent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/tickets/" + globexTicket).header("Authorization", bearer(acmeAgent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"pwned\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/tickets/" + globexTicket + "/assignee").header("Authorization", bearer(acmeAgent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assigneeId\":" + userId("agent@acme.test") + "}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/tickets/" + globexTicket + "/comments").header("Authorization", bearer(acmeAgent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"hello\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/tickets/" + globexTicket).header("Authorization", bearer(acmeAdmin)))
                .andExpect(status().isNotFound());

        String status = jdbc.queryForObject("select status from tickets where id = ?", String.class, globexTicket);
        org.assertj.core.api.Assertions.assertThat(status).isNotEqualTo("CLOSED");
    }

    @Test
    void crossTenantCommentsAndAuditAre404() throws Exception {
        mvc.perform(get("/api/tickets/" + globexTicket + "/comments").header("Authorization", bearer(acmeAgent)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + globexTicket + "/audit").header("Authorization", bearer(acmeAgent)))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchNeverReturnsOtherTenantsTickets() throws Exception {
        mvc.perform(get("/api/tickets?size=100&q=GLX").header("Authorization", bearer(acmeAdmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/tickets?size=100").header("Authorization", bearer(acmeAdmin)))
                .andExpect(jsonPath("$.content[*].title", everyItem(not(containsString("GLX")))));
    }

    @Test
    void cannotAssignToAgentFromAnotherTenant() throws Exception {
        long acmeTicket = ticketIdByTitlePrefix("Invoice shows wrong amount");
        mvc.perform(put("/api/tickets/" + acmeTicket + "/assignee").header("Authorization", bearer(acmeAgent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assigneeId\":" + userId("agent@globex.test") + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));
    }

    @Test
    @DisplayName("orgId supplied in the request body is ignored; the ticket lands in the caller's org")
    void clientSuppliedOrgIdIsIgnored() throws Exception {
        long globexOrg = jdbc.queryForObject("select id from organizations where slug='globex'", Long.class);
        long acmeOrg = jdbc.queryForObject("select id from organizations where slug='acme'", Long.class);
        String body = "{\"title\":\"Org smuggling attempt\",\"description\":\"x\",\"orgId\":" + globexOrg + "}";
        mvc.perform(post("/api/tickets").header("Authorization", bearer(tokenFor("customer@acme.test")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        Long ticketOrg = jdbc.queryForObject("select org_id from tickets where title='Org smuggling attempt' order by id desc limit 1",
                Long.class);
        org.assertj.core.api.Assertions.assertThat(ticketOrg).isEqualTo(acmeOrg);
    }

    @Test
    void staffDirectoryIsTenantScoped() throws Exception {
        mvc.perform(get("/api/users").header("Authorization", bearer(acmeAdmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", everyItem(containsString("@acme.test"))));
    }
}
