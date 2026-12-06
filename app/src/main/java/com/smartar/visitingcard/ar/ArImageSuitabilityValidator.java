package com.smartar.visitingcard.ar;

import android.graphics.Bitmap;

/**
 * Evaluates whether a visiting-card image meets Google ARCore Augmented Images requirements:
 * minimum resolution (>= 300px), reasonable aspect ratio, contrast variance, and visual edge density.
 */
public final class ArImageSuitabilityValidator {

    public static final int MIN_SIDE_PX = 300;
    public static final int RECOMMENDED_SIDE_PX = 500;
    public static final double MIN_LUMINANCE_STDDEV = 16.0;
    public static final double MIN_EDGE_DENSITY = 0.04;

    public static final class ValidationResult {
        private final boolean suitable;
        private final int qualityScore; // 0..100
        private final String statusTitle;
        private final String message;

        public ValidationResult(boolean suitable, int qualityScore, String statusTitle, String message) {
            this.suitable = suitable;
            this.qualityScore = qualityScore;
            this.statusTitle = statusTitle;
            this.message = message;
        }

        public boolean isSuitable() {
            return suitable;
        }

        public int getQualityScore() {
            return qualityScore;
        }

        public String getStatusTitle() {
            return statusTitle;
        }

        public String getMessage() {
            return message;
        }
    }

    private ArImageSuitabilityValidator() {
    }

    public static ValidationResult validate(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) {
            return new ValidationResult(false, 0, "Invalid Image", "Could not decode the selected image.");
        }

        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int minSide = Math.min(width, height);
        int maxSide = Math.max(width, height);

        if (minSide < MIN_SIDE_PX) {
            return new ValidationResult(
                    false,
                    15,
                    "Resolution Too Low",
                    "ARCore requires at least 300×300 px (selected: " + width + "×" + height + ")."
            );
        }

        float aspectRatio = (float) maxSide / (float) minSide;
        if (aspectRatio > 4.0f) {
            return new ValidationResult(
                    false,
                    20,
                    "Extreme Aspect Ratio",
                    "Image is too narrow for reliable ARCore card tracking. Crop closer to the card."
            );
        }

        // Downsample to <= 240px longest side for fast contrast + edge feature analysis
        int sampleW = width;
        int sampleH = height;
        if (maxSide > 240) {
            float scale = 240f / maxSide;
            sampleW = Math.max(32, Math.round(width * scale));
            sampleH = Math.max(32, Math.round(height * scale));
        }

        Bitmap scaled = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true);
        int[] pixels = new int[sampleW * sampleH];
        scaled.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH);
        if (scaled != bitmap) {
            scaled.recycle();
        }

        double[] lum = new double[pixels.length];
        double sum = 0.0;
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int r = (p >> 16) & 0xFF;
            int g = (p >> 8) & 0xFF;
            int b = p & 0xFF;
            double y = 0.299 * r + 0.587 * g + 0.114 * b;
            lum[i] = y;
            sum += y;
        }

        double mean = sum / lum.length;
        double sqDiffSum = 0.0;
        for (double v : lum) {
            double d = v - mean;
            sqDiffSum += d * d;
        }
        double stdDev = Math.sqrt(sqDiffSum / lum.length);

        if (stdDev < MIN_LUMINANCE_STDDEV) {
            return new ValidationResult(
                    false,
                    25,
                    "Insufficient Contrast",
                    "Image looks too flat or uniform. Use a well-lit visiting card with distinct text/graphics."
            );
        }

        // Compute horizontal & vertical gradient energy to measure trackable corner/edge density
        int strongEdges = 0;
        int totalInterior = Math.max(1, (sampleW - 2) * (sampleH - 2));
        for (int y = 1; y < sampleH - 1; y++) {
            for (int x = 1; x < sampleW - 1; x++) {
                int idx = y * sampleW + x;
                double gx = Math.abs(lum[idx + 1] - lum[idx - 1]);
                double gy = Math.abs(lum[idx + sampleW] - lum[idx - sampleW]);
                if (gx + gy > 36.0) {
                    strongEdges++;
                }
            }
        }
        double edgeDensity = (double) strongEdges / (double) totalInterior;

        if (edgeDensity < MIN_EDGE_DENSITY) {
            return new ValidationResult(
                    false,
                    35,
                    "Too Blurry / Featureless",
                    "Not enough sharp edges or text features for ARCore Augmented Images. Try a sharper photo."
            );
        }

        int score = 60;
        if (minSide >= RECOMMENDED_SIDE_PX) {
            score += 15;
        }
        if (stdDev >= 35.0) {
            score += 10;
        }
        if (edgeDensity >= 0.12) {
            score += 15;
        } else if (edgeDensity >= 0.08) {
            score += 8;
        }
        score = Math.min(100, score);

        String label = score >= 85 ? "Excellent AR Target" : "Suitable AR Target";
        return new ValidationResult(
                true,
                score,
                label + " (" + score + "%)",
                "Resolution " + width + "×" + height + " px with strong visual keypoints for ARCore tracking."
        );
    }
}
