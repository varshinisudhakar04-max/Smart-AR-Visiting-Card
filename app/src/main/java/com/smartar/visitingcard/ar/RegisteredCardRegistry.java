package com.smartar.visitingcard.ar;

import com.smartar.visitingcard.model.VisitingCard;

/**
 * Maps registered ARCore Augmented Image names to their structured VisitingCard contact profiles.
 */
public final class RegisteredCardRegistry {

    public static final String SAMPLE_IMAGE_NAME = "alex_johnson_card";
    public static final String SAMPLE_IMAGE_ASSET_PATH = "cards/alex_johnson_card.png";
    public static final float SAMPLE_CARD_PHYSICAL_WIDTH_METERS = 0.089f; // Standard 8.9 cm business card

    private RegisteredCardRegistry() {
    }

    public static VisitingCard createAlexJohnsonCard() {
        VisitingCard card = new VisitingCard();
        card.setUniqueId(SAMPLE_IMAGE_NAME);
        card.setFullName("Alex Johnson");
        card.setCompanyName("Tech Solutions");
        card.setDesignation("Software Developer");
        card.setPhoneNumber("+1 555 010 1234");
        card.setEmail("alex@example.com");
        card.setWebsite("https://example.com/");
        card.setInstagram("https://instagram.com/");
        card.setLinkedin("https://linkedin.com/");
        card.setFacebook("https://facebook.com/");
        card.setWhatsapp("+1 555 010 1234");
        card.setOfficeAddress("Tech Solutions Innovation Center");
        card.setImagePath("asset://" + SAMPLE_IMAGE_ASSET_PATH);
        card.setPhysicalWidthMeters(SAMPLE_CARD_PHYSICAL_WIDTH_METERS);
        card.setSampleTarget(true);
        return card;
    }

    public static VisitingCard getCardForImageName(String imageName) {
        if (SAMPLE_IMAGE_NAME.equals(imageName)) {
            return createAlexJohnsonCard();
        }
        return createAlexJohnsonCard();
    }
}
