package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.dto.response.MessageResponse;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.SpotifyService;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

@RestController
@RequestMapping("/api/spotify")
public class SpotifyController {

    private static final Logger log = LoggerFactory.getLogger(SpotifyController.class);

    private final SpotifyService spotifyService;
    private final String frontendUrl;

    public SpotifyController(SpotifyService spotifyService, AppProperties properties) {
        this.spotifyService = spotifyService;
        this.frontendUrl = properties.frontendUrl().replaceAll("/+$", "");
    }

    @GetMapping("/status")
    public ResponseEntity<SpotifyService.Status> status(@CurrentUser User user) {
        return ResponseEntity.ok(spotifyService.status(user));
    }

    /** The Spotify approval page to send the browser to. */
    @GetMapping("/connect")
    public ResponseEntity<MessageResponse> connect(@CurrentUser User user) {
        return ResponseEntity.ok(new MessageResponse(spotifyService.beginConnect(user)));
    }

    /**
     * Where Spotify sends the browser after the user approves or declines. It is reached without the
     * app's login (and, in local development, on 127.0.0.1 rather than localhost), so the user is
     * identified by the single-use "state" value. Always ends by sending the browser back to the app.
     */
    @GetMapping("/callback")
    @SecurityRequirements
    public void callback(@RequestParam(required = false) String code,
                         @RequestParam(required = false) String state,
                         @RequestParam(required = false) String error,
                         HttpServletResponse response) throws IOException {
        String outcome;
        if (error != null || code == null) {
            outcome = "declined";
        } else {
            try {
                spotifyService.completeConnect(state, code);
                outcome = "connected";
            } catch (RuntimeException e) {
                log.info("Spotify connection was not completed: {}", e.getMessage());
                outcome = "failed";
            }
        }
        response.sendRedirect(frontendUrl + "/settings?spotify=" + outcome);
    }

    /** A short-lived Spotify access token for the in-site player. */
    @GetMapping("/token")
    public ResponseEntity<SpotifyService.AccessToken> token(@CurrentUser User user) {
        return ResponseEntity.ok(spotifyService.accessToken(user));
    }

    @DeleteMapping
    public ResponseEntity<Void> disconnect(@CurrentUser User user) {
        spotifyService.disconnect(user);
        return ResponseEntity.noContent().build();
    }
}
