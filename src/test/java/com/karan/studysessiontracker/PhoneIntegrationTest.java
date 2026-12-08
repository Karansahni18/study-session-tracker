package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.RefreshCookies;
import com.karan.studysessiontracker.service.notification.ReminderMessage;
import com.karan.studysessiontracker.service.notification.SmsChannel;
import com.karan.studysessiontracker.service.notification.WhatsAppChannel;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Phone verification, sign-in by texted code and the SMS/WhatsApp channels, with a local server standing in for Twilio. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhoneIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();
    /** Every message "sent": the form fields Twilio would have received. */
    private static final List<Map<String, String>> MESSAGES = new CopyOnWriteArrayList<>();
    private static final HttpServer TWILIO = startFakeTwilio();

    private static HttpServer startFakeTwilio() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/2010-04-01/Accounts/ACtest/Messages.json", exchange -> {
                String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                MESSAGES.add(Arrays.stream(form.split("&")).map(pair -> pair.split("=", 2))
                        .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8))));
                byte[] bytes = "{\"sid\":\"SM123\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(201, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void twilioProperties(DynamicPropertyRegistry registry) {
        registry.add("app.twilio.account-sid", () -> "ACtest");
        registry.add("app.twilio.auth-token", () -> "test-token");
        registry.add("app.twilio.sms-from", () -> "+15005550006");
        registry.add("app.twilio.whatsapp-from", () -> "+14155238886");
        registry.add("app.twilio.base-url", () -> "http://127.0.0.1:" + TWILIO.getAddress().getPort());
    }

    @AfterAll
    static void stopFakeTwilio() {
        TWILIO.stop(0);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SmsChannel smsChannel;

    @Autowired
    private WhatsAppChannel whatsAppChannel;

    private String username;
    private String token;
    private String phone;

    @BeforeEach
    void setUp() throws Exception {
        int n = COUNTER.incrementAndGet();
        username = "phone_user" + n;
        phone = "+9198765" + String.format("%05d", n);
        String response = json(post("/api/auth/register"), "{\"username\":\"" + username + "\",\"email\":\"" + username
                + "@example.com\",\"password\":\"correct-horse-battery\"}").andReturn().getResponse().getContentAsString();
        token = JsonPath.read(response, "$.token");
    }

    @Test
    void aPhoneNumber_mustBeConfirmedWithTheTextedCode_beforeAnythingIsSentToIt() throws Exception {
        mockMvc.perform(get("/api/auth/providers")).andExpect(jsonPath("$.phone").value(true));

        json(auth(post("/api/account/phone")), "{\"phone\":\"12345\"}").andExpect(status().isBadRequest());
        json(auth(post("/api/account/phone")), "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
        String code = lastCodeTo(phone);

        User user = userRepository.findByUsername(username).orElseThrow();
        user.setNotifySms(true);
        user.setNotifyWhatsapp(true);
        userRepository.save(user);
        assertFalse(smsChannel.wantedBy(userRepository.findByUsername(username).orElseThrow()), "unconfirmed numbers get no reminders");

        json(auth(post("/api/account/phone/verify")), "{\"code\":\"000000\"}").andExpect(status().isUnauthorized());
        json(auth(post("/api/account/phone/verify")), "{\"code\":\"" + code + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneVerified").value(true));
        // A code works once.
        json(auth(post("/api/account/phone/verify")), "{\"code\":\"" + code + "\"}").andExpect(status().isUnauthorized());

        User verified = userRepository.findByUsername(username).orElseThrow();
        assertTrue(smsChannel.isAvailable() && smsChannel.wantedBy(verified));
        assertTrue(whatsAppChannel.isAvailable() && whatsAppChannel.wantedBy(verified));

        int before = MESSAGES.size();
        smsChannel.send(verified, new ReminderMessage("Reminder: Revise", "It is not ticked off yet.", "/tasks"));
        whatsAppChannel.send(verified, new ReminderMessage("Reminder: Revise", "It is not ticked off yet.", "/tasks"));
        assertEquals(phone, MESSAGES.get(before).get("To"));
        assertEquals("+15005550006", MESSAGES.get(before).get("From"));
        assertTrue(MESSAGES.get(before).get("Body").startsWith("Reminder: Revise"));
        assertEquals("whatsapp:" + phone, MESSAGES.get(before + 1).get("To"));
        assertEquals("whatsapp:+14155238886", MESSAGES.get(before + 1).get("From"));

        // Typing a different number into the notification settings makes it unconfirmed again.
        json(auth(put("/api/account/notifications")),
                "{\"email\":true,\"inApp\":true,\"sms\":true,\"whatsapp\":false,\"phone\":\"+447700900123\"}").andExpect(status().isOk());
        assertFalse(userRepository.findByUsername(username).orElseThrow().isPhoneVerified());
    }

    @Test
    void signingInByPhone_worksForAConfirmedNumber_andSaysNothingAboutUnknownOnes() throws Exception {
        confirmPhone();

        int before = MESSAGES.size();
        json(post("/api/auth/phone/request"), "{\"phone\":\"+15550001111\"}").andExpect(status().isOk());
        assertEquals(before, MESSAGES.size(), "no text goes to a number nobody has confirmed");

        json(post("/api/auth/phone/request"), "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
        String code = lastCodeTo(phone);

        json(post("/api/auth/phone/verify"), "{\"phone\":\"" + phone + "\",\"code\":\"" + wrong(code) + "\"}").andExpect(status().isUnauthorized());
        var signedIn = json(post("/api/auth/phone/verify"), "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.username").value(username))
                .andReturn();
        assertNotNull(signedIn.getResponse().getCookie(RefreshCookies.NAME));
    }

    @Test
    void aCode_diesAfterFiveWrongGuesses() throws Exception {
        confirmPhone();
        json(post("/api/auth/phone/request"), "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
        String code = lastCodeTo(phone);

        for (int i = 0; i < 5; i++) {
            json(post("/api/auth/phone/verify"), "{\"phone\":\"" + phone + "\",\"code\":\"" + wrong(code) + "\"}").andExpect(status().isUnauthorized());
        }
        json(post("/api/auth/phone/verify"), "{\"phone\":\"" + phone + "\",\"code\":\"" + code + "\"}").andExpect(status().isUnauthorized());
    }

    @Test
    void onlyAFewCodesPerHour_goToOneNumber() throws Exception {
        for (int i = 0; i < 3; i++) {
            json(auth(post("/api/account/phone")), "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
        }
        json(auth(post("/api/account/phone")), "{\"phone\":\"" + phone + "\"}").andExpect(status().isTooManyRequests());
    }

    private void confirmPhone() throws Exception {
        json(auth(post("/api/account/phone")), "{\"phone\":\"" + phone + "\"}").andExpect(status().isOk());
        json(auth(post("/api/account/phone/verify")), "{\"code\":\"" + lastCodeTo(phone) + "\"}").andExpect(status().isOk());
    }

    private static String lastCodeTo(String number) {
        for (int i = MESSAGES.size() - 1; i >= 0; i--) {
            if (number.equals(MESSAGES.get(i).get("To"))) {
                return MESSAGES.get(i).get("Body").substring(0, 6);
            }
        }
        throw new AssertionError("no text was sent to " + number);
    }

    private static String wrong(String code) {
        return code.equals("111111") ? "222222" : "111111";
    }

    private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }
}
