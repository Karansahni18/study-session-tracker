package com.karan.studysessiontracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Everything under "app." in application.properties. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("http://localhost:5173") String frontendUrl,
        @DefaultValue("") String superAdminEmail,
        @DefaultValue Security security,
        @DefaultValue Mail mail,
        @DefaultValue OAuth oauth,
        @DefaultValue Ai ai,
        @DefaultValue Judge judge,
        @DefaultValue Spotify spotify,
        @DefaultValue("") String encryptionKey,
        @DefaultValue Twilio twilio) {

    /**
     * Twilio credentials for SMS and WhatsApp. Empty values leave those channels switched off.
     *
     * @param smsFrom      a Twilio phone number that can send SMS, e.g. +15005550006
     * @param whatsappFrom the WhatsApp sender, e.g. +14155238886 for Twilio's test sandbox
     */
    public record Twilio(
            @DefaultValue("") String accountSid,
            @DefaultValue("") String authToken,
            @DefaultValue("") String smsFrom,
            @DefaultValue("") String whatsappFrom,
            @DefaultValue("https://api.twilio.com") String baseUrl) {
    }

    /**
     * @param redirectUri where Spotify sends the browser after the user approves. It must be listed, exactly,
     *                    in the Spotify app's settings. Spotify does not accept "localhost"; for local use it
     *                    has to be the loopback address 127.0.0.1.
     */
    public record Spotify(
            @DefaultValue("") String clientId,
            @DefaultValue("") String clientSecret,
            @DefaultValue("http://127.0.0.1:8080/api/spotify/callback") String redirectUri,
            @DefaultValue("https://accounts.spotify.com") String accountsUrl,
            @DefaultValue("https://api.spotify.com") String apiUrl) {

        public boolean isConfigured() {
            return !clientId.isBlank() && !clientSecret.isBlank();
        }
    }

    /**
     * The Judge0 sandbox that runs Code Lab submissions. The ids are Judge0's own language numbers;
     * they differ between Judge0 versions, so they are settings rather than constants.
     *
     * @param url   the general instance; empty switches code running off
     * @param mlUrl the "Extra CE" instance, whose Python has NumPy; used for machine-learning problems
     */
    public record Judge(
            @DefaultValue("https://ce.judge0.com") String url,
            @DefaultValue("https://extra-ce.judge0.com") String mlUrl,
            @DefaultValue("") String apiKey,
            @DefaultValue("100") int pythonId,
            @DefaultValue("91") int javaId,
            @DefaultValue("105") int cppId,
            @DefaultValue("102") int javascriptId,
            @DefaultValue("103") int cId,
            @DefaultValue("107") int goId,
            @DefaultValue("31") int pythonMlId) {
    }

    /**
     * @param baseUrl           an OpenAI-compatible endpoint, without the trailing "/chat/completions"
     * @param fallbackModel     used for a request when the main model is busy or silent; empty for none
     * @param dailyMessageLimit questions plus practice sets one user may request per day
     */
    public record Ai(
            @DefaultValue("https://generativelanguage.googleapis.com/v1beta/openai") String baseUrl,
            @DefaultValue("") String apiKey,
            @DefaultValue("gemini-flash-latest") String model,
            @DefaultValue("gemini-flash-lite-latest") String fallbackModel,
            @DefaultValue("50") int dailyMessageLimit) {
    }

    public record Security(
            @DefaultValue("15") int accessTokenMinutes,
            @DefaultValue("30") int refreshTokenDays,
            @DefaultValue("false") boolean cookieSecure,
            @DefaultValue("5") int maxFailedLogins,
            @DefaultValue("15") int lockMinutes,
            @DefaultValue("true") boolean rateLimitEnabled) {
    }

    public record Mail(@DefaultValue("") String from) {
    }

    public record OAuth(@DefaultValue Provider google, @DefaultValue Provider github) {

        public record Provider(@DefaultValue("") String clientId, @DefaultValue("") String clientSecret) {

            public boolean isConfigured() {
                return !clientId.isBlank() && !clientSecret.isBlank();
            }
        }
    }
}
