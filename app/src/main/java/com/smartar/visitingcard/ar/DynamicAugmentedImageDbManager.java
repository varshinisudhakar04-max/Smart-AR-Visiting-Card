package com.smartar.visitingcard.ar;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.google.ar.core.AugmentedImageDatabase;
import com.google.ar.core.Session;
import com.google.ar.core.exceptions.ImageInsufficientQualityException;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.model.VisitingCard;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages persistent storage of registered visiting-card images and dynamically builds,
 * serializes, updates, and loads the ARCore AugmentedImageDatabase across both
 * persisted cards (including Alex Johnson) and runtime-scanned unregistered cards.
 */
public final class DynamicAugmentedImageDbManager {

    private static final String PREFS_NAME = "ar_image_db_prefs";
    private static final String KEY_DB_DIRTY = "db_dirty";
    private static final String IMGDB_FILENAME = "registered_cards.imgdb";
    private static final String CARDS_DIR = "registered_cards";
    private static final int MAX_IMAGE_DIM = 900;
    private static final int MAX_SESSION_ONLY_TARGETS = 6;

    public static final class BuildOutcome {
        private final AugmentedImageDatabase database;
        private final int registeredCount;
        private final List<String> skippedNames;

        public BuildOutcome(AugmentedImageDatabase database, int registeredCount, List<String> skippedNames) {
            this.database = database;
            this.registeredCount = registeredCount;
            this.skippedNames = skippedNames;
        }

        public AugmentedImageDatabase getDatabase() {
            return database;
        }

        public int getRegisteredCount() {
            return registeredCount;
        }

        public List<String> getSkippedNames() {
            return skippedNames;
        }
    }

    public static final class RuntimeAddResult {
        private final boolean success;
        private final AugmentedImageDatabase database;
        private final int totalCount;
        private final String errorMessage;

        public RuntimeAddResult(boolean success, AugmentedImageDatabase database, int totalCount, String errorMessage) {
            this.success = success;
            this.database = database;
            this.totalCount = totalCount;
            this.errorMessage = errorMessage;
        }

        public boolean isSuccess() {
            return success;
        }

        public AugmentedImageDatabase getDatabase() {
            return database;
        }

        public int getTotalCount() {
            return totalCount;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    private static final class RuntimeTarget {
        final VisitingCard card;
        final Bitmap bitmap;

        RuntimeTarget(VisitingCard card, Bitmap bitmap) {
            this.card = card;
            this.bitmap = bitmap;
        }
    }

    private static final Map<String, RuntimeTarget> sessionRuntimeTargets = new LinkedHashMap<>();

    private DynamicAugmentedImageDbManager() {
    }

    public static void markDatabaseDirty(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_DB_DIRTY, true).apply();
    }

    public static boolean isDatabaseDirty(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_DB_DIRTY, true);
    }

    private static void clearDatabaseDirty(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_DB_DIRTY, false).apply();
    }

    public static synchronized VisitingCard getSessionRuntimeCard(String uniqueId) {
        if (uniqueId == null) {
            return null;
        }
        RuntimeTarget target = sessionRuntimeTargets.get(uniqueId);
        return target != null ? target.card : null;
    }

    public static synchronized boolean isSessionOnlyCard(String uniqueId) {
        return uniqueId != null && sessionRuntimeTargets.containsKey(uniqueId);
    }

    public static synchronized void updateSessionRuntimeCard(VisitingCard updated) {
        if (updated == null || updated.getUniqueId().isEmpty()) {
            return;
        }
        RuntimeTarget existing = sessionRuntimeTargets.get(updated.getUniqueId());
        if (existing != null) {
            sessionRuntimeTargets.put(updated.getUniqueId(), new RuntimeTarget(updated, existing.bitmap));
        }
    }

    /**
     * Saves a validated bitmap permanently in internal app storage under the card's unique ID.
     */
    public static String saveCardImageToStorage(Context context, Bitmap sourceBitmap, String uniqueId) throws IOException {
        File dir = new File(context.getFilesDir(), CARDS_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create registered_cards directory.");
        }

        Bitmap scaled = scaleBitmapIfLarge(sourceBitmap);
        File outFile = new File(dir, uniqueId + ".png");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            if (!scaled.compress(Bitmap.CompressFormat.PNG, 95, fos)) {
                throw new IOException("Failed to write PNG image.");
            }
        } finally {
            if (scaled != sourceBitmap && !scaled.isRecycled()) {
                scaled.recycle();
            }
        }
        return outFile.getAbsolutePath();
    }

    public static void deleteStoredCardImage(String imagePath) {
        if (imagePath == null || imagePath.isEmpty() || imagePath.startsWith("asset://")) {
            return;
        }
        File file = new File(imagePath);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    /**
     * Loads the serialized AugmentedImageDatabase if up-to-date, or rebuilds it from all
     * persisted registered cards (including Alex Johnson) and appends active runtime targets.
     */
    public static synchronized BuildOutcome loadOrRebuildDatabase(Context context, Session session) throws IOException {
        AugmentedImageDatabase baseDb = loadPersistedDatabaseOnly(context, session);
        List<String> skipped = new ArrayList<>();

        if (baseDb == null) {
            BuildOutcome rebuilt = rebuildAndSaveDatabase(context, session);
            baseDb = rebuilt.getDatabase();
            skipped.addAll(rebuilt.getSkippedNames());
        }

        // Append any active session-only runtime targets without touching persistent disk db
        for (RuntimeTarget rt : sessionRuntimeTargets.values()) {
            if (rt.bitmap != null && !rt.bitmap.isRecycled()) {
                try {
                    baseDb.addImage(rt.card.getUniqueId(), rt.bitmap, rt.card.getPhysicalWidthMeters());
                } catch (ImageInsufficientQualityException e) {
                    skipped.add(rt.card.getFullName().isEmpty() ? rt.card.getUniqueId() : rt.card.getFullName());
                }
            }
        }

        return new BuildOutcome(baseDb, baseDb.getNumImages(), skipped);
    }

    private static AugmentedImageDatabase loadPersistedDatabaseOnly(Context context, Session session) {
        File dbFile = new File(context.getFilesDir(), IMGDB_FILENAME);
        if (!isDatabaseDirty(context) && dbFile.exists() && dbFile.length() > 0) {
            try (FileInputStream fis = new FileInputStream(dbFile)) {
                AugmentedImageDatabase loadedDb = AugmentedImageDatabase.deserialize(session, fis);
                if (loadedDb.getNumImages() > 0) {
                    return loadedDb;
                }
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    public static synchronized BuildOutcome rebuildAndSaveDatabase(Context context, Session session) throws IOException {
        CardDatabaseHelper dbHelper = CardDatabaseHelper.getInstance(context);
        List<VisitingCard> allCards = dbHelper.getAllRegisteredCards();

        AugmentedImageDatabase imageDatabase = new AugmentedImageDatabase(session);
        List<String> skipped = new ArrayList<>();

        for (VisitingCard card : allCards) {
            Bitmap bitmap = loadCardBitmap(context, card);
            if (bitmap == null) {
                skipped.add(card.getFullName().isEmpty() ? card.getUniqueId() : card.getFullName());
                continue;
            }
            try {
                imageDatabase.addImage(
                        card.getUniqueId(),
                        bitmap,
                        card.getPhysicalWidthMeters()
                );
            } catch (ImageInsufficientQualityException e) {
                skipped.add(card.getFullName().isEmpty() ? card.getUniqueId() : card.getFullName());
            } finally {
                if (!bitmap.isRecycled()) {
                    bitmap.recycle();
                }
            }
        }

        File dbFile = new File(context.getFilesDir(), IMGDB_FILENAME);
        try (FileOutputStream fos = new FileOutputStream(dbFile)) {
            imageDatabase.serialize(fos);
            clearDatabaseDirty(context);
        }

        return new BuildOutcome(imageDatabase, imageDatabase.getNumImages(), skipped);
    }

    /**
     * Registers a newly scanned cropped card bitmap into the active ARCore AugmentedImageDatabase
     * while preserving all previously registered cards (including Alex Johnson).
     */
    public static synchronized RuntimeAddResult registerRuntimeCard(
            Context context,
            Session session,
            VisitingCard card,
            Bitmap croppedBitmap,
            boolean persistPermanently
    ) {
        if (session == null || card == null || croppedBitmap == null || croppedBitmap.isRecycled()) {
            return new RuntimeAddResult(false, null, 0, "Invalid AR session or card image.");
        }

        if (card.getUniqueId().isEmpty()) {
            card.setUniqueId("scan_" + CardDatabaseHelper.generateUniqueCardId());
        }

        Bitmap scaled = scaleBitmapIfLarge(croppedBitmap);
        try {
            BuildOutcome baseOutcome = loadOrRebuildDatabase(context, session);
            AugmentedImageDatabase updatedDb = baseOutcome.getDatabase();

            try {
                updatedDb.addImage(card.getUniqueId(), scaled, card.getPhysicalWidthMeters());
            } catch (ImageInsufficientQualityException e) {
                if (scaled != croppedBitmap && !scaled.isRecycled()) {
                    scaled.recycle();
                }
                return new RuntimeAddResult(
                        false,
                        null,
                        baseOutcome.getRegisteredCount(),
                        "ARCore could not extract enough visual features from this card (it may be too plain, glossy, or blurry). You can still save the extracted contact."
                );
            }

            if (persistPermanently) {
                persistCardAndImage(context, card, scaled);
                if (sessionRuntimeTargets.isEmpty()) {
                    File dbFile = new File(context.getFilesDir(), IMGDB_FILENAME);
                    try (FileOutputStream fos = new FileOutputStream(dbFile)) {
                        updatedDb.serialize(fos);
                        clearDatabaseDirty(context);
                    }
                } else {
                    markDatabaseDirty(context);
                }
            } else {
                storeSessionRuntimeTarget(card, scaled);
            }

            return new RuntimeAddResult(true, updatedDb, updatedDb.getNumImages(), "");
        } catch (Throwable t) {
            return new RuntimeAddResult(false, null, 0, "Failed to update ARCore image database: " + t.getMessage());
        } finally {
            if (scaled != croppedBitmap && !scaled.isRecycled() && !isBitmapReferencedInSession(scaled)) {
                scaled.recycle();
            }
        }
    }

    /**
     * Promotes a session-only runtime card into permanent SQLite + disk storage so it persists across app restarts.
     */
    public static synchronized boolean promoteRuntimeCardToPersistent(Context context, VisitingCard card) {
        if (card == null || card.getUniqueId().isEmpty()) {
            return false;
        }
        RuntimeTarget target = sessionRuntimeTargets.get(card.getUniqueId());
        if (target == null || target.bitmap == null || target.bitmap.isRecycled()) {
            return false;
        }

        try {
            persistCardAndImage(context, card, target.bitmap);
            sessionRuntimeTargets.remove(card.getUniqueId());
            if (!target.bitmap.isRecycled()) {
                target.bitmap.recycle();
            }
            markDatabaseDirty(context);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void persistCardAndImage(Context context, VisitingCard card, Bitmap bitmap) throws IOException {
        String persistedPath = saveCardImageToStorage(context, bitmap, card.getUniqueId());
        card.setImagePath(persistedPath);
        card.setSampleTarget(false);

        CardDatabaseHelper dbHelper = CardDatabaseHelper.getInstance(context);
        if (dbHelper.getRegisteredCardByUniqueId(card.getUniqueId()) == null) {
            dbHelper.insertRegisteredCard(card);
        }
        dbHelper.insertCard(copyForSavedContacts(card));
    }

    private static VisitingCard copyForSavedContacts(VisitingCard src) {
        VisitingCard copy = new VisitingCard();
        copy.setFullName(src.getFullName());
        copy.setCompanyName(src.getCompanyName());
        copy.setDesignation(src.getDesignation());
        copy.setPhoneNumber(src.getPhoneNumber());
        copy.setEmail(src.getEmail());
        copy.setWebsite(src.getWebsite());
        copy.setOfficeAddress(src.getOfficeAddress());
        copy.setInstagram(src.getInstagram());
        copy.setLinkedin(src.getLinkedin());
        copy.setFacebook(src.getFacebook());
        copy.setWhatsapp(src.getWhatsapp());
        copy.setRawOcrText(src.getRawOcrText());
        copy.setImagePath(src.getImagePath());
        return copy;
    }

    private static void storeSessionRuntimeTarget(VisitingCard card, Bitmap scaledBitmap) {
        while (sessionRuntimeTargets.size() >= MAX_SESSION_ONLY_TARGETS) {
            String oldestKey = sessionRuntimeTargets.keySet().iterator().next();
            RuntimeTarget evicted = sessionRuntimeTargets.remove(oldestKey);
            if (evicted != null && evicted.bitmap != null && !evicted.bitmap.isRecycled()) {
                evicted.bitmap.recycle();
            }
        }
        Bitmap copy = scaledBitmap.copy(Bitmap.Config.ARGB_8888, false);
        sessionRuntimeTargets.put(card.getUniqueId(), new RuntimeTarget(card, copy));
    }

    private static boolean isBitmapReferencedInSession(Bitmap candidate) {
        for (RuntimeTarget rt : sessionRuntimeTargets.values()) {
            if (rt.bitmap == candidate) {
                return true;
            }
        }
        return false;
    }

    /**
     * Loads a registered card's bitmap from either bundled assets or local files directory.
     */
    public static Bitmap loadCardBitmap(Context context, VisitingCard card) {
        String path = card.getImagePath();
        if (path.isEmpty()) {
            return null;
        }
        if (path.startsWith("asset://")) {
            String assetPath = path.substring("asset://".length());
            try (InputStream is = context.getAssets().open(assetPath)) {
                return BitmapFactory.decodeStream(is);
            } catch (IOException e) {
                return null;
            }
        }
        File file = new File(path);
        if (!file.exists()) {
            return null;
        }
        return BitmapFactory.decodeFile(path);
    }

    private static Bitmap scaleBitmapIfLarge(Bitmap src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int maxSide = Math.max(w, h);
        if (maxSide <= MAX_IMAGE_DIM) {
            return src;
        }
        float scale = (float) MAX_IMAGE_DIM / (float) maxSide;
        return Bitmap.createScaledBitmap(
                src,
                Math.max(300, Math.round(w * scale)),
                Math.max(300, Math.round(h * scale)),
                true
        );
    }
}
