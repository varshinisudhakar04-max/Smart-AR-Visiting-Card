package com.smartar.visitingcard.ocr;

import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.InputValidator;

/**
 * Evaluates completeness and confidence of ML Kit OCR extraction so uncertain or partial
 * results are surfaced clearly to the user for review and editing before AR tracking or saving.
 */
public final class OcrConfidenceEvaluator {

    public static final class Evaluation {
        private final boolean hasReadableText;
        private final boolean uncertain;
        private final int extractedFieldCount;
        private final String statusMessage;

        public Evaluation(boolean hasReadableText, boolean uncertain, int extractedFieldCount, String statusMessage) {
            this.hasReadableText = hasReadableText;
            this.uncertain = uncertain;
            this.extractedFieldCount = extractedFieldCount;
            this.statusMessage = statusMessage;
        }

        public boolean hasReadableText() {
            return hasReadableText;
        }

        public boolean isUncertain() {
            return uncertain;
        }

        public int getExtractedFieldCount() {
            return extractedFieldCount;
        }

        public String getStatusMessage() {
            return statusMessage;
        }
    }

    private OcrConfidenceEvaluator() {
    }

    public static Evaluation evaluate(VisitingCard card, String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new Evaluation(
                    false,
                    true,
                    0,
                    "No readable text detected. Improve lighting, hold steady, or enter details manually."
            );
        }

        if (card == null) {
            return new Evaluation(true, true, 0, "Text detected, but contact fields could not be structured. Please review.");
        }

        int fields = 0;
        boolean hasName = !card.getFullName().isEmpty();
        boolean hasCompany = !card.getCompanyName().isEmpty();
        boolean hasDesignation = !card.getDesignation().isEmpty();
        boolean hasValidPhone = InputValidator.isValidPhone(card.getPhoneNumber());
        boolean hasValidEmail = InputValidator.isValidEmail(card.getEmail());
        boolean hasValidWeb = InputValidator.isValidWebsite(card.getWebsite());

        if (hasName) fields++;
        if (hasCompany) fields++;
        if (hasDesignation) fields++;
        if (hasValidPhone) fields++;
        if (hasValidEmail) fields++;
        if (hasValidWeb) fields++;

        boolean hasContactChannel = hasValidPhone || hasValidEmail || hasValidWeb;
        boolean uncertain = !hasName || !hasContactChannel || fields < 3;

        if (uncertain) {
            return new Evaluation(
                    true,
                    true,
                    fields,
                    "OCR extracted " + fields + " field(s) with uncertainty. Please verify or fill missing details before tracking."
            );
        }

        return new Evaluation(
                true,
                false,
                fields,
                "OCR extracted " + fields + " contact fields cleanly. Review and confirm to anchor in AR."
        );
    }
}
