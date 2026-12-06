package com.smartar.visitingcard;

import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.ocr.CardParser;
import com.smartar.visitingcard.ocr.OcrConfidenceEvaluator;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OcrConfidenceEvaluatorTest {

    @Test
    public void completeArbitraryCard_isNotUncertain() {
        String raw = "Priya Nair\n"
                + "Product Designer\n"
                + "PixelCraft Studio\n"
                + "+91 98220 11223\n"
                + "priya@pixelcraft.io\n"
                + "www.pixelcraft.io";

        VisitingCard card = CardParser.parse(raw);
        OcrConfidenceEvaluator.Evaluation eval = OcrConfidenceEvaluator.evaluate(card, raw);

        assertTrue(eval.hasReadableText());
        assertFalse(eval.isUncertain());
        assertTrue(eval.getExtractedFieldCount() >= 4);
    }

    @Test
    public void incompleteOcr_flagsUncertainForEditableConfirmation() {
        String raw = "PixelCraft Studio\nDesign Team";
        VisitingCard card = CardParser.parse(raw);
        OcrConfidenceEvaluator.Evaluation eval = OcrConfidenceEvaluator.evaluate(card, raw);

        assertTrue(eval.hasReadableText());
        assertTrue(eval.isUncertain());
    }

    @Test
    public void blankOcr_reportsNoReadableText() {
        VisitingCard card = CardParser.parse("   \n ");
        OcrConfidenceEvaluator.Evaluation eval = OcrConfidenceEvaluator.evaluate(card, "   ");

        assertFalse(eval.hasReadableText());
        assertTrue(eval.isUncertain());
        assertEquals(0, eval.getExtractedFieldCount());
    }
}
