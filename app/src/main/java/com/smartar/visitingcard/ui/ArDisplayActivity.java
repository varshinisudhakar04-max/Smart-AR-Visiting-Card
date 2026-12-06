package com.smartar.visitingcard.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.animation.AnimationUtils;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.smartar.visitingcard.R;
import com.smartar.visitingcard.ar.ArCoreSupportManager;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivityArDisplayBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.ContactIntentHelper;
import com.smartar.visitingcard.util.InputValidator;
import com.smartar.visitingcard.util.TransitionHelper;

import java.io.File;
import java.util.concurrent.ExecutionException;

/**
 * Displays extracted visiting card details inside a floating glassmorphic AR HUD overlay
 * over the live CameraX preview, with ARCore availability check, 3D sensor parallax tracking,
 * one-tap contact actions, local save, edit, and export to phone contacts.
 */
public class ArDisplayActivity extends AppCompatActivity implements SensorEventListener {

    private ActivityArDisplayBinding binding;
    private VisitingCard currentCard;
    private CardDatabaseHelper dbHelper;
    private boolean showingSnapshot = false;
    private boolean hasSnapshotImage = false;

    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private boolean hasBaselineOrientation = false;
    private final float[] baselineOrientation = new float[3];
    private final float[] rotationMatrix = new float[9];
    private final float[] orientationAngles = new float[3];

    private final ActivityResultLauncher<Intent> editCardLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    VisitingCard updated = extractCardFromIntent(result.getData());
                    if (updated != null) {
                        currentCard = updated;
                        bindCardData();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityArDisplayBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);
        currentCard = extractCardFromIntent(getIntent());
        if (currentCard == null) {
            currentCard = new VisitingCard();
        }
        String extraPath = getIntent().getStringExtra(TransitionHelper.EXTRA_IMAGE_PATH);
        if (extraPath != null && !extraPath.isEmpty() && currentCard.getImagePath().isEmpty()) {
            currentCard.setImagePath(extraPath);
        }

        setupCameraAndBackground();
        setupArTracking();
        setupListeners();
        bindCardData();

        binding.arFloatingCard.setCameraDistance(14000f * getResources().getDisplayMetrics().density);
        binding.arFloatingCard.startAnimation(AnimationUtils.loadAnimation(this, R.anim.ar_card_enter));
    }

    @SuppressWarnings("deprecation")
    private VisitingCard extractCardFromIntent(Intent intent) {
        if (intent == null) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return intent.getSerializableExtra(TransitionHelper.EXTRA_CARD, VisitingCard.class);
        }
        return (VisitingCard) intent.getSerializableExtra(TransitionHelper.EXTRA_CARD);
    }

    private void setupCameraAndBackground() {
        String imgPath = currentCard.getImagePath();
        if (!imgPath.isEmpty()) {
            File file = new File(imgPath);
            if (file.exists()) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = 2;
                Bitmap bmp = BitmapFactory.decodeFile(imgPath, opts);
                if (bmp != null) {
                    binding.ivSnapshotBackground.setImageBitmap(bmp);
                    hasSnapshotImage = true;
                }
            }
        }

        boolean cameraGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;

        if (cameraGranted) {
            showingSnapshot = false;
            binding.arPreviewView.setVisibility(View.VISIBLE);
            binding.ivSnapshotBackground.setVisibility(View.GONE);
            binding.btnToggleBgMode.setVisibility(hasSnapshotImage ? View.VISIBLE : View.GONE);
            binding.btnToggleBgMode.setText(R.string.ar_mode_snapshot);
            startLiveArCamera();
        } else {
            showingSnapshot = true;
            binding.arPreviewView.setVisibility(View.GONE);
            binding.btnToggleBgMode.setVisibility(View.GONE);
            binding.ivSnapshotBackground.setVisibility(hasSnapshotImage ? View.VISIBLE : View.GONE);
        }
    }

    private void startLiveArCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                ProcessCameraProvider provider = future.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(binding.arPreviewView.getSurfaceProvider());
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview);
            } catch (ExecutionException | InterruptedException | IllegalArgumentException ignored) {
                if (hasSnapshotImage) {
                    switchBackgroundMode(true);
                }
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void switchBackgroundMode(boolean showSnapshot) {
        showingSnapshot = showSnapshot;
        if (showSnapshot && hasSnapshotImage) {
            binding.ivSnapshotBackground.setVisibility(View.VISIBLE);
            binding.arPreviewView.setVisibility(View.INVISIBLE);
            binding.btnToggleBgMode.setText(R.string.ar_mode_live);
        } else {
            binding.ivSnapshotBackground.setVisibility(View.GONE);
            binding.arPreviewView.setVisibility(View.VISIBLE);
            binding.btnToggleBgMode.setText(R.string.ar_mode_snapshot);
        }
    }

    private void setupArTracking() {
        ArCoreSupportManager.checkAvailability(this, (arCoreReady, statusLabel) ->
                runOnUiThread(() -> binding.tvArStatusChip.setText(statusLabel))
        );

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
    }

    private void setupListeners() {
        binding.btnBackAr.setOnClickListener(v -> finish());

        binding.btnToggleBgMode.setOnClickListener(v -> switchBackgroundMode(!showingSnapshot));

        binding.btnRecenterAr.setOnClickListener(v -> recenterArAnchor());

        // Row taps
        binding.rowPhone.setOnClickListener(v ->
                ContactIntentHelper.dialPhone(this, currentCard.getPhoneNumber()));
        binding.rowEmail.setOnClickListener(v ->
                ContactIntentHelper.sendEmail(this, currentCard.getEmail()));
        binding.rowWebsite.setOnClickListener(v ->
                ContactIntentHelper.openWebsite(this, currentCard.getWebsite()));

        // Primary contact actions
        binding.btnActionCall.setOnClickListener(v ->
                ContactIntentHelper.dialPhone(this, currentCard.getPhoneNumber()));
        binding.btnActionEmail.setOnClickListener(v ->
                ContactIntentHelper.sendEmail(this, currentCard.getEmail()));
        binding.btnActionWhatsApp.setOnClickListener(v ->
                ContactIntentHelper.openWhatsApp(this, currentCard.getEffectiveWhatsAppTarget()));
        binding.btnActionWebsite.setOnClickListener(v ->
                ContactIntentHelper.openWebsite(this, currentCard.getWebsite()));

        // Social icons
        binding.btnSocialLinkedin.setOnClickListener(v ->
                ContactIntentHelper.openSocialProfile(this, currentCard.getLinkedin(), InputValidator.SocialPlatform.LINKEDIN));
        binding.btnSocialInstagram.setOnClickListener(v ->
                ContactIntentHelper.openSocialProfile(this, currentCard.getInstagram(), InputValidator.SocialPlatform.INSTAGRAM));
        binding.btnSocialFacebook.setOnClickListener(v ->
                ContactIntentHelper.openSocialProfile(this, currentCard.getFacebook(), InputValidator.SocialPlatform.FACEBOOK));
        binding.btnSocialWhatsapp.setOnClickListener(v ->
                ContactIntentHelper.openWhatsApp(this, currentCard.getEffectiveWhatsAppTarget()));

        // Bottom dock actions
        binding.btnArSave.setOnClickListener(v -> saveCardLocally());

        binding.btnArEdit.setOnClickListener(v -> {
            Intent editIntent = new Intent(this, EditCardActivity.class);
            editIntent.putExtra(TransitionHelper.EXTRA_CARD, currentCard);
            editCardLauncher.launch(editIntent);
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnArAddPhoneContact.setOnClickListener(v -> confirmAndExportPhoneContact());

        binding.btnArScanAgain.setOnClickListener(v -> {
            Intent scanIntent = new Intent(this, CameraScanActivity.class);
            scanIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(scanIntent);
            TransitionHelper.applyFadeTransition(this);
            finish();
        });
    }

    private void bindCardData() {
        binding.tvArAvatar.setText(currentCard.getInitials());

        String displayName = !currentCard.getFullName().isEmpty()
                ? currentCard.getFullName()
                : (!currentCard.getCompanyName().isEmpty() ? currentCard.getCompanyName() : "Scanned Contact");
        binding.tvArName.setText(displayName);

        if (!currentCard.getDesignation().isEmpty()) {
            binding.tvArDesignation.setVisibility(View.VISIBLE);
            binding.tvArDesignation.setText(currentCard.getDesignation());
        } else {
            binding.tvArDesignation.setVisibility(View.GONE);
        }

        if (!currentCard.getCompanyName().isEmpty() && !currentCard.getCompanyName().equals(displayName)) {
            binding.tvArCompany.setVisibility(View.VISIBLE);
            binding.tvArCompany.setText(currentCard.getCompanyName());
        } else {
            binding.tvArCompany.setVisibility(View.GONE);
        }

        bindOptionalRow(binding.rowPhone, binding.tvArPhone, currentCard.getPhoneNumber());
        bindOptionalRow(binding.rowEmail, binding.tvArEmail, currentCard.getEmail());
        bindOptionalRow(binding.rowWebsite, binding.tvArWebsite, currentCard.getWebsite());
        bindOptionalRow(binding.rowAddress, binding.tvArAddress, currentCard.getOfficeAddress());

        binding.btnActionCall.setAlpha(InputValidator.isValidPhone(currentCard.getPhoneNumber()) ? 1.0f : 0.45f);
        binding.btnActionEmail.setAlpha(InputValidator.isValidEmail(currentCard.getEmail()) ? 1.0f : 0.45f);
        binding.btnActionWhatsApp.setAlpha(!currentCard.getEffectiveWhatsAppTarget().isEmpty() ? 1.0f : 0.45f);
        binding.btnActionWebsite.setAlpha(InputValidator.isValidWebsite(currentCard.getWebsite()) ? 1.0f : 0.45f);

        binding.btnSocialLinkedin.setAlpha(!currentCard.getLinkedin().isEmpty() ? 1.0f : 0.35f);
        binding.btnSocialInstagram.setAlpha(!currentCard.getInstagram().isEmpty() ? 1.0f : 0.35f);
        binding.btnSocialFacebook.setAlpha(!currentCard.getFacebook().isEmpty() ? 1.0f : 0.35f);
        binding.btnSocialWhatsapp.setAlpha(!currentCard.getEffectiveWhatsAppTarget().isEmpty() ? 1.0f : 0.35f);

        boolean saved = currentCard.isSavedInDb();
        binding.ivArSavedMark.setVisibility(saved ? View.VISIBLE : View.GONE);
        binding.btnArSave.setText(saved ? R.string.ar_saved_badge : R.string.ar_save_card);
    }

    private void bindOptionalRow(View row, android.widget.TextView tv, String value) {
        if (value == null || value.trim().isEmpty()) {
            row.setVisibility(View.GONE);
        } else {
            row.setVisibility(View.VISIBLE);
            tv.setText(value.trim());
        }
    }

    private void saveCardLocally() {
        if (!currentCard.hasAnyStructuredData()) {
            Toast.makeText(this, R.string.err_name_or_company_required, Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentCard.isSavedInDb()) {
            dbHelper.updateCard(currentCard);
        } else {
            dbHelper.insertCard(currentCard);
        }
        bindCardData();
        Toast.makeText(this, R.string.msg_card_saved, Toast.LENGTH_SHORT).show();
    }

    private void confirmAndExportPhoneContact() {
        String label = !currentCard.getFullName().isEmpty()
                ? currentCard.getFullName()
                : (!currentCard.getCompanyName().isEmpty() ? currentCard.getCompanyName() : "this contact");

        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_add_contact_title)
                .setMessage(getString(R.string.confirm_add_contact_msg, label))
                .setPositiveButton(R.string.confirm_continue, (dialog, which) ->
                        ContactIntentHelper.openAddToPhoneContacts(this, currentCard))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void recenterArAnchor() {
        hasBaselineOrientation = false;
        binding.arFloatingCard.animate()
                .rotationX(0f)
                .rotationY(0f)
                .translationX(0f)
                .translationY(0f)
                .setDuration(260L)
                .start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onPause() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        super.onPause();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) {
            return;
        }
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
        SensorManager.getOrientation(rotationMatrix, orientationAngles);

        if (!hasBaselineOrientation) {
            System.arraycopy(orientationAngles, 0, baselineOrientation, 0, 3);
            hasBaselineOrientation = true;
            return;
        }

        float deltaPitch = clamp((float) Math.toDegrees(orientationAngles[1] - baselineOrientation[1]), -12f, 12f);
        float deltaRoll = clamp((float) Math.toDegrees(orientationAngles[2] - baselineOrientation[2]), -12f, 12f);

        // Smooth spatial parallax effect for the floating AR panel
        binding.arFloatingCard.setRotationX(-deltaPitch * 0.45f);
        binding.arFloatingCard.setRotationY(deltaRoll * 0.45f);
        binding.arFloatingCard.setTranslationX(-deltaRoll * 1.4f);
        binding.arFloatingCard.setTranslationY(deltaPitch * 1.1f);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No action required
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
