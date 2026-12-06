package com.smartar.visitingcard.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.smartar.visitingcard.R;
import com.smartar.visitingcard.ar.ArImageSuitabilityValidator;
import com.smartar.visitingcard.ar.DynamicAugmentedImageDbManager;
import com.smartar.visitingcard.ar.RegisteredCardRegistry;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivityRegisterCardBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.ocr.CardParser;
import com.smartar.visitingcard.util.InputValidator;
import com.smartar.visitingcard.util.TransitionHelper;

import java.io.IOException;
import java.io.InputStream;

/**
 * Allows users to capture or pick a visiting-card image, validates its visual suitability
 * for ARCore Augmented Images tracking, enters contact details, assigns a unique ID,
 * persists the card locally, and triggers dynamic AR database regeneration.
 */
public class RegisterCardActivity extends AppCompatActivity {

    private ActivityRegisterCardBinding binding;
    private CardDatabaseHelper dbHelper;
    private String assignedUniqueId;
    private Bitmap selectedBitmap;
    private ArImageSuitabilityValidator.ValidationResult validationResult;
    private boolean moreDetailsVisible = false;
    private TextRecognizer textRecognizer;

    private final ActivityResultLauncher<Intent> cameraCaptureLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String path = result.getData().getStringExtra(TransitionHelper.EXTRA_IMAGE_PATH);
                    String uriStr = result.getData().getStringExtra(TransitionHelper.EXTRA_IMAGE_URI);
                    if (path != null && !path.isEmpty()) {
                        loadAndValidateFromFile(path);
                    } else if (uriStr != null && !uriStr.isEmpty()) {
                        loadAndValidateFromUri(Uri.parse(uriStr));
                    }
                }
            });

    private final ActivityResultLauncher<String> galleryPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    loadAndValidateFromUri(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterCardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        assignedUniqueId = CardDatabaseHelper.generateUniqueCardId();

        binding.tvAssignedUniqueId.setText("Unique Card ID: " + assignedUniqueId);
        setupListeners();
    }

    private void setupListeners() {
        binding.btnBackRegister.setOnClickListener(v -> finish());

        binding.btnCaptureCardImage.setOnClickListener(v -> {
            Intent intent = new Intent(this, CameraScanActivity.class);
            intent.putExtra(CameraScanActivity.EXTRA_CAPTURE_FOR_REGISTRATION, true);
            cameraCaptureLauncher.launch(intent);
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnPickGalleryImage.setOnClickListener(v ->
                galleryPickerLauncher.launch("image/*"));

        binding.btnToggleMoreDetails.setOnClickListener(v -> {
            moreDetailsVisible = !moreDetailsVisible;
            binding.layoutMoreDetails.setVisibility(moreDetailsVisible ? View.VISIBLE : View.GONE);
        });

        binding.btnAutoFillOcr.setOnClickListener(v -> runOptionalOcrAutofill());

        binding.btnRegisterSave.setOnClickListener(v -> registerCard());
    }

    private void loadAndValidateFromFile(String filePath) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded = BitmapFactory.decodeFile(filePath, opts);
            if (decoded == null) {
                Toast.makeText(this, "Could not load captured photo.", Toast.LENGTH_SHORT).show();
                return;
            }
            ExifInterface exif = new ExifInterface(filePath);
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            Bitmap oriented = applyExifRotation(decoded, orientation);
            setSelectedBitmapAndValidate(oriented);
        } catch (IOException e) {
            Toast.makeText(this, "Error reading captured image.", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadAndValidateFromUri(Uri uri) {
        try {
            Bitmap decoded;
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
                if (stream == null) {
                    Toast.makeText(this, "Could not read selected image.", Toast.LENGTH_SHORT).show();
                    return;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                decoded = BitmapFactory.decodeStream(stream, null, opts);
            }
            if (decoded == null) {
                Toast.makeText(this, "Unsupported or corrupted image.", Toast.LENGTH_SHORT).show();
                return;
            }

            int orientation = ExifInterface.ORIENTATION_NORMAL;
            try (InputStream exifStream = getContentResolver().openInputStream(uri)) {
                if (exifStream != null) {
                    ExifInterface exif = new ExifInterface(exifStream);
                    orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                }
            } catch (IOException ignored) {
            }

            Bitmap oriented = applyExifRotation(decoded, orientation);
            setSelectedBitmapAndValidate(oriented);
        } catch (IOException e) {
            Toast.makeText(this, "Error loading gallery image.", Toast.LENGTH_SHORT).show();
        }
    }

    private void setSelectedBitmapAndValidate(Bitmap bitmap) {
        if (selectedBitmap != null && !selectedBitmap.isRecycled() && selectedBitmap != bitmap) {
            selectedBitmap.recycle();
        }
        selectedBitmap = bitmap;

        binding.layoutImagePlaceholder.setVisibility(View.GONE);
        binding.ivRegisterPreview.setImageBitmap(selectedBitmap);
        binding.btnAutoFillOcr.setVisibility(View.VISIBLE);

        validationResult = ArImageSuitabilityValidator.validate(selectedBitmap);
        binding.layoutValidationStatus.setVisibility(View.VISIBLE);
        binding.tvValidationTitle.setText(validationResult.getStatusTitle());
        binding.tvValidationDesc.setText(validationResult.getMessage());

        int colorRes = validationResult.isSuitable() ? R.color.status_success : R.color.status_error;
        binding.tvValidationTitle.setTextColor(ContextCompat.getColor(this, colorRes));
    }

    private void runOptionalOcrAutofill() {
        if (selectedBitmap == null || selectedBitmap.isRecycled()) {
            return;
        }
        binding.btnAutoFillOcr.setEnabled(false);
        InputImage image = InputImage.fromBitmap(selectedBitmap, 0);
        textRecognizer.process(image)
                .addOnSuccessListener(text -> {
                    binding.btnAutoFillOcr.setEnabled(true);
                    String raw = text.getText();
                    if (raw == null || raw.trim().isEmpty()) {
                        Toast.makeText(this, "No clear text found; please enter details manually.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    VisitingCard parsed = CardParser.parse(raw);
                    fillIfNotEmpty(binding.etRegName, parsed.getFullName());
                    fillIfNotEmpty(binding.etRegCompany, parsed.getCompanyName());
                    fillIfNotEmpty(binding.etRegDesignation, parsed.getDesignation());
                    fillIfNotEmpty(binding.etRegPhone, parsed.getPhoneNumber());
                    fillIfNotEmpty(binding.etRegEmail, parsed.getEmail());
                    fillIfNotEmpty(binding.etRegWebsite, parsed.getWebsite());
                    fillIfNotEmpty(binding.etRegWhatsapp, parsed.getWhatsapp());
                    fillIfNotEmpty(binding.etRegInstagram, parsed.getInstagram());
                    fillIfNotEmpty(binding.etRegLinkedin, parsed.getLinkedin());
                    fillIfNotEmpty(binding.etRegFacebook, parsed.getFacebook());
                    Toast.makeText(this, "Fields pre-filled from OCR. Review before saving.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    binding.btnAutoFillOcr.setEnabled(true);
                    Toast.makeText(this, "OCR failed; enter details manually.", Toast.LENGTH_SHORT).show();
                });
    }

    private void registerCard() {
        clearErrors();

        if (selectedBitmap == null || selectedBitmap.isRecycled()) {
            Toast.makeText(this, R.string.err_select_card_image, Toast.LENGTH_SHORT).show();
            return;
        }
        if (validationResult == null || !validationResult.isSuitable()) {
            Toast.makeText(this, R.string.err_unsuitable_ar_image, Toast.LENGTH_LONG).show();
            return;
        }

        String name = textOf(binding.etRegName);
        String company = textOf(binding.etRegCompany);
        String designation = textOf(binding.etRegDesignation);
        String phone = textOf(binding.etRegPhone);
        String email = textOf(binding.etRegEmail);
        String website = textOf(binding.etRegWebsite);
        String whatsapp = textOf(binding.etRegWhatsapp);
        String instagram = textOf(binding.etRegInstagram);
        String linkedin = textOf(binding.etRegLinkedin);
        String facebook = textOf(binding.etRegFacebook);

        if (name.isEmpty()) {
            binding.tilRegName.setError(getString(R.string.err_name_required));
            binding.etRegName.requestFocus();
            return;
        }
        if (!phone.isEmpty() && !InputValidator.isValidPhone(phone)) {
            binding.tilRegPhone.setError(getString(R.string.err_invalid_phone));
            binding.etRegPhone.requestFocus();
            return;
        }
        if (!email.isEmpty() && !InputValidator.isValidEmail(email)) {
            binding.tilRegEmail.setError(getString(R.string.err_invalid_email));
            binding.etRegEmail.requestFocus();
            return;
        }
        if (!website.isEmpty() && !InputValidator.isValidWebsite(website)) {
            binding.tilRegWebsite.setError(getString(R.string.err_invalid_website));
            moreDetailsVisible = true;
            binding.layoutMoreDetails.setVisibility(View.VISIBLE);
            binding.etRegWebsite.requestFocus();
            return;
        }

        try {
            String persistedImagePath = DynamicAugmentedImageDbManager.saveCardImageToStorage(
                    this, selectedBitmap, assignedUniqueId);

            VisitingCard card = new VisitingCard();
            card.setUniqueId(assignedUniqueId);
            card.setFullName(name);
            card.setCompanyName(company);
            card.setDesignation(designation);
            card.setPhoneNumber(phone);
            card.setEmail(email);
            card.setWebsite(website.isEmpty() ? "" : InputValidator.normalizeWebsiteUrl(website));
            card.setWhatsapp(whatsapp.isEmpty() ? phone : whatsapp);
            card.setInstagram(instagram.isEmpty() ? "" : InputValidator.normalizeSocialUrl(instagram, InputValidator.SocialPlatform.INSTAGRAM));
            card.setLinkedin(linkedin.isEmpty() ? "" : InputValidator.normalizeSocialUrl(linkedin, InputValidator.SocialPlatform.LINKEDIN));
            card.setFacebook(facebook.isEmpty() ? "" : InputValidator.normalizeSocialUrl(facebook, InputValidator.SocialPlatform.FACEBOOK));
            card.setImagePath(persistedImagePath);
            card.setPhysicalWidthMeters(RegisteredCardRegistry.SAMPLE_CARD_PHYSICAL_WIDTH_METERS);
            card.setSampleTarget(false);

            long rowId = dbHelper.insertRegisteredCard(card);
            if (rowId <= 0) {
                DynamicAugmentedImageDbManager.deleteStoredCardImage(persistedImagePath);
                Toast.makeText(this, "Failed to save registered card.", Toast.LENGTH_SHORT).show();
                return;
            }

            // Mark ARCore AugmentedImageDatabase dirty so it recreates dynamically with all preserved + new cards
            DynamicAugmentedImageDbManager.markDatabaseDirty(this);
            Toast.makeText(this, R.string.msg_card_registered_ar, Toast.LENGTH_LONG).show();
            setResult(RESULT_OK);
            finish();
        } catch (IOException e) {
            Toast.makeText(this, "Failed to store card image locally.", Toast.LENGTH_SHORT).show();
        }
    }

    private void clearErrors() {
        binding.tilRegName.setError(null);
        binding.tilRegPhone.setError(null);
        binding.tilRegEmail.setError(null);
        binding.tilRegWebsite.setError(null);
    }

    private static Bitmap applyExifRotation(Bitmap src, int exifOrientation) {
        int degrees = 0;
        if (exifOrientation == ExifInterface.ORIENTATION_ROTATE_90) {
            degrees = 90;
        } else if (exifOrientation == ExifInterface.ORIENTATION_ROTATE_180) {
            degrees = 180;
        } else if (exifOrientation == ExifInterface.ORIENTATION_ROTATE_270) {
            degrees = 270;
        }
        if (degrees == 0) {
            return src;
        }
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), matrix, true);
        if (rotated != src) {
            src.recycle();
        }
        return rotated;
    }

    private static void fillIfNotEmpty(com.google.android.material.textfield.TextInputEditText et, String val) {
        if (val != null && !val.trim().isEmpty()) {
            et.setText(val.trim());
        }
    }

    private static String textOf(com.google.android.material.textfield.TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    @Override
    protected void onDestroy() {
        if (selectedBitmap != null && !selectedBitmap.isRecycled()) {
            selectedBitmap.recycle();
        }
        if (textRecognizer != null) {
            textRecognizer.close();
        }
        super.onDestroy();
    }
}
