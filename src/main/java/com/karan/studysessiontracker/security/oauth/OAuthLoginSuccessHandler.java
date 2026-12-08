package com.karan.studysessiontracker.security.oauth;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.OAuthLoginException;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.RefreshCookies;
import com.karan.studysessiontracker.service.AuthService;
import com.karan.studysessiontracker.service.OAuthAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Runs when Google or GitHub has confirmed who the person is. It finds or creates our account,
 * sets the refresh cookie and sends the browser back to the React app, which then asks
 * /api/auth/refresh for an access token. No token ever appears in a URL.
 */
@Component
public class OAuthLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final OAuthAccountService accountService;
    private final AuthService authService;
    private final RefreshCookies refreshCookies;
    private final String frontendUrl;

    public OAuthLoginSuccessHandler(OAuthAccountService accountService,
                                    AuthService authService,
                                    RefreshCookies refreshCookies,
                                    AppProperties properties) {
        this.accountService = accountService;
        this.authService = authService;
        this.refreshCookies = refreshCookies;
        this.frontendUrl = properties.frontendUrl().replaceAll("/+$", "");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {

        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
        String provider = token.getAuthorizedClientRegistrationId();
        OAuth2User profile = token.getPrincipal();
        ClientInfo client = ClientInfo.from(request);

        // The server session only carried the OAuth "state" value across the redirect.
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();

        try {
            User user = accountService.resolve(provider, subjectOf(provider, profile),
                    verifiedEmailOf(provider, profile), nameOf(profile), client);
            refreshCookies.write(response, authService.issueTokens(user, client).refreshToken());
            response.sendRedirect(frontendUrl + "/oauth/callback");
        } catch (OAuthLoginException e) {
            response.sendRedirect(frontendUrl + "/login?error=" + e.getCode());
        }
    }

    private static String subjectOf(String provider, OAuth2User profile) {
        Object id = "google".equals(provider) ? profile.getAttribute("sub") : profile.getAttribute("id");
        if (id == null) {
            throw new OAuthLoginException("oauth_failed", "The provider did not return an account id");
        }
        return String.valueOf(id);
    }

    private static String verifiedEmailOf(String provider, OAuth2User profile) {
        if ("google".equals(provider)) {
            return Boolean.TRUE.equals(profile.getAttribute("email_verified")) ? profile.getAttribute("email") : null;
        }
        return profile.getAttribute(GitHubEmailUserService.VERIFIED_EMAIL);
    }

    private static String nameOf(OAuth2User profile) {
        String name = profile.getAttribute("name");
        return name != null ? name : profile.getAttribute("login");
    }
}
