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
        @DefaultValue OAuth oauth) {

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
