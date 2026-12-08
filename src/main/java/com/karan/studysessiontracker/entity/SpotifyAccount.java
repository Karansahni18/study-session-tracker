package com.karan.studysessiontracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;

/** The Spotify account a user has connected, with the long-lived token that lets the server fetch playback tokens for them. */
@Entity
@Table(name = "spotify_account")
@Getter
@Setter
@NoArgsConstructor
public class SpotifyAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @Column(name = "spotify_user_id", nullable = false, length = 100)
    private String spotifyUserId;

    @Column(name = "display_name", length = 150)
    private String displayName;

    /** Spotify's plan name: "premium", "free" or "open". Only premium accounts can play full tracks in the browser. */
    @Column(length = 20)
    private String product;

    /** The Spotify refresh token, encrypted with {@code TokenCipher}. */
    @Column(name = "refresh_token_encrypted", nullable = false, length = 1000)
    private String refreshTokenEncrypted;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt = Instant.now();

    public boolean isPremium() {
        return "premium".equalsIgnoreCase(product);
    }
}
