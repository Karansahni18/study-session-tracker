package com.karan.studysessiontracker.security.oauth;

import com.karan.studysessiontracker.config.AppProperties;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;

import java.util.ArrayList;
import java.util.List;

/** Builds the Google and GitHub client registrations for whichever providers have credentials configured. */
public final class OAuthRegistrations {

    public static final String AUTHORIZATION_BASE_URI = "/api/oauth2/authorization";
    public static final String CALLBACK_BASE_URI = "/api/oauth2/callback/*";

    private OAuthRegistrations() {
    }

    public static List<ClientRegistration> build(AppProperties properties) {
        // The provider sends the browser back to the same origin the React app is served from
        // (in development the Vite server proxies /api to the backend), so cookies stay first-party.
        String redirectUri = properties.frontendUrl().replaceAll("/+$", "") + "/api/oauth2/callback/{registrationId}";

        List<ClientRegistration> registrations = new ArrayList<>();

        AppProperties.OAuth.Provider google = properties.oauth().google();
        if (google.isConfigured()) {
            registrations.add(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(google.clientId())
                    .clientSecret(google.clientSecret())
                    .redirectUri(redirectUri)
                    .scope("openid", "email", "profile")
                    .build());
        }

        AppProperties.OAuth.Provider github = properties.oauth().github();
        if (github.isConfigured()) {
            registrations.add(CommonOAuth2Provider.GITHUB.getBuilder("github")
                    .clientId(github.clientId())
                    .clientSecret(github.clientSecret())
                    .redirectUri(redirectUri)
                    .scope("read:user", "user:email")
                    .build());
        }
        return registrations;
    }
}
