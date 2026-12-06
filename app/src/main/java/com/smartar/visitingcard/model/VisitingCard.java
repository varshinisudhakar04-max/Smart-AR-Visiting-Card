package com.smartar.visitingcard.model;

import java.io.Serializable;
import java.util.Locale;

/**
 * Data model representing a scanned or manually entered visiting/business card.
 */
public class VisitingCard implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id = -1L;
    private String fullName = "";
    private String companyName = "";
    private String designation = "";
    private String phoneNumber = "";
    private String email = "";
    private String website = "";
    private String officeAddress = "";
    private String instagram = "";
    private String linkedin = "";
    private String facebook = "";
    private String whatsapp = "";
    private String rawOcrText = "";
    private String imagePath = "";
    private String uniqueId = "";
    private float physicalWidthMeters = 0.089f;
    private boolean sampleTarget = false;
    private long createdAt = 0L;
    private long updatedAt = 0L;

    public VisitingCard() {
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getFullName() {
        return safe(fullName);
    }

    public void setFullName(String fullName) {
        this.fullName = safe(fullName);
    }

    public String getCompanyName() {
        return safe(companyName);
    }

    public void setCompanyName(String companyName) {
        this.companyName = safe(companyName);
    }

    public String getDesignation() {
        return safe(designation);
    }

    public void setDesignation(String designation) {
        this.designation = safe(designation);
    }

    public String getPhoneNumber() {
        return safe(phoneNumber);
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = safe(phoneNumber);
    }

    public String getEmail() {
        return safe(email);
    }

    public void setEmail(String email) {
        this.email = safe(email);
    }

    public String getWebsite() {
        return safe(website);
    }

    public void setWebsite(String website) {
        this.website = safe(website);
    }

    public String getOfficeAddress() {
        return safe(officeAddress);
    }

    public void setOfficeAddress(String officeAddress) {
        this.officeAddress = safe(officeAddress);
    }

    public String getInstagram() {
        return safe(instagram);
    }

    public void setInstagram(String instagram) {
        this.instagram = safe(instagram);
    }

    public String getLinkedin() {
        return safe(linkedin);
    }

    public void setLinkedin(String linkedin) {
        this.linkedin = safe(linkedin);
    }

    public String getFacebook() {
        return safe(facebook);
    }

    public void setFacebook(String facebook) {
        this.facebook = safe(facebook);
    }

    public String getWhatsapp() {
        return safe(whatsapp);
    }

    public void setWhatsapp(String whatsapp) {
        this.whatsapp = safe(whatsapp);
    }

    public String getRawOcrText() {
        return safe(rawOcrText);
    }

    public void setRawOcrText(String rawOcrText) {
        this.rawOcrText = safe(rawOcrText);
    }

    public String getImagePath() {
        return safe(imagePath);
    }

    public void setImagePath(String imagePath) {
        this.imagePath = safe(imagePath);
    }

    public String getUniqueId() {
        return safe(uniqueId);
    }

    public void setUniqueId(String uniqueId) {
        this.uniqueId = safe(uniqueId);
    }

    public float getPhysicalWidthMeters() {
        return physicalWidthMeters > 0.01f ? physicalWidthMeters : 0.089f;
    }

    public void setPhysicalWidthMeters(float physicalWidthMeters) {
        this.physicalWidthMeters = physicalWidthMeters > 0.01f ? physicalWidthMeters : 0.089f;
    }

    public boolean isSampleTarget() {
        return sampleTarget;
    }

    public void setSampleTarget(boolean sampleTarget) {
        this.sampleTarget = sampleTarget;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isSavedInDb() {
        return id > 0;
    }

    /**
     * Returns up to two uppercase initials for the AR avatar badge.
     */
    public String getInitials() {
        String source = !getFullName().isEmpty() ? getFullName() : getCompanyName();
        if (source.isEmpty()) {
            return "AR";
        }
        String[] parts = source.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        char first = parts[0].charAt(0);
        char last = parts[parts.length - 1].charAt(0);
        return ("" + first + last).toUpperCase(Locale.ROOT);
    }

    /**
     * Returns the WhatsApp number/link if detected, or falls back to the primary phone number.
     */
    public String getEffectiveWhatsAppTarget() {
        if (!getWhatsapp().isEmpty()) {
            return getWhatsapp();
        }
        return getPhoneNumber();
    }

    public boolean hasAnyStructuredData() {
        return !getFullName().isEmpty()
                || !getCompanyName().isEmpty()
                || !getDesignation().isEmpty()
                || !getPhoneNumber().isEmpty()
                || !getEmail().isEmpty()
                || !getWebsite().isEmpty()
                || !getOfficeAddress().isEmpty()
                || !getInstagram().isEmpty()
                || !getLinkedin().isEmpty()
                || !getFacebook().isEmpty()
                || !getWhatsapp().isEmpty();
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
