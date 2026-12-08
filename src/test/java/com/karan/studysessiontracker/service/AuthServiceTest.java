package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.request.LoginRequest;
import com.karan.studysessiontracker.dto.request.RegisterRequest;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.DuplicateResourceException;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.AppUserPrincipal;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.JwtUtil;
import com.karan.studysessiontracker.security.PasswordPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "JUnit");
    private static final String GOOD_PASSWORD = "correct-horse-battery";

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private LoginAttemptService loginAttemptService;

    @Mock
    private VerificationService verificationService;

    @Mock
    private TwoFactorService twoFactorService;

    @Mock
    private AuditService auditService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, new PasswordPolicy(),
                authenticationManager, jwtUtil, refreshTokenService, loginAttemptService,
                verificationService, twoFactorService, auditService);
    }

    @Test
    void register_throwsDuplicate_whenUsernameAlreadyTaken() {
        when(userRepository.existsByUsername("karan")).thenReturn(true);

        assertThrows(DuplicateResourceException.class,
                () -> authService.register(registerRequest("karan", "karan@example.com", GOOD_PASSWORD), CLIENT));

        verify(userRepository, never()).save(any());
    }

    @Test
    void register_throwsDuplicate_whenEmailAlreadyUsed() {
        when(userRepository.existsByUsername("karan")).thenReturn(false);
        when(userRepository.existsByEmail("karan@example.com")).thenReturn(true);

        assertThrows(DuplicateResourceException.class,
                () -> authService.register(registerRequest("karan", "Karan@Example.com", GOOD_PASSWORD), CLIENT));

        verify(userRepository, never()).save(any());
    }

    @Test
    void register_rejectsGuessablePassword() {
        assertThrows(BadRequestException.class,
                () -> authService.register(registerRequest("karan", "karan@example.com", "password123"), CLIENT));

        verify(userRepository, never()).save(any());
    }

    @Test
    void register_hashesPasswordAndSavesUnverifiedUserWithUserRole() {
        when(passwordEncoder.encode(GOOD_PASSWORD)).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(7L);
            return saved;
        });
        when(refreshTokenService.issue(any(User.class), eq(CLIENT)))
                .thenAnswer(invocation -> new RefreshTokenService.Issued(invocation.getArgument(0), "refresh-raw", "family-1"));
        when(jwtUtil.generateAccessToken(any(User.class), eq("family-1"))).thenReturn("token-123");

        AuthService.Tokens tokens =
                authService.register(registerRequest("karan", " Karan@Example.com ", GOOD_PASSWORD), CLIENT);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();

        assertEquals("karan", saved.getUsername());
        assertEquals("karan@example.com", saved.getEmail());
        assertFalse(saved.isEmailVerified());
        assertEquals("HASHED", saved.getPassword());
        assertNotEquals(GOOD_PASSWORD, saved.getPassword());
        assertEquals(Role.USER, saved.getRole());

        verify(verificationService).sendEmailVerification(saved);
        assertEquals("token-123", tokens.response().getToken());
        assertEquals("karan", tokens.response().getUsername());
        assertEquals("refresh-raw", tokens.refreshToken());
    }

    @Test
    void login_returnsTokens_whenCredentialsAreValid() {
        User user = new User(1L, "karan", "hashed", Role.USER);
        AppUserPrincipal principal = new AppUserPrincipal(user);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(loginAttemptService.recordSuccess(1L, CLIENT)).thenReturn(user);
        when(refreshTokenService.issue(user, CLIENT))
                .thenReturn(new RefreshTokenService.Issued(user, "refresh-raw", "family-1"));
        when(jwtUtil.generateAccessToken(user, "family-1")).thenReturn("token-123");

        AuthService.Tokens tokens = authService.login(loginRequest("karan", "secret123"), CLIENT);

        assertEquals("token-123", tokens.response().getToken());
        assertEquals("refresh-raw", tokens.refreshToken());
        assertEquals(Role.USER, tokens.response().getUser().role());
    }

    @Test
    void login_countsFailureAndIssuesNothing_whenCredentialsAreInvalid() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThrows(BadCredentialsException.class,
                () -> authService.login(loginRequest("karan", "wrong"), CLIENT));

        verify(loginAttemptService).recordFailure("karan", CLIENT);
        verify(refreshTokenService, never()).issue(any(), any());
        verify(jwtUtil, never()).generateAccessToken(any(), any());
    }

    private static RegisterRequest registerRequest(String username, String email, String password) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private static LoginRequest loginRequest(String username, String password) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }
}
