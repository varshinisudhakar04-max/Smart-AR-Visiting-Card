package com.smartar.visitingcard.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure Java validation and normalization helpers for extracted and user-edited contact fields.
 */
public final class InputValidator {

    public enum SocialPlatform {
        INSTAGRAM,
        LINKEDIN,
        FACEBOOK,
        WHATSAPP
    }

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$"
    );

    private static final Pattern URL_PATTERN = Pattern.compile(
            "^(https?://)?([A-Za-z0-9\\-]+\\.)+[A-Za-z]{2,}(:[0-9]{1,5})?(/.*)?$"
    );

    private static final Pattern PHONE_CHAR_PATTERN = Pattern.compile("^[+()\\d\\s.\\-]{7,25}$");

    private InputValidator() {
    }

    public static boolean isValidEmail(String email) {
        if (email == null) {
            return false;
        }
        String trimmed = email.trim();
        return !trimmed.isEmpty() && EMAIL_PATTERN.matcher(trimmed).matches();
    }

    public static boolean isValidPhone(String phone) {
        if (phone == null) {
            return false;
        }
        String trimmed = phone.trim();
        if (trimmed.isEmpty() || !PHONE_CHAR_PATTERN.matcher(trimmed).matches()) {
            return false;
        }
        String digits = extractDigits(trimmed);
        return digits.length() >= 7 && digits.length() <= 15;
    }

    public static boolean isValidWebsite(String url) {
        if (url == null) {
            return false;
        }
        String trimmed = url.trim();
        if (trimmed.isEmpty() || trimmed.contains(" ") || trimmed.contains("@")) {
            return false;
        }
        return URL_PATTERN.matcher(trimmed).matches();
    }

    public static String normalizeWebsiteUrl(String url) {
        if (url == null) {
            return "";
        }
        String cleaned = url.trim().replaceAll("\\s+", "");
        if (cleaned.isEmpty()) {
            return "";
        }
        String lower = cleaned.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            cleaned = "https://" + cleaned;
        }
        return cleaned;
    }

    public static String normalizePhoneForDial(String phone) {
        if (phone == null) {
            return "";
        }
        String trimmed = phone.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (Character.isDigit(c) || (c == '+' && sb.length() == 0)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String extractDigits(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isDigit(c)) {
                digits.append(c);
            }
        }
        return digits.toString();
    }

    /**
     * Converts a handle, bare domain, phone number, or full URL into a launchable HTTPS link.
     */
    public static String normalizeSocialUrl(String rawValue, SocialPlatform platform) {
        if (rawValue == null) {
            return "";
        }
        String cleaned = rawValue.trim().replaceAll("\\s+", "");
        if (cleaned.isEmpty()) {
            return "";
        }
        String lower = cleaned.toLowerCase(Locale.ROOT);

        if (platform == SocialPlatform.WHATSAPP) {
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return cleaned;
            }
            if (lower.startsWith("wa.me/")) {
                return "https://" + cleaned;
            }
            String digits = extractDigits(cleaned);
            if (digits.length() == 10) {
                // Default 10-digit mobile without country code still works cleanly or can use country prefix if already included
                return "https://wa.me/" + digits;
            }
            if (digits.length() >= 7) {
                return "https://wa.me/" + digits;
            }
            return "";
        }

        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return cleaned;
        }

        if (cleaned.startsWith("@")) {
            cleaned = cleaned.substring(1);
        }

        switch (platform) {
            case INSTAGRAM:
                if (lower.contains("instagram.com") || lower.contains("instagr.am")) {
                    return "https://" + cleaned;
                }
                return "https://www.instagram.com/" + cleaned;

            case LINKEDIN:
                if (lower.contains("linkedin.com")) {
                    return "https://" + cleaned;
                }
                if (lower.startsWith("in/") || lower.startsWith("company/")) {
                    return "https://www.linkedin.com/" + cleaned;
                }
                return "https://www.linkedin.com/in/" + cleaned;

            case FACEBOOK:
                if (lower.contains("facebook.com") || lower.contains("fb.com")) {
                    return "https://" + cleaned;
                }
                return "https://www.facebook.com/" + cleaned;

            default:
                return normalizeWebsiteUrl(cleaned);
        }
    }
}
