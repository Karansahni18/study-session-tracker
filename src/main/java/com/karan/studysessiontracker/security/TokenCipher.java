package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.config.AppProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts secrets the app has to keep and later read back, such as a user's Spotify refresh token.
 * (Passwords are different: they are hashed, never encrypted.)
 * <p>
 * AES-256-GCM with a fresh random 96-bit nonce per value. GCM also authenticates, so a value that
 * was altered in the database fails to decrypt instead of yielding garbage.
 */
@Component
public class TokenCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String VERSION = "v1";

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    @Autowired
    public TokenCipher(AppProperties properties, @Value("${jwt.secret}") String jwtSecret) {
        this(properties.encryptionKey().isBlank() ? deriveKey(jwtSecret) : decodeKey(properties.encryptionKey()));
    }

    public TokenCipher(byte[] keyBytes) {
        if (keyBytes.length != 32) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY must be the base64 form of exactly 32 bytes");
        }
        this.key = new SecretKeySpec(keyBytes, "AES");
    }

    /** @return "v1:" followed by base64(nonce + ciphertext + tag) */
    public String encrypt(String plainText) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            byte[] packed = ByteBuffer.allocate(nonce.length + cipherText.length).put(nonce).put(cipherText).array();
            return VERSION + ":" + Base64.getEncoder().encodeToString(packed);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt the value", e);
        }
    }

    /** @throws IllegalArgumentException if the value was not produced with this key, or has been altered */
    public String decrypt(String encrypted) {
        try {
            if (encrypted == null || !encrypted.startsWith(VERSION + ":")) {
                throw new IllegalArgumentException("Not an encrypted value");
            }
            byte[] packed = Base64.getDecoder().decode(encrypted.substring(VERSION.length() + 1));
            if (packed.length <= NONCE_BYTES) {
                throw new IllegalArgumentException("Encrypted value is too short");
            }
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, packed, 0, NONCE_BYTES));
            return new String(cipher.doFinal(packed, NONCE_BYTES, packed.length - NONCE_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("The stored value could not be decrypted", e);
        }
    }

    private static byte[] decodeKey(String base64) {
        try {
            return Base64.getDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY is not valid base64", e);
        }
    }

    /** A separate key from the one that signs JWTs, derived from the same secret with a purpose label. */
    private static byte[] deriveKey(String secret) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(("studysessiontracker:token-encryption:v1:" + secret).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
