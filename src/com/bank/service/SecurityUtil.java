package com.bank.service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;

/**
 * Utility class for cryptographic hashing (PBKDF2-HMAC-SHA256 + legacy SHA-256),
 * secure session token generation, and input validations.
 */
public class SecurityUtil {

    private static final int PBKDF2_ITERATIONS = 65536;
    private static final int PBKDF2_KEY_LENGTH = 256;
    private static final int SALT_BYTES = 16;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Compute salted PBKDF2-HMAC-SHA256 hash for PIN or password.
     * Format: PBKDF2$iterations$base64Salt$base64Hash
     */
    public static String hashPin(String rawPin) {
        if (rawPin == null) {
            throw new IllegalArgumentException("PIN cannot be null");
        }
        byte[] salt = new byte[SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        byte[] hash = pbkdf2(rawPin.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_LENGTH);
        return "PBKDF2$" + PBKDF2_ITERATIONS + "$"
                + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(hash);
    }

    private static byte[] pbkdf2(char[] pin, byte[] salt, int iterations, int keyLength) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin, salt, iterations, keyLength);
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return skf.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new RuntimeException("PBKDF2WithHmacSHA256 algorithm not available", e);
        }
    }

    /**
     * Legacy SHA-256 hex hash helper for backward compatibility with older stored accounts.
     */
    public static String legacySha256(String rawPin) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encodedHash = digest.digest(rawPin.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : encodedHash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * Verify raw PIN against stored hash (supports both PBKDF2 and legacy SHA-256)
     * using constant-time comparison to prevent timing attacks.
     */
    public static boolean verifyPin(String rawPin, String storedHash) {
        if (rawPin == null || storedHash == null || storedHash.isEmpty()) {
            return false;
        }
        if (storedHash.startsWith("PBKDF2$")) {
            String[] parts = storedHash.split("\\$");
            if (parts.length != 4) {
                return false;
            }
            try {
                int iterations = Integer.parseInt(parts[1]);
                byte[] salt = Base64.getDecoder().decode(parts[2]);
                byte[] expectedHash = Base64.getDecoder().decode(parts[3]);
                byte[] actualHash = pbkdf2(rawPin.toCharArray(), salt, iterations, expectedHash.length * 8);
                return MessageDigest.isEqual(actualHash, expectedHash);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        byte[] expected = storedHash.toLowerCase().getBytes(StandardCharsets.UTF_8);
        byte[] actual = legacySha256(rawPin).toLowerCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actual, expected);
    }

    /**
     * Checks if stored hash is a legacy unsalted SHA-256 hash that should be upgraded on login.
     */
    public static boolean isLegacyHash(String storedHash) {
        return storedHash != null && !storedHash.startsWith("PBKDF2$");
    }

    /**
     * Generates a cryptographically secure random session token.
     */
    public static String generateSessionToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * Validates whether a PIN consists of exactly 8 digits.
     */
    public static boolean isValidPinFormat(String pin) {
        return pin != null && pin.matches("\\d{8}");
    }

    /**
     * Formats amounts as standard currency string: LKR 1,500.00
     */
    public static String formatCurrency(double amount) {
        return String.format("LKR %,.2f", amount);
    }
}
