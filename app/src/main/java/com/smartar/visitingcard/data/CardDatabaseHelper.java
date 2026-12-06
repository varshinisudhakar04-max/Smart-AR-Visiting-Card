package com.smartar.visitingcard.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.smartar.visitingcard.ar.RegisteredCardRegistry;
import com.smartar.visitingcard.model.VisitingCard;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Local SQLite storage helper for both OCR-scanned visiting cards and ARCore-registered target cards.
 */
public class CardDatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "smart_ar_cards.db";
    private static final int DATABASE_VERSION = 2;

    private static final String TABLE_CARDS = "visiting_cards";
    private static final String TABLE_REGISTERED_CARDS = "registered_ar_cards";
    private static final String COL_ID = "id";
    private static final String COL_UNIQUE_ID = "unique_id";
    private static final String COL_FULL_NAME = "full_name";
    private static final String COL_COMPANY = "company_name";
    private static final String COL_DESIGNATION = "designation";
    private static final String COL_PHONE = "phone_number";
    private static final String COL_EMAIL = "email";
    private static final String COL_WEBSITE = "website";
    private static final String COL_ADDRESS = "office_address";
    private static final String COL_INSTAGRAM = "instagram";
    private static final String COL_LINKEDIN = "linkedin";
    private static final String COL_FACEBOOK = "facebook";
    private static final String COL_WHATSAPP = "whatsapp";
    private static final String COL_RAW_OCR = "raw_ocr_text";
    private static final String COL_IMAGE_PATH = "image_path";
    private static final String COL_PHYSICAL_WIDTH = "physical_width_meters";
    private static final String COL_IS_SAMPLE = "is_sample";
    private static final String COL_CREATED_AT = "created_at";
    private static final String COL_UPDATED_AT = "updated_at";

    private static CardDatabaseHelper instance;

    public static synchronized CardDatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new CardDatabaseHelper(context.getApplicationContext());
        }
        return instance;
    }

    private CardDatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createSql = "CREATE TABLE " + TABLE_CARDS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_FULL_NAME + " TEXT, "
                + COL_COMPANY + " TEXT, "
                + COL_DESIGNATION + " TEXT, "
                + COL_PHONE + " TEXT, "
                + COL_EMAIL + " TEXT, "
                + COL_WEBSITE + " TEXT, "
                + COL_ADDRESS + " TEXT, "
                + COL_INSTAGRAM + " TEXT, "
                + COL_LINKEDIN + " TEXT, "
                + COL_FACEBOOK + " TEXT, "
                + COL_WHATSAPP + " TEXT, "
                + COL_RAW_OCR + " TEXT, "
                + COL_IMAGE_PATH + " TEXT, "
                + COL_CREATED_AT + " INTEGER, "
                + COL_UPDATED_AT + " INTEGER"
                + ")";
        db.execSQL(createSql);
        createRegisteredCardsTable(db);
        seedDefaultSampleCard(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            createRegisteredCardsTable(db);
            seedDefaultSampleCard(db);
        }
    }

    private void createRegisteredCardsTable(SQLiteDatabase db) {
        String sql = "CREATE TABLE IF NOT EXISTS " + TABLE_REGISTERED_CARDS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_UNIQUE_ID + " TEXT UNIQUE NOT NULL, "
                + COL_FULL_NAME + " TEXT, "
                + COL_COMPANY + " TEXT, "
                + COL_DESIGNATION + " TEXT, "
                + COL_PHONE + " TEXT, "
                + COL_EMAIL + " TEXT, "
                + COL_WEBSITE + " TEXT, "
                + COL_ADDRESS + " TEXT, "
                + COL_INSTAGRAM + " TEXT, "
                + COL_LINKEDIN + " TEXT, "
                + COL_FACEBOOK + " TEXT, "
                + COL_WHATSAPP + " TEXT, "
                + COL_IMAGE_PATH + " TEXT, "
                + COL_PHYSICAL_WIDTH + " REAL, "
                + COL_IS_SAMPLE + " INTEGER DEFAULT 0, "
                + COL_CREATED_AT + " INTEGER, "
                + COL_UPDATED_AT + " INTEGER"
                + ")";
        db.execSQL(sql);
    }

    private void seedDefaultSampleCard(SQLiteDatabase db) {
        VisitingCard sample = RegisteredCardRegistry.createAlexJohnsonCard();
        long now = System.currentTimeMillis();
        sample.setCreatedAt(now);
        sample.setUpdatedAt(now);
        db.insertWithOnConflict(
                TABLE_REGISTERED_CARDS,
                null,
                toRegisteredContentValues(sample),
                SQLiteDatabase.CONFLICT_IGNORE
        );
    }

    public static String generateUniqueCardId() {
        return "card_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    public long insertRegisteredCard(VisitingCard card) {
        SQLiteDatabase db = getWritableDatabase();
        if (card.getUniqueId().isEmpty()) {
            card.setUniqueId(generateUniqueCardId());
        }
        long now = System.currentTimeMillis();
        if (card.getCreatedAt() <= 0) {
            card.setCreatedAt(now);
        }
        card.setUpdatedAt(now);
        long insertedId = db.insert(TABLE_REGISTERED_CARDS, null, toRegisteredContentValues(card));
        card.setId(insertedId);
        return insertedId;
    }

    public int deleteRegisteredCardByUniqueId(String uniqueId) {
        if (uniqueId == null || uniqueId.trim().isEmpty()) {
            return 0;
        }
        SQLiteDatabase db = getWritableDatabase();
        return db.delete(
                TABLE_REGISTERED_CARDS,
                COL_UNIQUE_ID + " = ? AND " + COL_IS_SAMPLE + " = 0",
                new String[]{uniqueId.trim()}
        );
    }

    public VisitingCard getRegisteredCardByUniqueId(String uniqueId) {
        if (uniqueId == null || uniqueId.trim().isEmpty()) {
            return null;
        }
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query(
                TABLE_REGISTERED_CARDS,
                null,
                COL_UNIQUE_ID + " = ?",
                new String[]{uniqueId.trim()},
                null,
                null,
                null
        )) {
            if (cursor.moveToFirst()) {
                return registeredFromCursor(cursor);
            }
        }
        return null;
    }

    public List<VisitingCard> getAllRegisteredCards() {
        List<VisitingCard> cards = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query(
                TABLE_REGISTERED_CARDS,
                null,
                null,
                null,
                null,
                null,
                COL_IS_SAMPLE + " DESC, " + COL_UPDATED_AT + " DESC"
        )) {
            while (cursor.moveToNext()) {
                cards.add(registeredFromCursor(cursor));
            }
        }
        return cards;
    }

    public List<VisitingCard> searchRegisteredCards(String query) {
        if (query == null || query.trim().isEmpty()) {
            return getAllRegisteredCards();
        }
        List<VisitingCard> cards = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String like = "%" + query.trim() + "%";
        String selection = COL_FULL_NAME + " LIKE ? OR "
                + COL_COMPANY + " LIKE ? OR "
                + COL_DESIGNATION + " LIKE ? OR "
                + COL_PHONE + " LIKE ? OR "
                + COL_EMAIL + " LIKE ? OR "
                + COL_UNIQUE_ID + " LIKE ?";
        String[] args = new String[]{like, like, like, like, like, like};

        try (Cursor cursor = db.query(
                TABLE_REGISTERED_CARDS,
                null,
                selection,
                args,
                null,
                null,
                COL_IS_SAMPLE + " DESC, " + COL_UPDATED_AT + " DESC"
        )) {
            while (cursor.moveToNext()) {
                cards.add(registeredFromCursor(cursor));
            }
        }
        return cards;
    }

    public int getRegisteredCardCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_REGISTERED_CARDS, null)) {
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }
        return 0;
    }

    public long insertCard(VisitingCard card) {
        SQLiteDatabase db = getWritableDatabase();
        long now = System.currentTimeMillis();
        if (card.getCreatedAt() <= 0) {
            card.setCreatedAt(now);
        }
        card.setUpdatedAt(now);
        long insertedId = db.insert(TABLE_CARDS, null, toContentValues(card));
        card.setId(insertedId);
        return insertedId;
    }

    public int updateCard(VisitingCard card) {
        SQLiteDatabase db = getWritableDatabase();
        card.setUpdatedAt(System.currentTimeMillis());
        return db.update(
                TABLE_CARDS,
                toContentValues(card),
                COL_ID + " = ?",
                new String[]{String.valueOf(card.getId())}
        );
    }

    public int deleteCard(long id) {
        SQLiteDatabase db = getWritableDatabase();
        return db.delete(TABLE_CARDS, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public VisitingCard getCardById(long id) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query(
                TABLE_CARDS,
                null,
                COL_ID + " = ?",
                new String[]{String.valueOf(id)},
                null,
                null,
                null
        )) {
            if (cursor.moveToFirst()) {
                return fromCursor(cursor);
            }
        }
        return null;
    }

    public List<VisitingCard> getAllCards() {
        List<VisitingCard> cards = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query(
                TABLE_CARDS,
                null,
                null,
                null,
                null,
                null,
                COL_UPDATED_AT + " DESC"
        )) {
            while (cursor.moveToNext()) {
                cards.add(fromCursor(cursor));
            }
        }
        return cards;
    }

    public List<VisitingCard> searchCards(String query) {
        if (query == null || query.trim().isEmpty()) {
            return getAllCards();
        }
        List<VisitingCard> cards = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String like = "%" + query.trim() + "%";
        String selection = COL_FULL_NAME + " LIKE ? OR "
                + COL_COMPANY + " LIKE ? OR "
                + COL_DESIGNATION + " LIKE ? OR "
                + COL_PHONE + " LIKE ? OR "
                + COL_EMAIL + " LIKE ?";
        String[] args = new String[]{like, like, like, like, like};

        try (Cursor cursor = db.query(
                TABLE_CARDS,
                null,
                selection,
                args,
                null,
                null,
                COL_UPDATED_AT + " DESC"
        )) {
            while (cursor.moveToNext()) {
                cards.add(fromCursor(cursor));
            }
        }
        return cards;
    }

    public int getCardCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_CARDS, null)) {
            if (cursor.moveToFirst()) {
                return cursor.getInt(0);
            }
        }
        return 0;
    }

    private static ContentValues toContentValues(VisitingCard card) {
        ContentValues values = new ContentValues();
        values.put(COL_FULL_NAME, card.getFullName());
        values.put(COL_COMPANY, card.getCompanyName());
        values.put(COL_DESIGNATION, card.getDesignation());
        values.put(COL_PHONE, card.getPhoneNumber());
        values.put(COL_EMAIL, card.getEmail());
        values.put(COL_WEBSITE, card.getWebsite());
        values.put(COL_ADDRESS, card.getOfficeAddress());
        values.put(COL_INSTAGRAM, card.getInstagram());
        values.put(COL_LINKEDIN, card.getLinkedin());
        values.put(COL_FACEBOOK, card.getFacebook());
        values.put(COL_WHATSAPP, card.getWhatsapp());
        values.put(COL_RAW_OCR, card.getRawOcrText());
        values.put(COL_IMAGE_PATH, card.getImagePath());
        values.put(COL_CREATED_AT, card.getCreatedAt());
        values.put(COL_UPDATED_AT, card.getUpdatedAt());
        return values;
    }

    private static VisitingCard fromCursor(Cursor cursor) {
        VisitingCard card = new VisitingCard();
        card.setId(cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)));
        card.setFullName(cursor.getString(cursor.getColumnIndexOrThrow(COL_FULL_NAME)));
        card.setCompanyName(cursor.getString(cursor.getColumnIndexOrThrow(COL_COMPANY)));
        card.setDesignation(cursor.getString(cursor.getColumnIndexOrThrow(COL_DESIGNATION)));
        card.setPhoneNumber(cursor.getString(cursor.getColumnIndexOrThrow(COL_PHONE)));
        card.setEmail(cursor.getString(cursor.getColumnIndexOrThrow(COL_EMAIL)));
        card.setWebsite(cursor.getString(cursor.getColumnIndexOrThrow(COL_WEBSITE)));
        card.setOfficeAddress(cursor.getString(cursor.getColumnIndexOrThrow(COL_ADDRESS)));
        card.setInstagram(cursor.getString(cursor.getColumnIndexOrThrow(COL_INSTAGRAM)));
        card.setLinkedin(cursor.getString(cursor.getColumnIndexOrThrow(COL_LINKEDIN)));
        card.setFacebook(cursor.getString(cursor.getColumnIndexOrThrow(COL_FACEBOOK)));
        card.setWhatsapp(cursor.getString(cursor.getColumnIndexOrThrow(COL_WHATSAPP)));
        card.setRawOcrText(cursor.getString(cursor.getColumnIndexOrThrow(COL_RAW_OCR)));
        card.setImagePath(cursor.getString(cursor.getColumnIndexOrThrow(COL_IMAGE_PATH)));
        card.setCreatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)));
        card.setUpdatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT)));
        return card;
    }

    private static ContentValues toRegisteredContentValues(VisitingCard card) {
        ContentValues values = new ContentValues();
        values.put(COL_UNIQUE_ID, card.getUniqueId());
        values.put(COL_FULL_NAME, card.getFullName());
        values.put(COL_COMPANY, card.getCompanyName());
        values.put(COL_DESIGNATION, card.getDesignation());
        values.put(COL_PHONE, card.getPhoneNumber());
        values.put(COL_EMAIL, card.getEmail());
        values.put(COL_WEBSITE, card.getWebsite());
        values.put(COL_ADDRESS, card.getOfficeAddress());
        values.put(COL_INSTAGRAM, card.getInstagram());
        values.put(COL_LINKEDIN, card.getLinkedin());
        values.put(COL_FACEBOOK, card.getFacebook());
        values.put(COL_WHATSAPP, card.getWhatsapp());
        values.put(COL_IMAGE_PATH, card.getImagePath());
        values.put(COL_PHYSICAL_WIDTH, card.getPhysicalWidthMeters());
        values.put(COL_IS_SAMPLE, card.isSampleTarget() ? 1 : 0);
        values.put(COL_CREATED_AT, card.getCreatedAt());
        values.put(COL_UPDATED_AT, card.getUpdatedAt());
        return values;
    }

    private static VisitingCard registeredFromCursor(Cursor cursor) {
        VisitingCard card = new VisitingCard();
        card.setId(cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID)));
        card.setUniqueId(cursor.getString(cursor.getColumnIndexOrThrow(COL_UNIQUE_ID)));
        card.setFullName(cursor.getString(cursor.getColumnIndexOrThrow(COL_FULL_NAME)));
        card.setCompanyName(cursor.getString(cursor.getColumnIndexOrThrow(COL_COMPANY)));
        card.setDesignation(cursor.getString(cursor.getColumnIndexOrThrow(COL_DESIGNATION)));
        card.setPhoneNumber(cursor.getString(cursor.getColumnIndexOrThrow(COL_PHONE)));
        card.setEmail(cursor.getString(cursor.getColumnIndexOrThrow(COL_EMAIL)));
        card.setWebsite(cursor.getString(cursor.getColumnIndexOrThrow(COL_WEBSITE)));
        card.setOfficeAddress(cursor.getString(cursor.getColumnIndexOrThrow(COL_ADDRESS)));
        card.setInstagram(cursor.getString(cursor.getColumnIndexOrThrow(COL_INSTAGRAM)));
        card.setLinkedin(cursor.getString(cursor.getColumnIndexOrThrow(COL_LINKEDIN)));
        card.setFacebook(cursor.getString(cursor.getColumnIndexOrThrow(COL_FACEBOOK)));
        card.setWhatsapp(cursor.getString(cursor.getColumnIndexOrThrow(COL_WHATSAPP)));
        card.setImagePath(cursor.getString(cursor.getColumnIndexOrThrow(COL_IMAGE_PATH)));
        card.setPhysicalWidthMeters(cursor.getFloat(cursor.getColumnIndexOrThrow(COL_PHYSICAL_WIDTH)));
        card.setSampleTarget(cursor.getInt(cursor.getColumnIndexOrThrow(COL_IS_SAMPLE)) == 1);
        card.setCreatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)));
        card.setUpdatedAt(cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT)));
        return card;
    }
}
