package com.smartar.visitingcard;

import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.ocr.CardParser;
import com.smartar.visitingcard.util.InputValidator;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CardParserTest {

    @Test
    public void parseStandardVisitingCard_extractsAllFields() {
        String sampleOcr = ""
                + "Aarav Mehta\n"
                + "Senior Solutions Architect\n"
                + "NovaPulse Technologies Pvt. Ltd.\n"
                + "M: +91 98765 43210\n"
                + "WhatsApp: +91 98765 43210\n"
                + "aarav.mehta@novapulse.io\n"
                + "www.novapulse.io\n"
                + "4th Floor, Orion Tech Park, MG Road, Bengaluru 560001\n"
                + "linkedin.com/in/aaravmehta\n"
                + "IG: @aarav.tech\n"
                + "fb.com/novapulsetech";

        VisitingCard card = CardParser.parse(sampleOcr);

        assertEquals("Aarav Mehta", card.getFullName());
        assertEquals("Senior Solutions Architect", card.getDesignation());
        assertEquals("NovaPulse Technologies Pvt. Ltd.", card.getCompanyName());
        assertEquals("+91 98765 43210", card.getPhoneNumber());
        assertEquals("aarav.mehta@novapulse.io", card.getEmail());
        assertEquals("https://www.novapulse.io", card.getWebsite());
        assertTrue(card.getOfficeAddress().contains("Orion Tech Park"));
        assertEquals("https://linkedin.com/in/aaravmehta", card.getLinkedin());
        assertEquals("https://www.instagram.com/aarav.tech", card.getInstagram());
        assertEquals("https://fb.com/novapulsetech", card.getFacebook());
        assertEquals("+91 98765 43210", card.getWhatsapp());
    }

    @Test
    public void parseEmptyOcr_returnsEmptyCard() {
        VisitingCard card = CardParser.parse("   \n  ");
        assertFalse(card.hasAnyStructuredData());
    }

    @Test
    public void validators_rejectInvalidAndAcceptValidInputs() {
        assertTrue(InputValidator.isValidEmail("priya.sharma@vertexlabs.com"));
        assertFalse(InputValidator.isValidEmail("not-an-email"));

        assertTrue(InputValidator.isValidPhone("+1 (415) 555-0192"));
        assertFalse(InputValidator.isValidPhone("123"));

        assertTrue(InputValidator.isValidWebsite("vertexlabs.ai"));
        assertEquals("https://vertexlabs.ai", InputValidator.normalizeWebsiteUrl("vertexlabs.ai"));
        assertFalse(InputValidator.isValidWebsite("user@vertexlabs.ai"));
    }
}
