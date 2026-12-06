package com.smartar.visitingcard;

import com.smartar.visitingcard.ar.RegisteredCardRegistry;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.InputValidator;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class RegisteredCardRegistryTest {

    @Test
    public void alexJohnsonRegisteredCard_containsExpectedDetails() {
        VisitingCard card = RegisteredCardRegistry.getCardForImageName(RegisteredCardRegistry.SAMPLE_IMAGE_NAME);

        assertEquals(RegisteredCardRegistry.SAMPLE_IMAGE_NAME, card.getUniqueId());
        assertTrue(card.isSampleTarget());
        assertEquals("Alex Johnson", card.getFullName());
        assertEquals("Tech Solutions", card.getCompanyName());
        assertEquals("Software Developer", card.getDesignation());
        assertEquals("+1 555 010 1234", card.getPhoneNumber());
        assertEquals("alex@example.com", card.getEmail());
        assertEquals("https://example.com/", card.getWebsite());
        assertEquals("https://instagram.com/", card.getInstagram());
        assertEquals("https://linkedin.com/", card.getLinkedin());
        assertEquals("https://facebook.com/", card.getFacebook());
        assertEquals("+1 555 010 1234", card.getWhatsapp());

        assertTrue(InputValidator.isValidPhone(card.getPhoneNumber()));
        assertTrue(InputValidator.isValidEmail(card.getEmail()));
        assertTrue(InputValidator.isValidWebsite(card.getWebsite()));
    }

    @Test
    public void generateUniqueCardId_producesDistinctNonEmptyIds() {
        String id1 = CardDatabaseHelper.generateUniqueCardId();
        String id2 = CardDatabaseHelper.generateUniqueCardId();
        assertTrue(id1.startsWith("card_"));
        assertTrue(id2.startsWith("card_"));
        assertNotEquals(id1, id2);
    }
}
