package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.request.AiRequests;
import com.karan.studysessiontracker.dto.response.AiResponses;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.integration.ai.AiProvider;
import com.karan.studysessiontracker.integration.ai.AiProviderException;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.AiTutorService;
import com.karan.studysessiontracker.service.PracticeService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** The AI tutor: chat conversations with streamed replies, and generated practice sets. */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiTutorService tutorService;
    private final PracticeService practiceService;
    private final AiProvider provider;
    private final JsonMapper json;

    public AiController(AiTutorService tutorService, PracticeService practiceService,
                        AiProvider provider, JsonMapper json) {
        this.tutorService = tutorService;
        this.practiceService = practiceService;
        this.provider = provider;
        this.json = json;
    }

    @GetMapping("/status")
    public ResponseEntity<AiResponses.Status> status(@CurrentUser User user) {
        return ResponseEntity.ok(tutorService.status(user));
    }

    @GetMapping("/conversations")
    public ResponseEntity<List<AiResponses.Conversation>> conversations(@CurrentUser User user) {
        return ResponseEntity.ok(tutorService.list(user));
    }

    @PostMapping("/conversations")
    public ResponseEntity<AiResponses.Conversation> createConversation(
            @CurrentUser User user, @Valid @RequestBody AiRequests.NewConversation request) {
        return ResponseEntity.ok(tutorService.create(user, request));
    }

    @GetMapping("/conversations/{id}")
    public ResponseEntity<AiResponses.ConversationDetail> conversation(@CurrentUser User user, @PathVariable Long id) {
        return ResponseEntity.ok(tutorService.get(user, id));
    }

    @DeleteMapping("/conversations/{id}")
    public ResponseEntity<Void> deleteConversation(@CurrentUser User user, @PathVariable Long id) {
        tutorService.delete(user, id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Sends a question and streams the reply as server-sent events:
     * "delta" events carry {"text": "..."} pieces, then one "done" event, or an "error" event with {"message"}.
     * Problems found before the reply starts (not your conversation, daily limit reached) are normal JSON errors.
     */
    @PostMapping("/conversations/{id}/messages")
    public void sendMessage(@CurrentUser User user, @PathVariable Long id,
                            @Valid @RequestBody AiRequests.SendMessage request,
                            HttpServletResponse response) throws IOException {

        AiTutorService.Turn turn = tutorService.prepareTurn(user, id, request.content());

        response.setContentType("text/event-stream");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Cache-Control", "no-cache");
        // Tells nginx-style proxies not to hold the stream back.
        response.setHeader("X-Accel-Buffering", "no");

        PrintWriter writer = response.getWriter();
        StringBuilder reply = new StringBuilder();
        try {
            provider.streamChat(turn.messages(), text -> {
                reply.append(text);
                writeEvent(writer, "delta", Map.of("text", text));
                if (writer.checkError()) {
                    // The browser went away; stop paying for a reply nobody will read.
                    throw new ClientGoneException();
                }
            });
            writeEvent(writer, "done", Map.of());
        } catch (ClientGoneException e) {
            // Nothing to tell anyone; the partial reply is still saved below.
        } catch (AiProviderException e) {
            writeEvent(writer, "error", Map.of("message", e.getMessage()));
        } finally {
            if (!reply.isEmpty()) {
                tutorService.saveReply(turn.conversationId(), reply.toString());
            }
        }
    }

    @GetMapping("/practice")
    public ResponseEntity<List<AiResponses.PracticeSet>> practiceHistory(@CurrentUser User user) {
        return ResponseEntity.ok(practiceService.history(user));
    }

    /** Accuracy per topic over submitted sets, weakest first. */
    @GetMapping("/practice/topics")
    public ResponseEntity<List<AiResponses.TopicResult>> practiceTopics(@CurrentUser User user) {
        return ResponseEntity.ok(practiceService.topicResults(user));
    }

    @PostMapping("/practice")
    public ResponseEntity<AiResponses.PracticeSet> generatePractice(
            @CurrentUser User user, @Valid @RequestBody AiRequests.NewPracticeSet request) {
        return ResponseEntity.ok(practiceService.generate(user, request));
    }

    @GetMapping("/practice/{id}")
    public ResponseEntity<AiResponses.PracticeSet> practiceSet(@CurrentUser User user, @PathVariable Long id) {
        return ResponseEntity.ok(practiceService.get(user, id));
    }

    @PostMapping("/practice/{id}/submit")
    public ResponseEntity<AiResponses.PracticeSet> submitPractice(
            @CurrentUser User user, @PathVariable Long id, @Valid @RequestBody AiRequests.PracticeAnswers request) {
        return ResponseEntity.ok(practiceService.submit(user, id, request.answers(), request.texts()));
    }

    private void writeEvent(PrintWriter writer, String event, Map<String, String> data) {
        writer.write("event: " + event + "\ndata: " + json.writeValueAsString(data) + "\n\n");
        writer.flush();
    }

    private static final class ClientGoneException extends RuntimeException {
    }
}
