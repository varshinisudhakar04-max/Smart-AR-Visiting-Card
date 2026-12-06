# Sample Visiting Cards for Testing

## ARCore Augmented Images Target (Print or Display Full-Screen)

Use the registered visiting card image asset located at:
`sample_cards/alex_johnson_card.png` (also bundled in `app/src/main/assets/cards/alex_johnson_card.png`)

**Registered Details (Alex Johnson):**
- **Name:** Alex Johnson
- **Company:** Tech Solutions
- **Designation:** Software Developer
- **Phone / WhatsApp:** +1 555 010 1234
- **Email:** alex@example.com
- **Website:** https://example.com/
- **Instagram:** https://instagram.com/
- **LinkedIn:** https://linkedin.com/
- **Facebook:** https://facebook.com/

**How to Test ARCore Augmented Images Tracking:**
1. Print `sample_cards/alex_johnson_card.png` at ~8.9 cm × 5.1 cm (standard business card size) on matte paper, OR display it clearly on a monitor/tablet screen.
2. Open the app and tap **Start AR Scanner**.
3. While pointing elsewhere, verify the status shows **Searching for visiting card...**.
4. Point the camera at the card: status switches to **Card Detected • ARCore Anchored**, a cyan tracking border locks onto the physical card footprint, and the 3D virtual contact panel floats directly above the card.
5. Move/tilt/rotate the card or move the phone around it to verify the anchored panel follows the physical card's pose.
6. Cover the card or move it out of frame to verify **Tracking Lost** status and automatic hiding of the virtual panel; bring it back into view to verify reacquisition.

---

## ML Kit OCR Test Cards (Arbitrary Cards)

## Sample Card 1: Software & Tech Executive (All Fields + Socials)

```text
Aarav Mehta
Senior Solutions Architect
NovaPulse Technologies Pvt. Ltd.

M: +91 98765 43210
WhatsApp: +91 98765 43210
aarav.mehta@novapulse.io
www.novapulse.io
4th Floor, Orion Tech Park, MG Road, Bengaluru 560001

linkedin.com/in/aaravmehta
IG: @aarav.tech
fb.com/novapulsetech
```

**Expected Extraction:**
- **Name:** Aarav Mehta
- **Designation:** Senior Solutions Architect
- **Company:** NovaPulse Technologies Pvt. Ltd.
- **Phone / WhatsApp:** +91 98765 43210
- **Email:** aarav.mehta@novapulse.io
- **Website:** https://www.novapulse.io
- **Address:** 4th Floor, Orion Tech Park, MG Road, Bengaluru 560001
- **LinkedIn / Instagram / Facebook:** Auto-normalized clickable URLs

---

## Sample Card 2: Design & Creative Consultant

```text
Priya Nair
Lead UI/UX Designer
PixelCraft Studio LLP

Tel: +1 (415) 555-0192
priya@pixelcraftstudio.com
pixelcraftstudio.com
Suite 210, Market Street, San Francisco, CA 94105

linkedin.com/in/priyanair-ux
Instagram: priya.designs
```

---

## Sample Card 3: Academic / Healthcare / Minimal Card

```text
Dr. Rohan Kulkarni
Professor & Head of Department
Apex Institute of Engineering

+91 98220 11223
rohan.kulkarni@apexedu.org
www.apexedu.org
Sector 12, Innovation Campus, Pune 411001
```

---

## Demo Checklist for Evaluation

1. **Splash -> Home:** Observe animated launch and live saved card badge.
2. **Camera Scan:** Align camera over Sample Card 1, toggle flash if needed, capture photo.
3. **ML Kit Processing:** Watch laser sweep and real OCR extraction (no hardcoded mock data).
4. **AR HUD:** Tilt the phone gently to demonstrate 3D spatial parallax over the live camera feed, tap **Call**, **Email**, **WhatsApp**, **Website**, and **LinkedIn/Instagram** icons.
5. **Edit & Raw OCR:** Tap **Edit Details**, expand **View Raw OCR Text**, tweak a field, and save.
6. **Add to Phone Contacts:** Tap **Add to Contacts**, verify the confirmation prompt appears before opening the system Contacts form.
7. **Saved Cards:** Open **My Saved Cards**, search by company/name, tap a saved card to re-open its AR HUD, and test deletion with confirmation.
