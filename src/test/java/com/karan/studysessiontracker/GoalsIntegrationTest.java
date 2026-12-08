package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Study goals, and the session logging the focus timer relies on. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GoalsIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String username = "goal_user" + COUNTER.incrementAndGet();
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"email\":\"" + username
                                + "@example.com\",\"password\":\"correct-horse-battery\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(response, "$.token");
    }

    @Test
    void goals_canBeSet_showUpWithTheDashboardNumbers_andCanBeCleared() throws Exception {
        mockMvc.perform(get("/api/stats/summary").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.dailyGoalMinutes").doesNotExist());

        setGoals("{\"dailyMinutes\":90,\"weeklyMinutes\":420}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyGoalMinutes").value(90))
                .andExpect(jsonPath("$.weeklyGoalMinutes").value(420));

        // A finished focus block is logged as an ordinary study session for today.
        String subject = mockMvc.perform(post("/api/subjects").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Algorithms\"}"))
                .andReturn().getResponse().getContentAsString();
        int subjectId = JsonPath.read(subject, "$.id");
        mockMvc.perform(post("/api/sessions").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Focus session\",\"durationMinutes\":25,\"sessionDate\":\""
                                + LocalDate.now() + "\",\"subjectId\":" + subjectId + "}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/stats/summary").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.dailyGoalMinutes").value(90))
                .andExpect(jsonPath("$.weeklyGoalMinutes").value(420))
                .andExpect(jsonPath("$.totalMinutes").value(25));

        setGoals("{\"dailyMinutes\":null,\"weeklyMinutes\":300}")
                .andExpect(jsonPath("$.dailyGoalMinutes").doesNotExist())
                .andExpect(jsonPath("$.weeklyGoalMinutes").value(300));
    }

    @Test
    void goals_thatMakeNoSense_areRefused() throws Exception {
        setGoals("{\"dailyMinutes\":2,\"weeklyMinutes\":300}").andExpect(status().isBadRequest());
        setGoals("{\"dailyMinutes\":2000}").andExpect(status().isBadRequest());
        setGoals("{\"dailyMinutes\":120,\"weeklyMinutes\":60}").andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/account/goals").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions setGoals(String body) throws Exception {
        return mockMvc.perform(put("/api/account/goals").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
