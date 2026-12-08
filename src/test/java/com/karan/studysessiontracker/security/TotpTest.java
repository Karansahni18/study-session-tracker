package com.karan.studysessiontracker.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TotpTest {

    /** The shared secret used by the test vectors in RFC 6238, appendix B. */
    private static final String RFC_SECRET = Totp.encodeBase32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    @Test
    void code_matchesThePublishedRfc6238Vectors() {
        assertEquals("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", RFC_SECRET);
        // The RFC lists eight-digit codes; a six-digit code is their last six digits.
        assertEquals("287082", Totp.code(RFC_SECRET, 59 / 30));
        assertEquals("081804", Totp.code(RFC_SECRET, 1111111109L / 30));
        assertEquals("005924", Totp.code(RFC_SECRET, 1234567890L / 30));
        assertEquals("279037", Totp.code(RFC_SECRET, 2000000000L / 30));
    }

    @Test
    void verify_acceptsTheCurrentCodeAndItsNeighbours_butNothingFurtherAway() {
        long now = 1_700_000_000L;
        long step = now / 30;

        assertEquals(step, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step), now, null));
        assertEquals(step - 1, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step - 1), now, null));
        assertEquals(step + 1, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step + 1), now, null));
        assertEquals(-1, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step - 2), now, null));
        assertEquals(-1, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step + 5), now, null));
    }

    @Test
    void verify_refusesACodeThatWasAlreadyUsed_andAnythingMalformed() {
        long now = 1_700_000_000L;
        long step = now / 30;
        String code = Totp.code(RFC_SECRET, step);

        assertEquals(-1, Totp.verify(RFC_SECRET, code, now, step));
        assertEquals(-1, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step - 1), now, step));
        assertEquals(step + 1, Totp.verify(RFC_SECRET, Totp.code(RFC_SECRET, step + 1), now, step));

        assertEquals(-1, Totp.verify(RFC_SECRET, null, now, null));
        assertEquals(-1, Totp.verify(RFC_SECRET, "12345", now, null));
        assertEquals(-1, Totp.verify(RFC_SECRET, "abcdef", now, null));
    }

    @Test
    void base32_roundTrips_andNewSecretsAre160Bits() {
        byte[] bytes = {0, 1, 2, (byte) 0xff, (byte) 0x80, 42, 7};
        assertArrayEquals(bytes, Totp.decodeBase32(Totp.encodeBase32(bytes)));

        String secret = Totp.newSecret();
        assertEquals(32, secret.length());
        assertEquals(20, Totp.decodeBase32(secret).length);
        assertTrue(Totp.otpauthUri("Study Session Tracker", "a@b.com", secret).startsWith(
                "otpauth://totp/Study%20Session%20Tracker%3Aa%40b.com?secret=" + secret));
    }
}
