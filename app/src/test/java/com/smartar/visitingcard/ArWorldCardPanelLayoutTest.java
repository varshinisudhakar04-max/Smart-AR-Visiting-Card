package com.smartar.visitingcard;

import com.smartar.visitingcard.ar.ArWorldCardPanel;
import com.smartar.visitingcard.ar.RegisteredCardRegistry;
import com.smartar.visitingcard.model.VisitingCard;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ArWorldCardPanelLayoutTest {

    @Test
    public void fullCard_buildsAllSixNonOverlappingFloatingLabelsAroundCard() {
        VisitingCard card = RegisteredCardRegistry.createAlexJohnsonCard();
        float extentX = 0.089f;
        float extentZ = 0.051f;

        List<ArWorldCardPanel.FloatingLabelSpec> labels =
                ArWorldCardPanel.buildLabelLayout(card, extentX, extentZ);

        assertEquals(6, labels.size());

        boolean hasPhoneCall = false;
        boolean hasEmailMail = false;
        boolean hasWebsiteOpen = false;
        boolean hasSocial = false;

        float cardHalfX = extentX * 0.5f;
        float cardHalfZ = extentZ * 0.5f;

        for (int i = 0; i < labels.size(); i++) {
            ArWorldCardPanel.FloatingLabelSpec a = labels.get(i);
            if ("PHONE".equals(a.tag)) {
                assertEquals(ArWorldCardPanel.PanelAction.CALL, a.action);
                hasPhoneCall = true;
            } else if ("EMAIL".equals(a.tag)) {
                assertEquals(ArWorldCardPanel.PanelAction.EMAIL, a.action);
                hasEmailMail = true;
            } else if ("WEBSITE".equals(a.tag)) {
                assertEquals(ArWorldCardPanel.PanelAction.WEBSITE, a.action);
                hasWebsiteOpen = true;
            } else if ("SOCIAL".equals(a.tag)) {
                assertEquals(ArWorldCardPanel.PanelAction.SOCIAL_PRIMARY, a.action);
                hasSocial = true;
            }

            // Ensure floating label does not cover the physical visiting card center footprint
            float aMinX = a.centerX - a.widthMeters * 0.5f;
            float aMaxX = a.centerX + a.widthMeters * 0.5f;
            float aMinZ = a.centerZ - a.heightMeters * 0.5f;
            float aMaxZ = a.centerZ + a.heightMeters * 0.5f;

            boolean overlapsCard = aMinX < cardHalfX && aMaxX > -cardHalfX
                    && aMinZ < cardHalfZ && aMaxZ > -cardHalfZ;
            assertFalse("Label " + a.tag + " should float around card, not cover it", overlapsCard);

            // Ensure labels do not overlap one another
            for (int j = i + 1; j < labels.size(); j++) {
                ArWorldCardPanel.FloatingLabelSpec b = labels.get(j);
                float bMinX = b.centerX - b.widthMeters * 0.5f;
                float bMaxX = b.centerX + b.widthMeters * 0.5f;
                float bMinZ = b.centerZ - b.heightMeters * 0.5f;
                float bMaxZ = b.centerZ + b.heightMeters * 0.5f;

                boolean overlapsOther = aMinX < bMaxX && aMaxX > bMinX
                        && aMinZ < bMaxZ && aMaxZ > bMinZ;
                assertFalse("Labels " + a.tag + " and " + b.tag + " must not overlap", overlapsOther);
            }
        }

        assertTrue(hasPhoneCall);
        assertTrue(hasEmailMail);
        assertTrue(hasWebsiteOpen);
        assertTrue(hasSocial);
    }

    @Test
    public void partialCard_omitsMissingFieldsCleanly() {
        VisitingCard card = new VisitingCard();
        card.setFullName("Jordan Lee");
        card.setPhoneNumber("+1 555 234 5678");

        List<ArWorldCardPanel.FloatingLabelSpec> labels =
                ArWorldCardPanel.buildLabelLayout(card, 0.089f, 0.051f);

        // Expect NAME, PHONE, and SOCIAL (because WhatsApp falls back to phone number)
        assertEquals(3, labels.size());
    }
}
