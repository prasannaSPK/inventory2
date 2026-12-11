package com.flagship.support.ticket;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flagship.support.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class TicketWorkflowIT extends AbstractIntegrationTest {

    final ObjectMapper mapper = new ObjectMapper();
    String agent;
    String customer;

    @BeforeEach
    void setUp() {
        agent = tokenFor("agent@acme.test");
        customer = tokenFor("customer@acme.test");
    }

    @Test
    void searchFilterAndPaginate() throws Exception {
        mvc.perform(get("/api/tickets?size=10&page=0&sort=createdAt,desc").header("Authorization", bearer(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(10))
                .andExpect(jsonPath("$.totalElements", greaterThan(30)))
                .andExpect(jsonPath("$.totalPages", greaterThan(3)));

        mvc.perform(get("/api/tickets?status=OPEN&priority=HIGH&size=100").header("Authorization", bearer(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].status", everyItem(is("OPEN"))))
                .andExpect(jsonPath("$.content[*].priority", everyItem(is("HIGH"))));

        mvc.perform(get("/api/tickets?q=webhook&size=100").header("Authorization", bearer(agent)))
                .andExpect(jsonPath("$.content[*].title", everyItem(containsString("Webhook"))))
                .andExpect(jsonPath("$.totalElements", greaterThan(0)));

        long agentId = userId("agent@acme.test");
        mvc.perform(get("/api/tickets?assigneeId=" + agentId + "&size=100").header("Authorization", bearer(agent)))
                .andExpect(jsonPath("$.content[*].assignee.id", everyItem(is((int) agentId))));

        mvc.perform(get("/api/tickets?assigneeId=-1&size=100").header("Authorization", bearer(agent)))
                .andExpect(jsonPath("$.totalElements", greaterThan(0)));
    }

    @Test
    void statusChangeAndAssignmentAreAudited() throws Exception {
        JsonNode t = create(customer, "Audit me please");
        long id = t.get("id").asLong();

        mvc.perform(put("/api/tickets/" + id + "/status").header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(put("/api/tickets/" + id + "/assignee").header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assigneeId\":" + userId("agent2@acme.test") + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assignee.fullName").value("Jordan Agent"));

        mvc.perform(get("/api/tickets/" + id + "/audit").header("Authorization", bearer(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("TICKET_CREATED"))
                .andExpect(jsonPath("$[1].action").value("STATUS_CHANGED"))
                .andExpect(jsonPath("$[1].oldValue").value("OPEN"))
                .andExpect(jsonPath("$[1].newValue").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[1].actorName").value("Alex Agent"))
                .andExpect(jsonPath("$[*].action", hasItem("ASSIGNEE_CHANGED")));
    }

    @Test
    void staleVersionOnPatchIs409() throws Exception {
        JsonNode t = create(customer, "Optimistic locking");
        long id = t.get("id").asLong();
        long v = t.get("version").asLong();
        mvc.perform(patch("/api/tickets/" + id).header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priority\":\"HIGH\",\"version\":" + v + "}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/tickets/" + id).header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priority\":\"LOW\",\"version\":" + v + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void validationFailuresAre400() throws Exception {
        mvc.perform(post("/api/tickets").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\",\"description\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2));
        mvc.perform(post("/api/tickets").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"x\",\"description\":\"y\",\"priority\":\"SUPER\"}"))
                .andExpect(status().isBadRequest());
        long id = create(customer, "Validation target").get("id").asLong();
        mvc.perform(put("/api/tickets/" + id + "/status").header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"NOT_A_STATUS\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/tickets/" + id + "/status").header("Authorization", bearer(agent))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tickets?status=BOGUS").header("Authorization", bearer(agent)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tickets?sort=passwordHash,asc").header("Authorization", bearer(agent)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SORT"));
        mvc.perform(post("/api/tickets/" + id + "/comments").header("Authorization", bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pageSizeIsCappedAt100() throws Exception {
        mvc.perform(get("/api/tickets?size=5000").header("Authorization", bearer(agent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    private JsonNode create(String token, String title) throws Exception {
        String body = mvc.perform(post("/api/tickets").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + title + "\",\"description\":\"details\",\"priority\":\"MEDIUM\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }
}
