package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.request.ChangePasswordRequest;
import com.karan.studysessiontracker.dto.request.GoalsRequest;
import com.karan.studysessiontracker.dto.request.NotificationPreferencesRequest;
import com.karan.studysessiontracker.dto.request.SecurityRequests;
import com.karan.studysessiontracker.dto.request.SetEmailRequest;
import com.karan.studysessiontracker.dto.request.UpdateProfileRequest;
import com.karan.studysessiontracker.dto.response.AuthResponse;
import com.karan.studysessiontracker.dto.response.DeviceSessionResponse;
import com.karan.studysessiontracker.dto.response.MessageResponse;
import com.karan.studysessiontracker.dto.response.NotificationPreferencesResponse;
import com.karan.studysessiontracker.dto.response.UserResponse;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.AppUserPrincipal;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.security.RefreshCookies;
import com.karan.studysessiontracker.service.AccountDataService;
import com.karan.studysessiontracker.service.AccountService;
import com.karan.studysessiontracker.service.PhoneService;
import com.karan.studysessiontracker.service.TwoFactorService;
import com.karan.studysessiontracker.service.AuthService;
import com.karan.studysessiontracker.service.NotificationService;
import com.karan.studysessiontracker.service.RefreshTokenService;
import com.karan.studysessiontracker.service.VerificationService;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** The signed-in user's own profile, credentials and devices. */
@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;
    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final VerificationService verificationService;
    private final RefreshCookies refreshCookies;
    private final NotificationService notificationService;
    private final TwoFactorService twoFactorService;
    private final PhoneService phoneService;
    private final AccountDataService accountDataService;

    public AccountController(AccountService accountService,
                             AuthService authService,
                             RefreshTokenService refreshTokenService,
                             VerificationService verificationService,
                             RefreshCookies refreshCookies,
                             NotificationService notificationService,
                             TwoFactorService twoFactorService,
                             PhoneService phoneService,
                             AccountDataService accountDataService) {
        this.notificationService = notificationService;
        this.twoFactorService = twoFactorService;
        this.phoneService = phoneService;
        this.accountDataService = accountDataService;
        this.accountService = accountService;
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
        this.verificationService = verificationService;
        this.refreshCookies = refreshCookies;
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@CurrentUser User user) {
        return ResponseEntity.ok(UserResponse.from(user));
    }

    @PatchMapping("/me")
    public ResponseEntity<UserResponse> updateProfile(@CurrentUser User user,
                                                      @Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(UserResponse.from(accountService.updateProfile(user, request)));
    }

    @PutMapping("/goals")
    public ResponseEntity<UserResponse> setGoals(@CurrentUser User user, @Valid @RequestBody GoalsRequest request) {
        return ResponseEntity.ok(UserResponse.from(
                accountService.setGoals(user, request.dailyMinutes(), request.weeklyMinutes())));
    }

    @PostMapping("/email")
    public ResponseEntity<UserResponse> setEmail(@CurrentUser User user,
                                                 @Valid @RequestBody SetEmailRequest request,
                                                 HttpServletRequest http) {
        User updated = accountService.setEmail(user, request.email(), request.currentPassword(), ClientInfo.from(http));
        return ResponseEntity.ok(UserResponse.from(updated));
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<MessageResponse> resendVerification(@CurrentUser User user) {
        verificationService.sendEmailVerification(user);
        return ResponseEntity.ok(new MessageResponse("A confirmation link has been sent to " + user.getEmail()));
    }

    /** Signs out every device, then signs this one back in with fresh tokens. */
    @PostMapping("/password")
    public ResponseEntity<AuthResponse> changePassword(@CurrentUser User user,
                                                       @Valid @RequestBody ChangePasswordRequest request,
                                                       HttpServletRequest http, HttpServletResponse response) {
        ClientInfo client = ClientInfo.from(http);
        User updated = accountService.changePassword(user, request.currentPassword(), request.newPassword(), client);

        AuthService.Tokens tokens = authService.issueTokens(updated, client);
        refreshCookies.write(response, tokens.refreshToken());
        return ResponseEntity.ok(tokens.response());
    }

    @GetMapping("/notifications")
    public ResponseEntity<NotificationPreferencesResponse> notificationPreferences(@CurrentUser User user) {
        return ResponseEntity.ok(notificationService.preferences(user));
    }

    @PutMapping("/notifications")
    public ResponseEntity<NotificationPreferencesResponse> updateNotificationPreferences(
            @CurrentUser User user, @Valid @RequestBody NotificationPreferencesRequest request) {
        return ResponseEntity.ok(notificationService.updatePreferences(user, request));
    }

    @GetMapping("/2fa")
    public ResponseEntity<TwoFactorService.Status> twoFactorStatus(@CurrentUser User user) {
        return ResponseEntity.ok(twoFactorService.status(user));
    }

    /** Step 1 of turning two-factor sign-in on: returns the secret for the authenticator app. */
    @PostMapping("/2fa/setup")
    public ResponseEntity<TwoFactorService.Setup> twoFactorSetup(@CurrentUser User user) {
        return ResponseEntity.ok(twoFactorService.beginSetup(user));
    }

    /** Step 2: confirms a code from the app and returns the recovery codes, which are shown only this once. */
    @PostMapping("/2fa/enable")
    public ResponseEntity<Map<String, List<String>>> twoFactorEnable(@CurrentUser User user,
                                                                     @Valid @RequestBody SecurityRequests.Code request,
                                                                     HttpServletRequest http) {
        return ResponseEntity.ok(Map.of("recoveryCodes", twoFactorService.enable(user, request.code(), ClientInfo.from(http))));
    }

    @PostMapping("/2fa/disable")
    public ResponseEntity<Void> twoFactorDisable(@CurrentUser User user, @Valid @RequestBody SecurityRequests.Code request,
                                                 HttpServletRequest http) {
        twoFactorService.disable(user, request.code(), ClientInfo.from(http));
        return ResponseEntity.noContent().build();
    }

    /** Saves the number and texts a code to it. Reminders go to a number only after it is confirmed. */
    @PostMapping("/phone")
    public ResponseEntity<MessageResponse> setPhone(@CurrentUser User user, @Valid @RequestBody SecurityRequests.Phone request) {
        phoneService.startVerification(user, request.phone());
        return ResponseEntity.ok(new MessageResponse("A code has been sent to " + request.phone()));
    }

    @PostMapping("/phone/verify")
    public ResponseEntity<UserResponse> verifyPhone(@CurrentUser User user, @Valid @RequestBody SecurityRequests.Code request) {
        return ResponseEntity.ok(UserResponse.from(phoneService.confirmVerification(user, request.code())));
    }

    /** Everything the user has stored, as a JSON file to download. */
    @GetMapping("/export")
    public ResponseEntity<Map<String, Object>> export(@CurrentUser User user) {
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"study-session-tracker-export.json\"")
                .body(accountDataService.export(user));
    }

    /** Permanently deletes the account and all its data. */
    @PostMapping("/delete")
    public ResponseEntity<Void> deleteAccount(@CurrentUser User user, @RequestBody SecurityRequests.DeleteAccount request,
                                              HttpServletRequest http, HttpServletResponse response) {
        accountDataService.deleteOwnAccount(user, request.currentPassword(), ClientInfo.from(http));
        refreshCookies.clear(response);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<DeviceSessionResponse>> sessions(
            @Parameter(hidden = true) @AuthenticationPrincipal AppUserPrincipal principal) {
        List<DeviceSessionResponse> sessions = refreshTokenService.activeSessions(principal.getUser()).stream()
                .map(token -> DeviceSessionResponse.from(token, principal.getSessionId()))
                .toList();
        return ResponseEntity.ok(sessions);
    }

    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> endSession(@CurrentUser User user, @PathVariable Long id) {
        refreshTokenService.revokeSession(user, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutEverywhere(@CurrentUser User user,
                                                 HttpServletRequest http, HttpServletResponse response) {
        accountService.logoutEverywhere(user, ClientInfo.from(http));
        refreshCookies.clear(response);
        return ResponseEntity.noContent().build();
    }
}
