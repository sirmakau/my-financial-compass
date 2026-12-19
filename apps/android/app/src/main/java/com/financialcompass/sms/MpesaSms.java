package com.financialcompass.sms;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure helpers for M-Pesa SMS: sender filtering, transaction-code parsing and
 * the unique work name used to queue a message.
 *
 * <p>No Android types are referenced so this can be unit tested on the JVM. The
 * code extraction rule mirrors the server's, which is the implementation that
 * actually deduplicates the inbox.
 */
public final class MpesaSms {

    private static final Pattern LEADING = Pattern.compile("^\\s*([A-Z0-9]{8,12})\\b");
    private static final Pattern LABELLED =
            Pattern.compile("(?:TRANSACTION\\s+CODE|MPESA\\s+CODE|M-PESA\\s+CODE|CODE)\\s*[:#]?\\s*([A-Z0-9]{8,12})\\b");
    private static final Pattern STANDALONE = Pattern.compile("\\b([A-Z0-9]{10})\\b");

    private MpesaSms() {}

    /**
     * Only the Safaricom M-Pesa sender is accepted. Substring matching is
     * deliberately avoided so that a sender such as "MPESA_FRAUD" is rejected.
     */
    public static boolean isMpesaSender(String sender) {
        if (sender == null) return false;
        String normalized = sender.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        return normalized.equals("MPESA");
    }

    /** M-Pesa transaction code, or null when the text does not contain one. */
    public static String transactionCode(String body) {
        if (body == null || body.isEmpty()) return null;
        String text = body.toUpperCase(Locale.ROOT);

        Matcher leading = LEADING.matcher(text);
        if (leading.find() && looksLikeCode(leading.group(1))) {
            return leading.group(1);
        }

        Matcher labelled = LABELLED.matcher(text);
        if (labelled.find() && looksLikeCode(labelled.group(1))) {
            return labelled.group(1);
        }

        Matcher standalone = STANDALONE.matcher(text);
        while (standalone.find()) {
            if (looksLikeCode(standalone.group(1))) {
                return standalone.group(1);
            }
        }

        return null;
    }

    /** A code is exactly ten alphanumerics mixing letters and digits. */
    private static boolean looksLikeCode(String token) {
        if (token.length() != 10) return false;
        boolean letter = false;
        boolean digit = false;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c >= 'A' && c <= 'Z') letter = true;
            else if (c >= '0' && c <= '9') digit = true;
            else return false;
        }
        if (!letter || !digit) return false;
        return !token.equals("KSH") && !token.equals("KES")
                && !token.equals("MPESA") && !token.equals("FULIZA");
    }

    /**
     * Stable work name for a message: the transaction code when one is present,
     * otherwise a digest of the text. WorkManager keeps a single pending job per
     * name, which is what makes a repeated delivery a no-op.
     */
    public static String workName(String code, String body) {
        String identity = code != null && !code.isEmpty() ? code : digest(body);
        return "mpesa-sms-" + identity;
    }

    private static String digest(String body) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] hash = sha1.digest((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-1 is always present on Android; fall back to the text length.
            return "len" + (body == null ? 0 : body.length());
        }
    }
}
