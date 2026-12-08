package com.karan.studysessiontracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits how often one IP address may call the endpoints that accept guesses or send email.
 * Counters live in memory, which is correct for a single server; several servers behind a
 * load balancer would need a shared store instead.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    /** At most {@code max} POSTs to {@code path} per {@code window}, per IP address. */
    public record Rule(String path, int max, Duration window) {
    }

    public static final List<Rule> DEFAULT_RULES = List.of(
            new Rule("/api/auth/login", 10, Duration.ofMinutes(1)),
            new Rule("/api/auth/register", 5, Duration.ofHours(1)),
            new Rule("/api/auth/forgot-password", 5, Duration.ofHours(1)),
            new Rule("/api/auth/reset-password", 10, Duration.ofHours(1)),
            new Rule("/api/auth/verify-email", 20, Duration.ofHours(1)),
            new Rule("/api/auth/refresh", 60, Duration.ofMinutes(1)),
            new Rule("/api/auth/2fa", 10, Duration.ofMinutes(1)),
            new Rule("/api/auth/phone/request", 5, Duration.ofHours(1)),
            new Rule("/api/auth/phone/verify", 10, Duration.ofMinutes(1)),
            new Rule("/api/account/phone", 5, Duration.ofHours(1)),
            new Rule("/api/account/phone/verify", 10, Duration.ofMinutes(1)),
            new Rule("/api/account/2fa/enable", 10, Duration.ofMinutes(1)),
            new Rule("/api/account/2fa/disable", 10, Duration.ofMinutes(1)),
            new Rule("/api/account/resend-verification", 3, Duration.ofHours(1)),
            new Rule("/api/account/email", 5, Duration.ofHours(1)),
            new Rule("/api/account/password", 10, Duration.ofHours(1)));

    private static final int MAX_TRACKED_KEYS = 50_000;

    private final Map<String, Rule> rulesByPath = new ConcurrentHashMap<>();
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(List<Rule> rules) {
        rules.forEach(rule -> rulesByPath.put(rule.path(), rule));
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        Rule rule = "POST".equals(request.getMethod()) ? rulesByPath.get(request.getRequestURI()) : null;

        if (rule != null) {
            long retryAfterSeconds = tryAcquire(rule, request.getRemoteAddr(), System.currentTimeMillis());
            if (retryAfterSeconds > 0) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.getWriter().write(String.format(
                        "{\"status\":429,\"message\":\"Too many attempts. Try again in %d seconds\",\"timestamp\":%d}",
                        retryAfterSeconds, System.currentTimeMillis()));
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    /** @return 0 if the call is allowed, otherwise the number of seconds until the window resets */
    long tryAcquire(Rule rule, String clientKey, long nowMillis) {
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.entrySet().removeIf(entry -> entry.getValue().expiresAt <= nowMillis);
        }
        Window window = windows.compute(rule.path() + '|' + clientKey, (key, existing) -> {
            if (existing == null || existing.expiresAt <= nowMillis) {
                return new Window(nowMillis + rule.window().toMillis(), 1);
            }
            return new Window(existing.expiresAt, existing.count + 1);
        });
        return window.count <= rule.max() ? 0 : Math.max(1, (window.expiresAt - nowMillis + 999) / 1000);
    }

    private record Window(long expiresAt, int count) {
    }
}
