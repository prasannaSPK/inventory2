package com.flagship.support.security;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flagship.support.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Privilege-escalation tests for CUSTOMER and AGENT roles. */
class RoleBasedAccessIT extends AbstractIntegrationTest {

    String customer;   // customer@acme.test (requester of even-numbered ACME tickets)
    String customer2;  // customer2@acme.test
    String agent;
    String admin;
    long ownTicket;
    long othersTicket;

    @BeforeEach
    void setUp() {
        customer = tokenFor("customer@acme.test");
        customer2 = tokenFor("customer2@acme.test");
        agent = tokenFor("agent@acme.test");
        admin = tokenFor("admin@acme.test");
        ownTicket = jdbc.queryForObject("select t.id from tickets t join users u on u.id = t.requester_id "
                + "where u.email = 'customer@acme.test' order by t.id limit 1", Long.class);
        othersTicket = jdbc.queryForObject("select t.id from tickets t join users u on u.id = t.requester_id "
                + "where u.email = 'customer2@acme.test' order by t.id limit 1", Long.class);
    }

    @Test
    void customerCannotAssignOrChangeStatusEvenOnOwnTicket() throws Exception {
        mvc.perform(put("/api/tickets/" + ownTicket + "/assignee").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assigneeId\":" + userId("agent@acme.test") + "}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(put("/api/tickets/" + ownTicket + "/status").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/tickets/" + ownTicket).header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priority\":\"URGENT\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotViewOrCommentOnAnotherCustomersTicket() throws Exception {
        mvc.perform(get("/api/tickets/" + othersTicket).header("Authorization", bearer(customer)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets/" + othersTicket + "/comments").header("Authorization", bearer(customer)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/tickets/" + othersTicket + "/comments").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"peek\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void customerListOnlyContainsOwnTickets() throws Exception {
        long me = userId("customer@acme.test");
        mvc.perform(get("/api/tickets?size=100").header("Authorization", bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].requester.id", everyItem(is((int) me))));
    }

    @Test
    void customerCannotSeeInternalNotesOrAddThemOrReadAudit() throws Exception {
        mvc.perform(get("/api/tickets/" + ownTicket + "/comments").header("Authorization", bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].internal", everyItem(is(false))));
        mvc.perform(post("/api/tickets/" + ownTicket + "/comments").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"sneaky\",\"internal\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/tickets/" + ownTicket + "/audit").header("Authorization", bearer(customer)))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCanCommentOnOwnTicket() throws Exception {
        mvc.perform(post("/api/tickets/" + ownTicket + "/comments").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Still broken for me\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void customerCannotUseStaffDirectoryOrAdminEndpoints() throws Exception {
        mvc.perform(get("/api/users").header("Authorization", bearer(customer))).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"x@acme.test\",\"password\":\"Password123!\",\"fullName\":\"X\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void agentCannotPerformAdminActions() throws Exception {
        mvc.perform(delete("/api/tickets/" + ownTicket).header("Authorization", bearer(agent)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"evil@acme.test\",\"password\":\"Password123!\",\"fullName\":\"Evil\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        org.assertj.core.api.Assertions.assertThat(
                jdbc.queryForObject("select count(*) from tickets where id = ?", Long.class, ownTicket)).isEqualTo(1L);
    }

    @Test
    void adminCanDeleteAndAuditSurvives() throws Exception {
        String created = mvc.perform(post("/api/tickets").header("Authorization", bearer(customer2))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"To be deleted\",\"description\":\"tmp\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = new ObjectMapper().readTree(created).get("id").asLong();

        mvc.perform(delete("/api/tickets/" + id).header("Authorization", bearer(admin))).andExpect(status().isNoContent());
        mvc.perform(get("/api/tickets/" + id).header("Authorization", bearer(admin))).andExpect(status().isNotFound());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "select count(*) from audit_events where ticket_id = ? and action = 'TICKET_DELETED'", Long.class, id))
                .isEqualTo(1L);
    }

    @Test
    void adminCreatesUsersOnlyInOwnOrg() throws Exception {
        mvc.perform(post("/api/admin/users").header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new.agent@acme.test\",\"password\":\"Password123!\",\"fullName\":\"New Agent\",\"role\":\"AGENT\",\"orgId\":2}"))
                .andExpect(status().isCreated());
        String slug = jdbc.queryForObject("select o.slug from users u join organizations o on o.id = u.org_id "
                + "where u.email = 'new.agent@acme.test'", String.class);
        org.assertj.core.api.Assertions.assertThat(slug).isEqualTo("acme");
    }
}
