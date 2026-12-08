package com.karan.studysessiontracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Serving the packaged web app: page addresses go to index.html, and the API stays protected. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebAppRoutingTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void pageAddresses_areHandedToTheWebApp_withoutALogin() throws Exception {
        for (String page : new String[]{"/login", "/tasks", "/settings", "/admin", "/code/two-sum", "/oauth/callback"}) {
            mockMvc.perform(get(page)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
        mockMvc.perform(get("/index.html")).andExpect(status().isOk());
    }

    @Test
    void theApi_isNeverTreatedAsAPage_andStillNeedsALogin() throws Exception {
        mockMvc.perform(get("/api/subjects")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/no-such-endpoint")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    @Test
    void missingFiles_areNotFound_ratherThanAnsweredWithThePage() throws Exception {
        mockMvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
        mockMvc.perform(get("/favicon.ico")).andExpect(status().isNotFound());
    }
}
