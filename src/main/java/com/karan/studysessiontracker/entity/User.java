package com.karan.studysessiontracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalTime;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    /** Null for accounts created before email was required; they are asked for one after login. */
    @Column(unique = true, length = 254)
    private String email;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "display_name", length = 60)
    private String displayName;

    /** Password hash. Null for accounts that only sign in with Google or GitHub. */
    @Column
    private String password;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    /** Null until the user finishes onboarding. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "user_type", length = 20)
    private UserType userType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private AccountStatus status = AccountStatus.ACTIVE;

    /** IANA zone id, e.g. Asia/Kolkata. Decides when "today" starts for tasks and reminders. */
    @Column(nullable = false, length = 64)
    private String timezone = "UTC";

    /**
     * Bumped whenever every existing access token of this user must stop working
     * (suspension, role change, password change, "log out everywhere").
     */
    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** The user's handle on codeforces.com, used to show which of its problems they have solved. */
    @Column(name = "codeforces_handle", length = 40)
    private String codeforcesHandle;

    /** Study target per day, in minutes. Null means no daily goal. */
    @Column(name = "daily_goal_minutes")
    private Integer dailyGoalMinutes;

    /** Study target per week (Monday to Sunday), in minutes. Null means no weekly goal. */
    @Column(name = "weekly_goal_minutes")
    private Integer weeklyGoalMinutes;

    /** The authenticator-app secret, encrypted with TokenCipher. Present from set-up; only counts once totpEnabled is true. */
    @Column(name = "totp_secret_encrypted", length = 300)
    private String totpSecretEncrypted;

    @Column(name = "totp_enabled", nullable = false)
    private boolean totpEnabled;

    /** The 30-second time step of the last accepted code, so the same code cannot be used twice. */
    @Column(name = "totp_last_step")
    private Long totpLastStep;

    /** True once the user has typed in a code sent to the phone number below. */
    @Column(name = "phone_verified", nullable = false)
    private boolean phoneVerified;

    /** E.164 phone number, used for SMS and WhatsApp once those channels are switched on. */
    @Column(length = 20)
    private String phone;

    @Column(name = "notify_email", nullable = false)
    private boolean notifyEmail = true;

    @Column(name = "notify_in_app", nullable = false)
    private boolean notifyInApp = true;

    @Column(name = "notify_sms", nullable = false)
    private boolean notifySms;

    @Column(name = "notify_whatsapp", nullable = false)
    private boolean notifyWhatsapp;

    /** No reminders are sent between these two local times. Both null means no quiet hours. */
    @Column(name = "quiet_start")
    private LocalTime quietStart;

    @Column(name = "quiet_end")
    private LocalTime quietEnd;

    public User(Long id, String username, String password, Role role) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.role = role;
    }

    public boolean isLockedNow() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }

    public boolean isOnboarded() {
        return userType != null;
    }

    /** Quiet hours may wrap past midnight, e.g. 22:00 to 07:00. */
    public boolean isQuietAt(LocalTime time) {
        if (quietStart == null || quietEnd == null || quietStart.equals(quietEnd)) {
            return false;
        }
        return quietStart.isBefore(quietEnd)
                ? !time.isBefore(quietStart) && time.isBefore(quietEnd)
                : !time.isBefore(quietStart) || time.isBefore(quietEnd);
    }

    public void bumpTokenVersion() {
        this.tokenVersion++;
    }
}
