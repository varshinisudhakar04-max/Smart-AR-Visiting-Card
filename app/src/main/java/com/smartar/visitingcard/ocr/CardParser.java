package com.smartar.visitingcard.ocr;

import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.InputValidator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts structured visiting-card fields from raw ML Kit OCR output using regex and layout heuristics.
 */
public final class CardParser {

    private static final Pattern EMAIL_FINDER = Pattern.compile(
            "[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}"
    );

    private static final Pattern URL_FINDER = Pattern.compile(
            "(?i)\\b((?:https?://)?(?:www\\.)?[a-z0-9\\-]+(?:\\.[a-z0-9\\-]+)+(?:/[a-z0-9._~:/?#\\[\\]@!$&'()*+,;=%\\-]*)?)\\b"
    );

    private static final Pattern PHONE_FINDER = Pattern.compile(
            "(?:\\+?\\d{1,4}[\\s.\\-]?)?(?:\\(?\\d{2,5}\\)?[\\s.\\-]?)?\\d{3,5}[\\s.\\-]?\\d{3,5}"
    );

    private static final Pattern LINKEDIN_FINDER = Pattern.compile(
            "(?i)(?:https?://)?(?:www\\.)?linkedin\\.com/(?:in|company)/[A-Za-z0-9_.\\-/]+"
    );

    private static final Pattern INSTAGRAM_FINDER = Pattern.compile(
            "(?i)(?:https?://)?(?:www\\.)?(?:instagram\\.com|instagr\\.am)/[A-Za-z0-9_.\\-]+"
    );

    private static final Pattern FACEBOOK_FINDER = Pattern.compile(
            "(?i)(?:https?://)?(?:www\\.)?(?:facebook\\.com|fb\\.com)/[A-Za-z0-9_.\\-/]+"
    );

    private static final Pattern WHATSAPP_URL_FINDER = Pattern.compile(
            "(?i)(?:https?://)?(?:wa\\.me|api\\.whatsapp\\.com/send\\?phone=)[0-9+]+"
    );

    private static final List<String> DESIGNATION_KEYWORDS = Arrays.asList(
            "ceo", "cto", "cfo", "coo", "cmo", "cio", "founder", "co-founder", "cofounder",
            "director", "managing director", "manager", "assistant manager", "project manager",
            "product manager", "engineer", "software engineer", "developer", "architect",
            "consultant", "designer", "ui/ux", "analyst", "team lead", "tech lead", "lead",
            "head of", "president", "vice president", "vp", "partner", "executive",
            "specialist", "coordinator", "officer", "professor", "lecturer", "doctor", "dr.",
            "advocate", "chartered accountant", "intern", "sales", "marketing", "hr",
            "human resources", "business development", "proprietor", "owner", "representative"
    );

    private static final List<String> COMPANY_KEYWORDS = Arrays.asList(
            "pvt", "ltd", "limited", "llc", "inc", "corp", "corporation", "solutions",
            "technologies", "technology", "tech", "systems", "services", "labs", "studio",
            "studios", "enterprises", "enterprise", "consulting", "consultancy", "group",
            "global", "digital", "software", "infotech", "works", "agency", "associates",
            "ventures", "industries", "innovations", "media", "logistics", "builders",
            "academy", "institute", "university", "college", "hospital", "clinic", "bank"
    );

    private static final List<String> ADDRESS_KEYWORDS = Arrays.asList(
            "floor", "flr", "suite", "ste", "bldg", "building", "tower", "towers", "park",
            "road", "rd", "street", "st.", "avenue", "ave", "lane", "sector", "phase",
            "block", "plot", "nagar", "layout", "colony", "complex", "plaza", "mall",
            "wing", "opp", "opposite", "near", "circle", "cross", "main", "pin", "pincode",
            "zip", "dist", "district", "state", "india", "usa", "uk", "bengaluru", "bangalore",
            "mumbai", "delhi", "hyderabad", "chennai", "pune", "kolkata", "ahmedabad",
            "noida", "gurgaon", "gurugram", "jaipur", "kochi", "chandigarh"
    );

    private CardParser() {
    }

    /**
     * Parses raw OCR text into a VisitingCard object.
     */
    public static VisitingCard parse(String rawText) {
        VisitingCard card = new VisitingCard();
        if (rawText == null || rawText.trim().isEmpty()) {
            return card;
        }
        card.setRawOcrText(rawText.trim());

        String[] rawLines = rawText.split("\\r?\\n");
        List<String> lines = new ArrayList<>();
        for (String line : rawLines) {
            String cleaned = cleanLine(line);
            if (!cleaned.isEmpty()) {
                lines.add(cleaned);
            }
        }

        List<String> addressCandidates = new ArrayList<>();
        List<String> generalCandidates = new ArrayList<>();
        Set<String> detectedPhones = new LinkedHashSet<>();

        for (String line : lines) {
            String lower = line.toLowerCase(Locale.ROOT);
            boolean lineConsumed = false;

            // 1. Extract Email(s)
            Matcher emailMatcher = EMAIL_FINDER.matcher(line);
            while (emailMatcher.find()) {
                String candidate = trimTrailingPunctuation(emailMatcher.group());
                if (card.getEmail().isEmpty() && InputValidator.isValidEmail(candidate)) {
                    card.setEmail(candidate.toLowerCase(Locale.ROOT));
                }
                lineConsumed = true;
            }

            // 2. Extract Social Links (URLs or labeled handles)
            if (extractSocialFromLine(line, lower, card)) {
                lineConsumed = true;
            }

            // 3. Extract Website URLs (excluding email domains and social platforms)
            Matcher urlMatcher = URL_FINDER.matcher(line);
            while (urlMatcher.find()) {
                String candidate = trimTrailingPunctuation(urlMatcher.group(1));
                String candLower = candidate.toLowerCase(Locale.ROOT);
                if (isEmailPart(line, candidate) || isSocialDomain(candLower)) {
                    continue;
                }
                if (looksLikeWebsite(candLower) && InputValidator.isValidWebsite(candidate)) {
                    if (card.getWebsite().isEmpty()) {
                        card.setWebsite(InputValidator.normalizeWebsiteUrl(candidate));
                    }
                    lineConsumed = true;
                }
            }

            // 4. Extract Phone numbers (and explicit WhatsApp numbers)
            List<String> phonesInLine = extractPhonesFromLine(line);
            if (!phonesInLine.isEmpty()) {
                if (containsAny(lower, Arrays.asList("whatsapp", "whats app", "wa:", "w/a"))) {
                    if (card.getWhatsapp().isEmpty()) {
                        card.setWhatsapp(phonesInLine.get(0));
                    }
                }
                detectedPhones.addAll(phonesInLine);
                lineConsumed = true;
            }

            if (lineConsumed) {
                // Keep any leftover meaningful prefix only if it's an address line too
                if (looksLikeAddressLine(lower) && !containsEmailOrUrl(lower)) {
                    addressCandidates.add(stripPhoneTokens(line));
                }
                continue;
            }

            // 5. Classify remaining text lines: Address vs Designation vs Company vs Person Name
            if (looksLikeAddressLine(lower)) {
                addressCandidates.add(line);
            } else {
                generalCandidates.add(line);
            }
        }

        if (!detectedPhones.isEmpty()) {
            card.setPhoneNumber(detectedPhones.iterator().next());
        }

        if (!addressCandidates.isEmpty()) {
            card.setOfficeAddress(joinNonEmpty(addressCandidates, ", "));
        }

        classifyGeneralLines(generalCandidates, card);
        return card;
    }

    private static boolean extractSocialFromLine(String line, String lower, VisitingCard card) {
        boolean matched = false;

        Matcher liMatcher = LINKEDIN_FINDER.matcher(line);
        if (liMatcher.find()) {
            card.setLinkedin(InputValidator.normalizeSocialUrl(
                    trimTrailingPunctuation(liMatcher.group()), InputValidator.SocialPlatform.LINKEDIN));
            matched = true;
        } else if (lower.contains("linkedin")) {
            String handle = extractHandleAfterLabel(line, "linkedin");
            if (!handle.isEmpty()) {
                card.setLinkedin(InputValidator.normalizeSocialUrl(handle, InputValidator.SocialPlatform.LINKEDIN));
                matched = true;
            }
        }

        Matcher igMatcher = INSTAGRAM_FINDER.matcher(line);
        if (igMatcher.find()) {
            card.setInstagram(InputValidator.normalizeSocialUrl(
                    trimTrailingPunctuation(igMatcher.group()), InputValidator.SocialPlatform.INSTAGRAM));
            matched = true;
        } else if (lower.contains("instagram") || lower.startsWith("ig:") || lower.startsWith("ig ") || lower.contains("insta:")) {
            String handle = extractHandleAfterLabel(line, "instagram", "insta", "ig");
            if (!handle.isEmpty()) {
                card.setInstagram(InputValidator.normalizeSocialUrl(handle, InputValidator.SocialPlatform.INSTAGRAM));
                matched = true;
            }
        }

        Matcher fbMatcher = FACEBOOK_FINDER.matcher(line);
        if (fbMatcher.find()) {
            card.setFacebook(InputValidator.normalizeSocialUrl(
                    trimTrailingPunctuation(fbMatcher.group()), InputValidator.SocialPlatform.FACEBOOK));
            matched = true;
        } else if (lower.contains("facebook") || lower.startsWith("fb:") || lower.startsWith("fb ")) {
            String handle = extractHandleAfterLabel(line, "facebook", "fb");
            if (!handle.isEmpty()) {
                card.setFacebook(InputValidator.normalizeSocialUrl(handle, InputValidator.SocialPlatform.FACEBOOK));
                matched = true;
            }
        }

        Matcher waMatcher = WHATSAPP_URL_FINDER.matcher(line);
        if (waMatcher.find()) {
            card.setWhatsapp(InputValidator.normalizeSocialUrl(
                    trimTrailingPunctuation(waMatcher.group()), InputValidator.SocialPlatform.WHATSAPP));
            matched = true;
        }

        return matched;
    }

    private static void classifyGeneralLines(List<String> candidates, VisitingCard card) {
        List<String> unassigned = new ArrayList<>();

        for (String line : candidates) {
            String lower = line.toLowerCase(Locale.ROOT);
            // Skip stray labels
            if (lower.equals("call") || lower.equals("email") || lower.equals("web") || lower.equals("follow us")) {
                continue;
            }

            if (card.getDesignation().isEmpty() && containsKeywordBoundary(lower, DESIGNATION_KEYWORDS)) {
                card.setDesignation(line);
                continue;
            }

            if (card.getCompanyName().isEmpty() && containsKeywordBoundary(lower, COMPANY_KEYWORDS)) {
                card.setCompanyName(line);
                continue;
            }

            unassigned.add(line);
        }

        // First strong personal-name candidate among unassigned lines
        List<String> remaining = new ArrayList<>();
        for (String line : unassigned) {
            if (card.getFullName().isEmpty() && looksLikePersonName(line)) {
                card.setFullName(line);
            } else {
                remaining.add(line);
            }
        }

        // Fallback: if company still empty, pick the most prominent remaining line (not taglines)
        for (String line : remaining) {
            if (card.getCompanyName().isEmpty() && line.length() >= 2 && line.length() <= 45) {
                card.setCompanyName(line);
                break;
            }
        }

        // Fallback: if name still empty and we had no clear match, pick first clean short line distinct from company
        if (card.getFullName().isEmpty()) {
            for (String line : remaining) {
                if (!line.equals(card.getCompanyName()) && line.split("\\s+").length <= 5) {
                    card.setFullName(line);
                    break;
                }
            }
        }
    }

    private static List<String> extractPhonesFromLine(String line) {
        List<String> results = new ArrayList<>();
        Matcher matcher = PHONE_FINDER.matcher(line);
        while (matcher.find()) {
            String raw = matcher.group().trim();
            String digits = InputValidator.extractDigits(raw);
            // Require >= 8 digits (or >= 7 with explicit phone label) to avoid zip/pincode false positives
            boolean hasPhoneLabel = line.toLowerCase(Locale.ROOT).matches(".*\\b(ph|phone|mob|mobile|tel|call|cell|whatsapp|wa|m|t)\\b.*");
            if ((digits.length() >= 8 && digits.length() <= 15)
                    || (hasPhoneLabel && digits.length() >= 7 && digits.length() <= 15)) {
                // Reject 6-digit Indian/US zip codes or dates like 2024-2026
                if (!raw.matches("^\\d{4}[\\-/]\\d{4}$")) {
                    results.add(raw);
                }
            }
        }
        return results;
    }

    private static boolean looksLikeAddressLine(String lower) {
        if (containsKeywordBoundary(lower, ADDRESS_KEYWORDS)) {
            return true;
        }
        // Matches 6-digit Indian PIN codes (e.g. 560001) or 5-digit US ZIP with comma/state
        return lower.matches(".*,.*\\b\\d{5,6}\\b.*") || lower.matches(".*\\b\\d{3}\\s?\\d{3}\\b.*");
    }

    private static boolean looksLikePersonName(String line) {
        if (line.length() < 3 || line.length() > 40) {
            return false;
        }
        if (line.matches(".*\\d.*")) {
            return false;
        }
        String[] words = line.split("\\s+");
        if (words.length < 1 || words.length > 4) {
            return false;
        }
        // Avoid all-caps single brand words like "ACME" as person name when possible
        if (words.length == 1 && line.equals(line.toUpperCase(Locale.ROOT))) {
            return false;
        }
        for (String w : words) {
            if (!w.matches("^[A-Za-z.'\\-]+$")) {
                return false;
            }
        }
        return true;
    }

    private static boolean looksLikeWebsite(String lower) {
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) {
            return true;
        }
        return lower.matches("^[a-z0-9\\-]+\\.(com|in|org|net|io|co|ai|tech|edu|gov|biz|info|dev|app|co\\.in|org\\.in)(/.*)?$");
    }

    private static boolean isSocialDomain(String lower) {
        return lower.contains("linkedin.com")
                || lower.contains("instagram.com")
                || lower.contains("instagr.am")
                || lower.contains("facebook.com")
                || lower.contains("fb.com")
                || lower.contains("wa.me")
                || lower.contains("whatsapp.com");
    }

    private static boolean isEmailPart(String fullLine, String candidate) {
        int idx = fullLine.indexOf(candidate);
        return idx > 0 && fullLine.charAt(idx - 1) == '@';
    }

    private static boolean containsEmailOrUrl(String lower) {
        return lower.contains("@") || lower.contains("http") || lower.contains("www.");
    }

    private static String stripPhoneTokens(String line) {
        return PHONE_FINDER.matcher(line).replaceAll("").replaceAll("\\s{2,}", " ").trim();
    }

    private static String extractHandleAfterLabel(String line, String... labels) {
        String lower = line.toLowerCase(Locale.ROOT);
        for (String label : labels) {
            int idx = lower.indexOf(label);
            if (idx >= 0) {
                String tail = line.substring(idx + label.length()).replaceFirst("^[:\\s\\-/|]+", "").trim();
                if (!tail.isEmpty()) {
                    String[] parts = tail.split("\\s+");
                    return trimTrailingPunctuation(parts[0]);
                }
            }
        }
        return "";
    }

    private static boolean containsKeywordBoundary(String lower, List<String> keywords) {
        for (String kw : keywords) {
            String escaped = Pattern.quote(kw);
            if (Pattern.compile("(?i)(?:^|[^a-z0-9])" + escaped + "(?:$|[^a-z0-9])").matcher(lower).find()) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(String text, List<String> needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String cleanLine(String line) {
        if (line == null) {
            return "";
        }
        return line.replaceAll("[\\u2022|]+", " ").replaceAll("\\s{2,}", " ").trim();
    }

    private static String trimTrailingPunctuation(String token) {
        return token.replaceAll("[,;.)\\]]+$", "");
    }

    private static String joinNonEmpty(List<String> items, String delimiter) {
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            String trimmed = item == null ? "" : item.trim();
            if (!trimmed.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(delimiter);
                }
                sb.append(trimmed);
            }
        }
        return sb.toString();
    }
}
