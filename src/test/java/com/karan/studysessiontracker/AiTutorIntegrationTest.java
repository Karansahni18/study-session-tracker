package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.integration.ai.AiProvider;
import com.karan.studysessiontracker.integration.ai.AiProviderException;
import com.karan.studysessiontracker.integration.ai.ChatMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The tutor endpoints over HTTP, with the language model replaced by a scripted stand-in. */
@SpringBootTest(properties = "app.ai.daily-message-limit=3")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiTutorIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AiProvider provider;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        when(provider.isConfigured()).thenReturn(true);
        when(provider.modelName()).thenReturn("test-model");
        replyWith("Binary search ", "halves the range.");
        token = signUp("ai_user" + COUNTER.incrementAndGet());
    }

    @Test
    void askingAQuestion_streamsTheReply_andStoresBothSides() throws Exception {
        long conversationId = newConversation(token, "{\"topic\":\"Binary search\"}");

        mockMvc.perform(auth(post("/api/ai/conversations/" + conversationId + "/messages"), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"How does binary search work?\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/event-stream"))
                .andExpect(content().string(containsString("event: delta\ndata: {\"text\":\"Binary search \"}")))
                .andExpect(content().string(containsString("data: {\"text\":\"halves the range.\"}")))
                .andExpect(content().string(containsString("event: done")));

        mockMvc.perform(auth(get("/api/ai/conversations/" + conversationId), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversation.title").value("How does binary search work?"))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[1].role").value("assistant"))
                .andExpect(jsonPath("$.messages[1].content").value("Binary search halves the range."));

        // The model is told the topic, and sees the question as a user message, never as instructions.
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> sent = ArgumentCaptor.forClass(List.class);
        verify(provider).streamChat(sent.capture(), any());
        assertEquals("system", sent.getValue().get(0).role());
        assertTrue(sent.getValue().get(0).content().contains("Topic: Binary search"));
        assertEquals(ChatMessage.user("How does binary search work?"), sent.getValue().get(1));

        mockMvc.perform(auth(get("/api/ai/status"), token))
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.usedToday").value(1))
                .andExpect(jsonPath("$.dailyLimit").value(3));
    }

    @Test
    void aFailureHalfwayThrough_isReportedInTheStream_andThePartialReplyIsKept() throws Exception {
        doAnswer(invocation -> {
            Consumer<String> onText = invocation.getArgument(1);
            onText.accept("First part");
            throw new AiProviderException("The AI service is at its rate limit right now");
        }).when(provider).streamChat(anyList(), any());

        long conversationId = newConversation(token, "{}");

        mockMvc.perform(auth(post("/api/ai/conversations/" + conversationId + "/messages"), token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Explain recursion\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("event: error")))
                .andExpect(content().string(containsString("rate limit")));

        mockMvc.perform(auth(get("/api/ai/conversations/" + conversationId), token))
                .andExpect(jsonPath("$.messages[1].content").value("First part"));
    }

    @Test
    void dailyAllowance_isEnforced_andSharedByChatAndPractice() throws Exception {
        long conversationId = newConversation(token, "{}");
        for (int i = 0; i < 3; i++) {
            ask(token, conversationId).andExpect(status().isOk());
        }

        ask(token, conversationId).andExpect(status().isTooManyRequests());
        mockMvc.perform(auth(post("/api/ai/practice"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Graphs\",\"difficulty\":\"EASY\",\"count\":3}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void conversations_arePrivateToTheirOwner() throws Exception {
        long conversationId = newConversation(token, "{}");
        String stranger = signUp("ai_stranger" + COUNTER.incrementAndGet());

        mockMvc.perform(auth(get("/api/ai/conversations/" + conversationId), stranger)).andExpect(status().isForbidden());
        ask(stranger, conversationId).andExpect(status().isForbidden());
        mockMvc.perform(auth(get("/api/ai/conversations"), stranger)).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/ai/conversations")).andExpect(status().isUnauthorized());
    }

    @Test
    void withoutAnAiKey_theTutorSaysSoInsteadOfFailing() throws Exception {
        when(provider.isConfigured()).thenReturn(false);
        long conversationId = newConversation(token, "{}");

        mockMvc.perform(auth(get("/api/ai/status"), token)).andExpect(jsonPath("$.configured").value(false));
        ask(token, conversationId)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("not configured")));
    }

    @Test
    void practiceSet_hidesAnswersUntilSubmitted_thenMarksThem() throws Exception {
        when(provider.completeJson(anyList())).thenReturn("""
                ```json
                {"questions":[
                  {"question":"Q1","options":["a","b","c","d"],"correctIndex":2,"explanation":"Because c."},
                  {"question":"Broken: only two options","options":["a","b"],"correctIndex":0,"explanation":"x"},
                  {"question":"Q2","options":["a","b","c","d"],"correctIndex":0,"explanation":"Because a."},
                  {"question":"Broken: index out of range","options":["a","b","c","d"],"correctIndex":9,"explanation":"x"},
                  {"question":"Q3","options":["a","b","c","d"],"correctIndex":3,"explanation":"Because d."}
                ]}
                ```""");

        String created = mockMvc.perform(auth(post("/api/ai/practice"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Sorting\",\"difficulty\":\"MEDIUM\",\"count\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionCount").value(3))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.questions[0].prompt").value("Q1"))
                .andExpect(jsonPath("$.questions[0].options.length()").value(4))
                .andExpect(jsonPath("$.questions[0].correctIndex").doesNotExist())
                .andExpect(jsonPath("$.questions[0].explanation").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        int setId = JsonPath.read(created, "$.id");

        mockMvc.perform(auth(post("/api/ai/practice/" + setId + "/submit"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[2,1,null]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.correctCount").value(1))
                .andExpect(jsonPath("$.questions[0].correctIndex").value(2))
                .andExpect(jsonPath("$.questions[1].chosenIndex").value(1))
                .andExpect(jsonPath("$.questions[1].explanation").value("Because a."));

        mockMvc.perform(auth(post("/api/ai/practice/" + setId + "/submit"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[0,0,0]}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(auth(get("/api/ai/practice"), token))
                .andExpect(jsonPath("$[0].topic").value("Sorting"))
                .andExpect(jsonPath("$[0].correctCount").value(1));
    }

    @Test
    void practiceSet_withAnUnusableReply_isAClearError() throws Exception {
        when(provider.completeJson(anyList())).thenReturn("Sorry, I cannot do that.");

        mockMvc.perform(auth(post("/api/ai/practice"), token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Sorting\",\"difficulty\":\"HARD\",\"count\":5}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(containsString("unexpected format")));
    }

    private void replyWith(String... pieces) {
        doAnswer(invocation -> {
            Consumer<String> onText = invocation.getArgument(1);
            for (String piece : pieces) {
                onText.accept(piece);
            }
            return null;
        }).when(provider).streamChat(anyList(), any());
    }

    private org.springframework.test.web.servlet.ResultActions ask(String bearer, long conversationId) throws Exception {
        return mockMvc.perform(auth(post("/api/ai/conversations/" + conversationId + "/messages"), bearer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"A question\"}"));
    }

    private long newConversation(String bearer, String body) throws Exception {
        String response = mockMvc.perform(auth(post("/api/ai/conversations"), bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New chat"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String signUp(String username) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"email\":\"" + username
                                + "@example.com\",\"password\":\"correct-horse-battery\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String bearer) {
        return request.header("Authorization", "Bearer " + bearer);
    }
}
