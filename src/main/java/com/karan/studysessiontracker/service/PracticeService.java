package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.request.AiRequests;
import com.karan.studysessiontracker.dto.response.AiResponses;
import com.karan.studysessiontracker.entity.PracticeQuestion;
import com.karan.studysessiontracker.entity.PracticeSet;
import com.karan.studysessiontracker.entity.Subject;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserType;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.FeatureUnavailableException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import com.karan.studysessiontracker.integration.ai.AiProvider;
import com.karan.studysessiontracker.integration.ai.AiProviderException;
import com.karan.studysessiontracker.integration.ai.ChatMessage;
import com.karan.studysessiontracker.repository.PracticeQuestionRepository;
import com.karan.studysessiontracker.repository.PracticeSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Generates multiple-choice practice sets with the AI and marks the user's answers. */
@Service
public class PracticeService {

    static final int OPTIONS_PER_QUESTION = 4;

    private final PracticeSetRepository setRepository;
    private final PracticeQuestionRepository questionRepository;
    private final SubjectService subjectService;
    private final AiTutorService tutorService;
    private final AiProvider provider;
    private final JsonMapper json;

    public PracticeService(PracticeSetRepository setRepository,
                           PracticeQuestionRepository questionRepository,
                           SubjectService subjectService,
                           AiTutorService tutorService,
                           AiProvider provider,
                           JsonMapper json) {
        this.setRepository = setRepository;
        this.questionRepository = questionRepository;
        this.subjectService = subjectService;
        this.tutorService = tutorService;
        this.provider = provider;
        this.json = json;
    }

    @Transactional
    public AiResponses.PracticeSet generate(User user, AiRequests.NewPracticeSet request) {
        tutorService.requireAvailable(user);

        Subject subject = request.subjectId() == null ? null
                : subjectService.getSubjectByIdForUser(request.subjectId(), user);
        String topic = request.topic().trim();

        String reply;
        try {
            reply = provider.completeJson(List.of(
                    ChatMessage.system("You write multiple-choice practice questions for students. "
                            + "Reply with one JSON object and nothing else."),
                    ChatMessage.user(prompt(user, subject, topic, request.difficulty(), request.count()))));
        } catch (AiProviderException e) {
            throw new FeatureUnavailableException(e.getMessage());
        }

        List<PracticeQuestion> questions = parse(reply, request.count());
        if (questions.isEmpty()) {
            throw new FeatureUnavailableException("The AI returned questions in an unexpected format. Please try again");
        }

        PracticeSet set = new PracticeSet();
        set.setUser(user);
        set.setSubject(subject);
        set.setTopic(topic);
        set.setDifficulty(request.difficulty());
        set.setQuestionCount(questions.size());
        set = setRepository.save(set);

        for (PracticeQuestion question : questions) {
            question.setPracticeSet(set);
        }
        return toResponse(set, questionRepository.saveAll(questions));
    }

    @Transactional(readOnly = true)
    public List<AiResponses.PracticeSet> history(User user) {
        return setRepository.findTop30ByUserOrderByCreatedAtDescIdDesc(user).stream()
                .map(set -> toResponse(set, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public AiResponses.PracticeSet get(User user, Long setId) {
        PracticeSet set = getForUser(setId, user);
        return toResponse(set, questionRepository.findByPracticeSetOrderByPositionAsc(set));
    }

    /** Marks the set. A set can be submitted once; after that the answers and explanations are visible. */
    @Transactional
    public AiResponses.PracticeSet submit(User user, Long setId, List<Integer> answers) {
        PracticeSet set = getForUser(setId, user);
        if (set.getCompletedAt() != null) {
            throw new BadRequestException("This practice set has already been submitted");
        }
        List<PracticeQuestion> questions = questionRepository.findByPracticeSetOrderByPositionAsc(set);
        if (answers.size() != questions.size()) {
            throw new BadRequestException("Send one answer per question (" + questions.size() + ")");
        }

        int correct = 0;
        for (int i = 0; i < questions.size(); i++) {
            Integer chosen = answers.get(i);
            if (chosen != null && (chosen < 0 || chosen >= OPTIONS_PER_QUESTION)) {
                throw new BadRequestException("Answer " + (i + 1) + " is not one of the options");
            }
            PracticeQuestion question = questions.get(i);
            question.setChosenIndex(chosen);
            if (chosen != null && chosen == question.getCorrectIndex()) {
                correct++;
            }
        }
        set.setCorrectCount(correct);
        set.setCompletedAt(Instant.now());
        return toResponse(set, questions);
    }

    private static String prompt(User user, Subject subject, String topic, String difficulty, int count) {
        return "Write " + count + " " + difficulty.toLowerCase() + " multiple-choice questions on the topic \""
                + topic + "\"" + (subject == null ? "" : " in the subject \"" + subject.getName() + "\"")
                + " for a student who is " + (user.getUserType() == UserType.DEVELOPER
                        ? "learning software development" : "not a programmer") + ".\n"
                + "Rules: each question tests understanding, not trivia; exactly " + OPTIONS_PER_QUESTION
                + " options; exactly one option is correct; wrong options are plausible; vary which position is"
                + " correct; the explanation says in one to three sentences why the correct option is right.\n"
                + "Use this exact JSON shape:\n"
                + "{\"questions\":[{\"question\":\"...\",\"options\":[\"...\",\"...\",\"...\",\"...\"],"
                + "\"correctIndex\":0,\"explanation\":\"...\"}]}";
    }

    /** Keeps only well-formed questions; a model occasionally returns one that breaks the rules. */
    List<PracticeQuestion> parse(String reply, int wanted) {
        List<PracticeQuestion> questions = new ArrayList<>();
        JsonNode items;
        try {
            // Some models wrap JSON in a ```json fence despite being told not to.
            String cleaned = reply.strip().replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
            items = json.readTree(cleaned).path("questions");
        } catch (JacksonException e) {
            return questions;
        }

        for (JsonNode item : items) {
            JsonNode options = item.path("options");
            int correctIndex = item.path("correctIndex").asInt(-1);
            String text = item.path("question").asString("").strip();

            if (text.isEmpty() || !options.isArray() || options.size() != OPTIONS_PER_QUESTION
                    || correctIndex < 0 || correctIndex >= OPTIONS_PER_QUESTION) {
                continue;
            }
            List<String> choices = new ArrayList<>();
            options.forEach(option -> choices.add(option.asString("")));
            if (choices.stream().anyMatch(String::isBlank)) {
                continue;
            }

            PracticeQuestion question = new PracticeQuestion();
            question.setPosition(questions.size());
            question.setPrompt(text);
            question.setOptions(json.writeValueAsString(choices));
            question.setCorrectIndex(correctIndex);
            question.setExplanation(item.path("explanation").asString("").strip());
            questions.add(question);

            if (questions.size() == wanted) {
                break;
            }
        }
        return questions;
    }

    private PracticeSet getForUser(Long setId, User user) {
        PracticeSet set = setRepository.findById(setId)
                .orElseThrow(() -> new ResourceNotFoundException("Practice set not found"));
        if (!set.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedAccessException("You do not have permission to open this practice set");
        }
        return set;
    }

    private AiResponses.PracticeSet toResponse(PracticeSet set, List<PracticeQuestion> questions) {
        boolean completed = set.getCompletedAt() != null;

        List<AiResponses.Question> items = questions == null ? null : questions.stream()
                .map(q -> new AiResponses.Question(
                        q.getId(),
                        q.getPosition(),
                        q.getPrompt(),
                        optionsOf(q),
                        q.getChosenIndex(),
                        completed ? q.getCorrectIndex() : null,
                        completed ? q.getExplanation() : null))
                .toList();

        return new AiResponses.PracticeSet(set.getId(), set.getTopic(), set.getDifficulty(),
                set.getSubject() == null ? null : set.getSubject().getName(),
                set.getQuestionCount(), set.getCorrectCount(), completed, set.getCreatedAt(), items);
    }

    private List<String> optionsOf(PracticeQuestion question) {
        List<String> options = new ArrayList<>();
        json.readTree(question.getOptions()).forEach(option -> options.add(option.asString("")));
        return options;
    }
}
