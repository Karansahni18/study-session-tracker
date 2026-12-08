package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Authenticates a request from its "Authorization: Bearer" access token.
 * The user row is re-read on every request, so a suspension, a role change or
 * "log out everywhere" takes effect on the very next call instead of when the token expires.
 * Anything wrong with the token simply leaves the request unauthenticated.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    public JwtAuthFilter(JwtUtil jwtUtil, UserRepository userRepository) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader != null && authHeader.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {

            resolvePrincipal(authHeader.substring(7)).ifPresent(principal -> {
                UsernamePasswordAuthenticationToken authToken =
                        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            });
        }

        filterChain.doFilter(request, response);
    }

    private Optional<AppUserPrincipal> resolvePrincipal(String token) {
        try {
            Claims claims = jwtUtil.parse(token);
            Long userId = Long.valueOf(claims.getSubject());
            Integer tokenVersion = claims.get(JwtUtil.CLAIM_TOKEN_VERSION, Integer.class);
            // Access tokens carry no type; anything typed (such as a two-factor challenge) is not one.
            if (tokenVersion == null || claims.get(JwtUtil.CLAIM_TYPE) != null) {
                return Optional.empty();
            }
            return userRepository.findById(userId)
                    .filter(user -> user.getTokenVersion() == tokenVersion)
                    .filter(user -> user.getStatus() == AccountStatus.ACTIVE)
                    .map(user -> new AppUserPrincipal(user, claims.get(JwtUtil.CLAIM_SESSION_ID, String.class)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
