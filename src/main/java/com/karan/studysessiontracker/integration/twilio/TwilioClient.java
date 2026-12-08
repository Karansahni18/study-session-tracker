package com.karan.studysessiontracker.integration.twilio;

import com.karan.studysessiontracker.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * Sends SMS and WhatsApp messages through Twilio's REST API (https://www.twilio.com/docs/messaging).
 * Twilio is a paid service: each message costs money, and WhatsApp needs either Twilio's test
 * sandbox or an approved sender. Nothing is sent unless the TWILIO_* settings are filled in.
 */
@Component
public class TwilioClient {

    private static final Logger log = LoggerFactory.getLogger(TwilioClient.class);

    private final String accountSid;
    private final String authToken;
    private final String smsFrom;
    private final String whatsappFrom;
    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Autowired
    public TwilioClient(AppProperties properties) {
        this(properties.twilio().accountSid(), properties.twilio().authToken(), properties.twilio().smsFrom(),
                properties.twilio().whatsappFrom(), properties.twilio().baseUrl());
    }

    public TwilioClient(String accountSid, String authToken, String smsFrom, String whatsappFrom, String baseUrl) {
        this.accountSid = accountSid;
        this.authToken = authToken;
        this.smsFrom = smsFrom;
        this.whatsappFrom = whatsappFrom;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    public boolean canSendSms() {
        return hasCredentials() && !smsFrom.isBlank();
    }

    public boolean canSendWhatsApp() {
        return hasCredentials() && !whatsappFrom.isBlank();
    }

    /** @param to the recipient in international format, e.g. +919876543210 */
    public void sendSms(String to, String text) {
        send(smsFrom, to, text);
    }

    public void sendWhatsApp(String to, String text) {
        send("whatsapp:" + whatsappFrom.replaceFirst("^whatsapp:", ""), "whatsapp:" + to, text);
    }

    private boolean hasCredentials() {
        return !accountSid.isBlank() && !authToken.isBlank();
    }

    private void send(String from, String to, String text) {
        String form = "To=" + encode(to) + "&From=" + encode(from) + "&Body=" + encode(text);
        String basic = Base64.getEncoder().encodeToString((accountSid + ":" + authToken).getBytes(StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/2010-04-01/Accounts/" + accountSid + "/Messages.json"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new TwilioException("Could not reach the messaging service", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TwilioException("Sending the message was interrupted", e);
        }
        if (response.statusCode() / 100 != 2) {
            // The body explains the refusal (bad number, unverified trial recipient, no credit) and holds no secret.
            log.warn("Twilio answered {}: {}", response.statusCode(),
                    response.body().substring(0, Math.min(300, response.body().length())));
            throw new TwilioException("The message could not be sent (" + response.statusCode() + ")", null);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** The message is written for the end user. */
    public static class TwilioException extends RuntimeException {
        public TwilioException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
