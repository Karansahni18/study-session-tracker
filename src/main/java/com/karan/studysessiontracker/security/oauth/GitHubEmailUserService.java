package com.karan.studysessiontracker.security.oauth;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * GitHub's profile "email" field may be empty and is not proof of ownership.
 * This asks GitHub for the account's email list and keeps only the primary, verified address,
 * under the attribute {@link #VERIFIED_EMAIL}.
 */
@Component
public class GitHubEmailUserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    public static final String VERIFIED_EMAIL = "verified_email";

    private final DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();
    private final RestClient restClient = RestClient.create();

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) {
        OAuth2User user = delegate.loadUser(request);

        if (!"github".equals(request.getClientRegistration().getRegistrationId())) {
            return user;
        }

        Map<String, Object> attributes = new HashMap<>(user.getAttributes());
        try {
            List<Map<String, Object>> emails = restClient.get()
                    .uri("https://api.github.com/user/emails")
                    .headers(headers -> headers.setBearerAuth(request.getAccessToken().getTokenValue()))
                    .header("Accept", "application/vnd.github+json")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });

            if (emails != null) {
                emails.stream()
                        .filter(entry -> Boolean.TRUE.equals(entry.get("primary"))
                                && Boolean.TRUE.equals(entry.get("verified"))
                                && entry.get("email") instanceof String)
                        .findFirst()
                        .ifPresent(entry -> attributes.put(VERIFIED_EMAIL, entry.get("email")));
            }
        } catch (RestClientException e) {
            // Without a verified address the sign-in is refused with a clear message later on.
        }

        return new DefaultOAuth2User(user.getAuthorities(), attributes, "id");
    }
}
