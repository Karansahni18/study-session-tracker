package com.karan.studysessiontracker.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TokenCipherTest {

    private static byte[] key(int fill) {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, (byte) fill);
        return key;
    }

    private final TokenCipher cipher = new TokenCipher(key(7));

    @Test
    void encrypt_thenDecrypt_returnsTheOriginal_andNeverShowsItInTheStoredForm() {
        String secret = "AQB-refresh-token-ünïcödé-123";

        String stored = cipher.encrypt(secret);

        assertFalse(stored.contains("refresh-token"));
        assertEquals(secret, cipher.decrypt(stored));
    }

    @Test
    void encryptingTheSameValueTwice_givesDifferentResults() {
        assertNotEquals(cipher.encrypt("same"), cipher.encrypt("same"));
    }

    @Test
    void aValueThatWasAltered_orMadeWithAnotherKey_isRejected() {
        String stored = cipher.encrypt("secret");

        byte[] raw = Base64.getDecoder().decode(stored.substring(3));
        raw[raw.length - 1] ^= 1;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(raw);

        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt(tampered));
        assertThrows(IllegalArgumentException.class, () -> new TokenCipher(key(8)).decrypt(stored));
        assertThrows(IllegalArgumentException.class, () -> cipher.decrypt("plain text"));
    }

    @Test
    void aKeyOfTheWrongLength_isRefusedAtStartUp() {
        assertThrows(IllegalStateException.class, () -> new TokenCipher(new byte[16]));
    }
}
