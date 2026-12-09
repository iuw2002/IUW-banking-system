package com.bank.service;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Generates and validates 6-digit One-Time Passwords (OTP) for Phone (SMS) and Email verification.
 */
public class OtpService {
    public static final long OTP_TTL_MS = 120_000L; // 2 minutes
    public static final int MAX_OTP_ATTEMPTS = 3;

    private static final SecureRandom RANDOM = new SecureRandom();
    private final Map<String, OtpChallenge> challenges = new ConcurrentHashMap<>();
    private final File inboxLogFile;

    public enum VerifyStatus {
        VALID,
        INVALID,
        EXPIRED,
        TOO_MANY_ATTEMPTS,
        NOT_FOUND
    }

    public static class OtpChallenge {
        public final String challengeId;
        public final String purpose;
        public final String identifier;
        public final String channel;
        public final String maskedDestination;
        public final String rawCode;
        public final long expiresAtMillis;
        public int attemptsLeft;

        OtpChallenge(String challengeId, String purpose, String identifier, String channel,
                     String maskedDestination, String rawCode, long expiresAtMillis) {
            this.challengeId = challengeId;
            this.purpose = purpose;
            this.identifier = identifier;
            this.channel = channel;
            this.maskedDestination = maskedDestination;
            this.rawCode = rawCode;
            this.expiresAtMillis = expiresAtMillis;
            this.attemptsLeft = MAX_OTP_ATTEMPTS;
        }
    }

    public OtpService(String inboxLogPath) {
        this.inboxLogFile = new File(inboxLogPath);
        File parent = inboxLogFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
    }

    public OtpChallenge createChallenge(String purpose, String identifier, String channel, String rawDestination) {
        String normalizedChannel = "EMAIL".equalsIgnoreCase(channel) ? "EMAIL" : "PHONE";
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        String challengeId = UUID.randomUUID().toString();
        String masked = maskDestination(normalizedChannel, rawDestination);
        long expiresAt = System.currentTimeMillis() + OTP_TTL_MS;

        OtpChallenge challenge = new OtpChallenge(
                challengeId, purpose, identifier, normalizedChannel, masked, code, expiresAt
        );
        challenges.put(challengeId, challenge);
        dispatchLocalNotification(challenge, rawDestination);
        return challenge;
    }

    public synchronized VerifyStatus verifyChallenge(String challengeId, String expectedIdentifier, String inputCode) {
        if (challengeId == null || inputCode == null) {
            return VerifyStatus.NOT_FOUND;
        }
        OtpChallenge ch = challenges.get(challengeId.trim());
        if (ch == null) {
            return VerifyStatus.NOT_FOUND;
        }
        if (expectedIdentifier != null && !expectedIdentifier.equals(ch.identifier)) {
            return VerifyStatus.NOT_FOUND;
        }
        if (System.currentTimeMillis() > ch.expiresAtMillis) {
            challenges.remove(challengeId);
            return VerifyStatus.EXPIRED;
        }
        if (ch.attemptsLeft <= 0) {
            challenges.remove(challengeId);
            return VerifyStatus.TOO_MANY_ATTEMPTS;
        }

        byte[] expectedBytes = ch.rawCode.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = inputCode.trim().getBytes(StandardCharsets.UTF_8);
        if (MessageDigest.isEqual(expectedBytes, actualBytes)) {
            challenges.remove(challengeId);
            return VerifyStatus.VALID;
        }

        ch.attemptsLeft--;
        if (ch.attemptsLeft <= 0) {
            challenges.remove(challengeId);
            return VerifyStatus.TOO_MANY_ATTEMPTS;
        }
        return VerifyStatus.INVALID;
    }

    public OtpChallenge getChallenge(String challengeId) {
        return challengeId == null ? null : challenges.get(challengeId.trim());
    }

    public static String maskDestination(String channel, String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "Registered Contact";
        }
        String val = raw.trim();
        if ("EMAIL".equalsIgnoreCase(channel) && val.contains("@")) {
            int at = val.indexOf('@');
            String local = val.substring(0, at);
            String domain = val.substring(at);
            String prefix = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
            return prefix + "••••" + domain;
        }
        if (val.length() >= 6) {
            return val.substring(0, 3) + "••••" + val.substring(val.length() - 3);
        }
        return "••••" + val.substring(Math.max(0, val.length() - 2));
    }

    private synchronized void dispatchLocalNotification(OtpChallenge ch, String rawDestination) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String channelLabel = "EMAIL".equals(ch.channel) ? "EMAIL" : "SMS";
        String logLine = String.format("[%s] [%s OTP -> %s (%s)] Code: %s | Purpose: %s",
                ts, channelLabel, ch.maskedDestination, rawDestination, ch.rawCode, ch.purpose);
        System.out.println(">> " + logLine);

        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(inboxLogFile, true), StandardCharsets.UTF_8))) {
            out.println(logLine);
        } catch (Exception ignored) {}
    }
}
