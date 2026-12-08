package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * Rules a new password must pass, following NIST 800-63B: length matters, composition rules do not,
 * and obviously guessable passwords are refused.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON = Set.of(
            "1234567890", "12345678910", "123456789a", "0123456789", "0987654321", "1q2w3e4r5t",
            "1qaz2wsx3edc", "qwertyuiop", "qwerty12345", "qwerty123456", "password12", "password123",
            "password1234", "passw0rd123", "iloveyou123", "letmein1234", "welcome123", "welcome1234",
            "admin12345", "administrator", "abcdefghij", "abc1234567", "aaaaaaaaaa", "1111111111",
            "0000000000", "changeme123", "football123", "sunshine123", "princess123", "superman123",
            "asdfghjkl1", "asdfghjkl;", "zxcvbnm123", "monkey12345", "dragon12345", "master12345");

    public void validate(String password, String username, String email) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new BadRequestException("Password must be at least " + MIN_LENGTH + " characters long");
        }
        if (password.length() > MAX_LENGTH) {
            throw new BadRequestException("Password must not exceed " + MAX_LENGTH + " characters");
        }

        String lower = password.toLowerCase(Locale.ROOT);

        if (COMMON.contains(lower) || lower.chars().distinct().count() < 4) {
            throw new BadRequestException("That password is too easy to guess. Choose a less common one");
        }
        if (username != null && username.length() >= 3 && lower.contains(username.toLowerCase(Locale.ROOT))) {
            throw new BadRequestException("Password must not contain your username");
        }
        if (email != null) {
            String localPart = email.toLowerCase(Locale.ROOT).split("@")[0];
            if (localPart.length() >= 4 && lower.contains(localPart)) {
                throw new BadRequestException("Password must not contain your email address");
            }
        }
    }
}
