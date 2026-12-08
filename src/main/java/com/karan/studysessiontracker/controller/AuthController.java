package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.dto.request.ForgotPasswordRequest;
import com.karan.studysessiontracker.dto.request.LoginRequest;
import com.karan.studysessiontracker.dto.request.RegisterRequest;
import com.karan.studysessiontracker.dto.request.ResetPasswordRequest;
import com.karan.studysessiontracker.dto.request.SecurityRequests;
import com.karan.studysessiontracker.dto.request.TokenRequest;
import com.karan.studysessiontracker.dto.response.AuthProvidersResponse;
import com.karan.studysessiontracker.dto.response.AuthResponse;
import com.karan.studysessiontracker.dto.response.MessageResponse;
import com.karan.studysessiontracker.exception.InvalidTokenException;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.RefreshCookies;
import com.karan.studysessiontracker.service.AuthService;
import com.karan.studysessiontracker.service.EmailService;
import com.karan.studysessiontracker.service.PhoneService;
import com.karan.studysessiontracker.service.VerificationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints: none of them need an access token. */
@RestController
@RequestMapping("/api/auth")
@SecurityRequirements
public class AuthController {

    private final AuthService authService;
    private final VerificationService verificationService;
    private final PhoneService phoneService;
    private final EmailService emailService;
    private final RefreshCookies refreshCookies;
    private final AppProperties properties;

    public AuthController(AuthService authService,
                          VerificationService verificationService,
                          PhoneService phoneService,
                          EmailService emailService,
                          RefreshCookies refreshCookies,
                          AppProperties properties) {
        this.authService = authService;
        this.verificationService = verificationService;
        this.phoneService = phoneService;
        this.emailService = emailService;
        this.refreshCookies = refreshCookies;
        this.properties = properties;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest http, HttpServletResponse response) {
        return withCookie(authService.register(request, ClientInfo.from(http)), response);
    }

    /**
     * For accounts with two-factor sign-in the answer has no tokens: it carries
     * "twoFactorRequired": true and a "challenge" to send to /api/auth/2fa with a code.
     */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                              HttpServletRequest http, HttpServletResponse response) {
        return withCookie(authService.login(request, ClientInfo.from(http)), response);
    }

    @PostMapping("/2fa")
    public ResponseEntity<AuthResponse> twoFactor(@Valid @RequestBody SecurityRequests.TwoFactorLogin request,
                                                  HttpServletRequest http, HttpServletResponse response) {
        return withCookie(authService.completeTwoFactor(request.challenge(), request.code(), ClientInfo.from(http)), response);
    }

    /** Texts a sign-in code to the number if an account has verified it. The answer is the same either way. */
    @PostMapping("/phone/request")
    public ResponseEntity<MessageResponse> requestPhoneCode(@Valid @RequestBody SecurityRequests.Phone request) {
        phoneService.requestLoginCode(request.phone());
        return ResponseEntity.ok(new MessageResponse("If an account uses that phone number, a code has been sent to it"));
    }

    @PostMapping("/phone/verify")
    public ResponseEntity<AuthResponse> verifyPhoneCode(@Valid @RequestBody SecurityRequests.PhoneCode request,
                                                        HttpServletRequest http, HttpServletResponse response) {
        return withCookie(authService.afterFirstFactor(
                phoneService.verifyLoginCode(request.phone(), request.code()), ClientInfo.from(http)), response);
    }

    /** Uses the httpOnly refresh cookie; there is no request body. */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest http, HttpServletResponse response) {
        String refreshToken = refreshCookies.read(http)
                .orElseThrow(() -> new InvalidTokenException("You are not signed in"));
        try {
            return withCookie(authService.refresh(refreshToken, ClientInfo.from(http)), response);
        } catch (InvalidTokenException e) {
            refreshCookies.clear(response);
            throw e;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest http, HttpServletResponse response) {
        refreshCookies.read(http).ifPresent(authService::logout);
        refreshCookies.clear(response);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email")
    public ResponseEntity<MessageResponse> verifyEmail(@Valid @RequestBody TokenRequest request, HttpServletRequest http) {
        verificationService.verifyEmail(request.token(), ClientInfo.from(http));
        return ResponseEntity.ok(new MessageResponse("Your email address is confirmed"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        verificationService.sendPasswordReset(request.email());
        return ResponseEntity.ok(new MessageResponse(
                "If an account uses that email address, a reset link has been sent to it"));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
                                                         HttpServletRequest http) {
        verificationService.resetPassword(request.token(), request.newPassword(), ClientInfo.from(http));
        return ResponseEntity.ok(new MessageResponse("Your password has been changed. You can sign in now"));
    }

    /** Lets the sign-in page show only the buttons that will work. */
    @GetMapping("/providers")
    public ResponseEntity<AuthProvidersResponse> providers() {
        return ResponseEntity.ok(new AuthProvidersResponse(
                properties.oauth().google().isConfigured(),
                properties.oauth().github().isConfigured(),
                emailService.isConfigured(),
                phoneService.isAvailable()));
    }

    private ResponseEntity<AuthResponse> withCookie(AuthService.Tokens tokens, HttpServletResponse response) {
        if (tokens.refreshToken() != null) {
            refreshCookies.write(response, tokens.refreshToken());
        }
        return ResponseEntity.ok(tokens.response());
    }
}
