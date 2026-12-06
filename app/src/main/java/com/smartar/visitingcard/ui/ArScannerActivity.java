package com.smartar.visitingcard.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.Image;
import android.net.Uri;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.AugmentedImage;
import com.google.ar.core.Camera;
import com.google.ar.core.Config;
import com.google.ar.core.Frame;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.NotYetAvailableException;
import com.google.ar.core.exceptions.UnavailableApkTooOldException;
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException;
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException;
import com.google.ar.core.exceptions.UnavailableSdkTooOldException;
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.smartar.visitingcard.R;
import com.smartar.visitingcard.ar.ArBackgroundRenderer;
import com.smartar.visitingcard.ar.ArCameraImageUtils;
import com.smartar.visitingcard.ar.ArImageSuitabilityValidator;
import com.smartar.visitingcard.ar.ArWorldCardPanel;
import com.smartar.visitingcard.ar.DisplayRotationHelper;
import com.smartar.visitingcard.ar.DynamicAugmentedImageDbManager;
import com.smartar.visitingcard.ar.RegisteredCardRegistry;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivityArScannerBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.ocr.CardParser;
import com.smartar.visitingcard.ocr.OcrConfidenceEvaluator;
import com.smartar.visitingcard.util.ContactIntentHelper;
import com.smartar.visitingcard.util.InputValidator;
import com.smartar.visitingcard.util.TransitionHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Genuine ARCore Augmented Images scanner featuring:
 * - Separate colourful floating 3D AR labels anchored around the physical visiting card
 * - Interactive 3D Phone, Email, Website, and Social labels that follow the card's 6DoF pose
 * - Universal scanning of unregistered cards via off-thread YUV crop + ML Kit OCR + confirmation
 * - Non-blocking background AR database compilation and reconfiguration to prevent ANRs
 */
public class ArScannerActivity extends AppCompatActivity implements GLSurfaceView.Renderer {

    private enum UiTrackingState {
        SEARCHING,
        OCR_PROCESSING,
        TRACKING,
        TRACKING_LOST
    }

    private static final class TrackedCardEntry {
        VisitingCard card;
        final ArWorldCardPanel panel = new ArWorldCardPanel();
        final float[] modelMatrix = new float[16];
        Anchor anchor;
        float extentX = RegisteredCardRegistry.SAMPLE_CARD_PHYSICAL_WIDTH_METERS;
        float extentZ = 0.051f;
        boolean activelyTracked = false;
        boolean glInitialized = false;

        TrackedCardEntry(VisitingCard card) {
            this.card = card;
        }

        void ensureGlCreated() {
            if (!glInitialized) {
                panel.createOnGlThread();
                glInitialized = true;
            }
        }

        void detachAnchor() {
            if (anchor != null) {
                anchor.detach();
                anchor = null;
            }
            activelyTracked = false;
        }

        void releaseOnGlThread() {
            detachAnchor();
            if (glInitialized) {
                panel.releaseOnGlThread();
                glInitialized = false;
            }
        }
    }

    private ActivityArScannerBinding binding;
    private DisplayRotationHelper displayRotationHelper;
    private CardDatabaseHelper dbHelper;
    private TextRecognizer textRecognizer;
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final Object sessionLock = new Object();

    private final ArBackgroundRenderer backgroundRenderer = new ArBackgroundRenderer();
    private final Map<String, TrackedCardEntry> trackedEntries = new HashMap<>();

    private Session arSession;
    private volatile boolean isActivityResumed = false;
    private volatile boolean sessionDbReady = false;
    private boolean userRequestedInstall = true;
    private boolean permissionRequestedOnce = false;
    private boolean arCoreUnavailable = false;
    private boolean hasEverDetectedCard = false;

    private volatile boolean captureUniversalFrameRequested = false;
    private volatile int captureRetryBudget = 0;
    private volatile boolean universalScanBusy = false;
    private volatile float reticleNormLeft = 0.08f;
    private volatile float reticleNormTop = 0.25f;
    private volatile float reticleNormRight = 0.92f;
    private volatile float reticleNormBottom = 0.65f;

    private volatile VisitingCard primaryTrackedCard = RegisteredCardRegistry.createAlexJohnsonCard();
    private final float[] viewMatrix = new float[16];
    private final float[] projMatrix = new float[16];
    private volatile boolean anyPanelDrawn = false;
    private volatile int surfaceWidth = 0;
    private volatile int surfaceHeight = 0;
    private UiTrackingState lastUiState = null;
    private String lastSummaryText = "";

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    binding.layoutArUnavailable.setVisibility(View.GONE);
                    initializeAndResumeArSession();
                } else {
                    showCameraPermissionError();
                }
            });

    private final ActivityResultLauncher<Intent> editTrackedLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    VisitingCard updated = extractCardFromIntent(result.getData());
                    if (updated != null) {
                        applyUpdatedCardToTrackedEntry(updated);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityArScannerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);
        displayRotationHelper = new DisplayRotationHelper(this);
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        setupGlSurfaceView();
        setupUiControls();
    }

    private void setupGlSurfaceView() {
        binding.arSurfaceView.setPreserveEGLContextOnPause(true);
        binding.arSurfaceView.setEGLContextClientVersion(2);
        binding.arSurfaceView.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        binding.arSurfaceView.setRenderer(this);
        binding.arSurfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        binding.arSurfaceView.setWillNotDraw(false);

        binding.arSurfaceView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP && anyPanelDrawn) {
                float tx = event.getX();
                float ty = event.getY();
                binding.arSurfaceView.queueEvent(() -> handle3DPanelTap(tx, ty));
                v.performClick();
            }
            return true;
        });
    }

    private void setupUiControls() {
        binding.btnBackArScanner.setOnClickListener(v -> finish());

        binding.btnSampleCardPreview.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisteredCardsActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnUniversalScanCard.setOnClickListener(v -> triggerUniversalCardCapture());

        binding.btnTrackedCall.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.CALL));
        binding.btnTrackedEmail.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.EMAIL));
        binding.btnTrackedWhatsApp.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.WHATSAPP));
        binding.btnTrackedInstagram.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.INSTAGRAM));
        binding.btnTrackedLinkedin.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.LINKEDIN));
        binding.btnTrackedFacebook.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.FACEBOOK));
        binding.btnTrackedWebsite.setOnClickListener(v -> dispatchAction(primaryTrackedCard, ArWorldCardPanel.PanelAction.WEBSITE));

        binding.btnTrackedEdit.setOnClickListener(v -> {
            VisitingCard card = primaryTrackedCard;
            if (card == null) {
                return;
            }
            Intent intent = new Intent(this, EditCardActivity.class);
            intent.putExtra(TransitionHelper.EXTRA_CARD, card);
            editTrackedLauncher.launch(intent);
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnTrackedSave.setOnClickListener(v -> saveCurrentlyTrackedCard());
    }

    private void saveCurrentlyTrackedCard() {
        VisitingCard card = primaryTrackedCard;
        if (card == null) {
            return;
        }
        if (DynamicAugmentedImageDbManager.isSessionOnlyCard(card.getUniqueId())) {
            boolean promoted = DynamicAugmentedImageDbManager.promoteRuntimeCardToPersistent(this, card);
            if (promoted) {
                Toast.makeText(this, "Card saved permanently for future AR & Saved Contacts!", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        VisitingCard copy = new VisitingCard();
        copy.setFullName(card.getFullName());
        copy.setCompanyName(card.getCompanyName());
        copy.setDesignation(card.getDesignation());
        copy.setPhoneNumber(card.getPhoneNumber());
        copy.setEmail(card.getEmail());
        copy.setWebsite(card.getWebsite());
        copy.setInstagram(card.getInstagram());
        copy.setLinkedin(card.getLinkedin());
        copy.setFacebook(card.getFacebook());
        copy.setWhatsapp(card.getWhatsapp());
        copy.setOfficeAddress(card.getOfficeAddress());
        dbHelper.insertCard(copy);
        Toast.makeText(this, R.string.msg_card_saved, Toast.LENGTH_SHORT).show();
    }

    private void triggerUniversalCardCapture() {
        if (arSession == null || universalScanBusy || !sessionDbReady) {
            return;
        }
        updateReticleNormalizedBounds();
        universalScanBusy = true;
        captureRetryBudget = 6;
        captureUniversalFrameRequested = true;
        updateUiTrackingState(UiTrackingState.OCR_PROCESSING, null);
    }

    private void updateReticleNormalizedBounds() {
        int viewW = binding.arSurfaceView.getWidth();
        int viewH = binding.arSurfaceView.getHeight();
        if (viewW <= 0 || viewH <= 0 || binding.viewUniversalReticle.getWidth() <= 0) {
            return;
        }
        int[] surfaceLoc = new int[2];
        int[] reticleLoc = new int[2];
        binding.arSurfaceView.getLocationOnScreen(surfaceLoc);
        binding.viewUniversalReticle.getLocationOnScreen(reticleLoc);

        float left = (reticleLoc[0] - surfaceLoc[0]) / (float) viewW;
        float top = (reticleLoc[1] - surfaceLoc[1]) / (float) viewH;
        float right = (reticleLoc[0] - surfaceLoc[0] + binding.viewUniversalReticle.getWidth()) / (float) viewW;
        float bottom = (reticleLoc[1] - surfaceLoc[1] + binding.viewUniversalReticle.getHeight()) / (float) viewH;

        reticleNormLeft = clamp01(left);
        reticleNormTop = clamp01(top);
        reticleNormRight = clamp01(Math.max(left + 0.1f, right));
        reticleNormBottom = clamp01(Math.max(top + 0.1f, bottom));
    }

    @Override
    protected void onResume() {
        super.onResume();
        isActivityResumed = true;
        if (!hasCameraPermission()) {
            if (!permissionRequestedOnce) {
                permissionRequestedOnce = true;
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            } else {
                showCameraPermissionError();
            }
            return;
        }

        binding.layoutArUnavailable.setVisibility(View.GONE);
        initializeAndResumeArSession();
    }

    @Override
    protected void onPause() {
        isActivityResumed = false;
        captureUniversalFrameRequested = false;
        // Stop GLSurfaceView first so the GL thread exits onDrawFrame cleanly before pausing ARCore
        binding.arSurfaceView.onPause();
        displayRotationHelper.onPause();
        synchronized (sessionLock) {
            if (arSession != null) {
                arSession.pause();
            }
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        isActivityResumed = false;
        clearAllTrackedEntries(true);
        synchronized (sessionLock) {
            if (arSession != null) {
                arSession.close();
                arSession = null;
            }
        }
        if (textRecognizer != null) {
            textRecognizer.close();
        }
        backgroundExecutor.shutdownNow();
        super.onDestroy();
    }

    private void initializeAndResumeArSession() {
        if (arCoreUnavailable) {
            return;
        }

        try {
            boolean needsConfigure;
            synchronized (sessionLock) {
                boolean newlyCreated = false;
                if (arSession == null) {
                    ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);
                    if (!availability.isSupported()) {
                        showArCoreError(
                                getString(R.string.ar_unsupported_title),
                                getString(R.string.ar_unsupported_desc),
                                true
                        );
                        arCoreUnavailable = true;
                        return;
                    }

                    ArCoreApk.InstallStatus installStatus = ArCoreApk.getInstance().requestInstall(this, userRequestedInstall);
                    if (installStatus == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                        userRequestedInstall = false;
                        return;
                    }

                    arSession = new Session(this);
                    ArCameraImageUtils.selectBestCpuResolutionConfig(arSession);
                    newlyCreated = true;
                }

                needsConfigure = newlyCreated || !sessionDbReady || DynamicAugmentedImageDbManager.isDatabaseDirty(this);
                if (!needsConfigure) {
                    arSession.resume();
                }
            }

            if (needsConfigure) {
                binding.tvArDbInfo.setText(R.string.ar_db_preparing);
                configureSessionDatabaseInBackground();
            } else {
                binding.arSurfaceView.onResume();
                displayRotationHelper.onResume();
                updateUiTrackingState(hasEverDetectedCard ? UiTrackingState.TRACKING_LOST : UiTrackingState.SEARCHING, null);
            }

        } catch (UnavailableArcoreNotInstalledException | UnavailableUserDeclinedInstallationException e) {
            showArCoreError(
                    getString(R.string.ar_install_required_title),
                    getString(R.string.ar_install_required_desc),
                    true
            );
        } catch (UnavailableApkTooOldException e) {
            showArCoreError(getString(R.string.ar_unsupported_title), "Please update Google Play Services for AR.", true);
        } catch (UnavailableSdkTooOldException e) {
            showArCoreError(getString(R.string.ar_unsupported_title), "This app requires a newer ARCore SDK.", true);
        } catch (UnavailableDeviceNotCompatibleException e) {
            arCoreUnavailable = true;
            showArCoreError(getString(R.string.ar_unsupported_title), getString(R.string.ar_unsupported_desc), true);
        } catch (CameraNotAvailableException e) {
            showArCoreError("Camera Not Available", "Close other camera apps and reopen the AR scanner.", false);
        }
    }

    /**
     * Builds/deserializes the ARCore AugmentedImageDatabase on a background thread so
     * onResume never blocks the UI thread or triggers an ANR.
     */
    private void configureSessionDatabaseInBackground() {
        backgroundExecutor.execute(() -> {
            Session sessionSnapshot;
            synchronized (sessionLock) {
                sessionSnapshot = arSession;
            }
            if (sessionSnapshot == null) {
                return;
            }

            try {
                // Heavy I/O and feature extraction runs WITHOUT holding sessionLock
                DynamicAugmentedImageDbManager.BuildOutcome outcome =
                        DynamicAugmentedImageDbManager.loadOrRebuildDatabase(this, sessionSnapshot);

                synchronized (sessionLock) {
                    if (arSession == null || arSession != sessionSnapshot) {
                        return;
                    }
                    clearAllTrackedEntries(false);
                    Config config = new Config(arSession);
                    config.setFocusMode(Config.FocusMode.AUTO);
                    config.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
                    config.setAugmentedImageDatabase(outcome.getDatabase());
                    arSession.configure(config);
                    sessionDbReady = true;
                    if (isActivityResumed) {
                        arSession.resume();
                    }
                }

                int count = outcome.getRegisteredCount();
                runOnUiThread(() -> {
                    if (!isActivityResumed || isFinishing() || isDestroyed()) {
                        return;
                    }
                    binding.tvArDbInfo.setText(getString(R.string.ar_db_registered_format, count));
                    binding.arSurfaceView.onResume();
                    displayRotationHelper.onResume();
                    updateUiTrackingState(hasEverDetectedCard ? UiTrackingState.TRACKING_LOST : UiTrackingState.SEARCHING, null);
                    if (!outcome.getSkippedNames().isEmpty()) {
                        Toast.makeText(
                                this,
                                "Skipped low-quality image(s): " + String.join(", ", outcome.getSkippedNames()),
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
            } catch (CameraNotAvailableException e) {
                runOnUiThread(() -> showArCoreError("Camera Not Available", "Close other camera apps and reopen the AR scanner.", false));
            } catch (Throwable t) {
                runOnUiThread(() -> showArCoreError("Image Database Error", "Could not build ARCore Augmented Images database.", false));
            }
        });
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.03f, 0.04f, 0.10f, 1.0f);
        backgroundRenderer.createOnGlThread();
        synchronized (trackedEntries) {
            for (TrackedCardEntry entry : trackedEntries.values()) {
                entry.glInitialized = false;
            }
        }
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        surfaceWidth = width;
        surfaceHeight = height;
        displayRotationHelper.onSurfaceChanged(width, height);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        if (!sessionDbReady) {
            return;
        }

        Frame frame;
        Camera camera;
        synchronized (sessionLock) {
            Session session = arSession;
            if (session == null || !isActivityResumed) {
                return;
            }
            try {
                displayRotationHelper.updateSessionIfNeeded(session);
                session.setCameraTextureName(backgroundRenderer.getTextureId());

                frame = session.update();
                camera = frame.getCamera();
                backgroundRenderer.draw(frame);

                if (captureUniversalFrameRequested) {
                    snapshotCpuFrameQuickly(frame);
                }
            } catch (Throwable ignored) {
                anyPanelDrawn = false;
                return;
            }
        }

        if (camera.getTrackingState() != TrackingState.TRACKING) {
            anyPanelDrawn = false;
            return;
        }

        camera.getViewMatrix(viewMatrix, 0);
        camera.getProjectionMatrix(projMatrix, 0, 0.01f, 100.0f);

        processAugmentedImages(frame);

        VisitingCard firstTrackedCard = null;
        boolean drewAtLeastOne = false;

        synchronized (trackedEntries) {
            for (TrackedCardEntry entry : trackedEntries.values()) {
                if (entry.activelyTracked && entry.anchor != null
                        && entry.anchor.getTrackingState() == TrackingState.TRACKING) {
                    entry.ensureGlCreated();
                    entry.anchor.getPose().toMatrix(entry.modelMatrix, 0);
                    entry.panel.draw(entry.modelMatrix, viewMatrix, projMatrix, entry.extentX, entry.extentZ);
                    drewAtLeastOne = true;
                    if (firstTrackedCard == null) {
                        firstTrackedCard = entry.card;
                    }
                }
            }
        }

        anyPanelDrawn = drewAtLeastOne;
        if (drewAtLeastOne && firstTrackedCard != null) {
            primaryTrackedCard = firstTrackedCard;
            updateUiTrackingState(UiTrackingState.TRACKING, firstTrackedCard);
        } else if (!universalScanBusy) {
            updateUiTrackingState(
                    hasEverDetectedCard ? UiTrackingState.TRACKING_LOST : UiTrackingState.SEARCHING,
                    null
            );
        }
    }

    /**
     * Copies raw YUV bytes in ~2ms on the GL thread, closes the ARCore Image immediately,
     * and dispatches JPEG cropping + rotation + ML Kit OCR to the background executor.
     */
    private void snapshotCpuFrameQuickly(Frame frame) {
        try (Image cpuImage = frame.acquireCameraImage()) {
            captureUniversalFrameRequested = false;
            ArCameraImageUtils.CapturedFrameData snapshot = ArCameraImageUtils.snapshotFrameForBackgroundCrop(
                    frame,
                    cpuImage,
                    reticleNormLeft,
                    reticleNormTop,
                    reticleNormRight,
                    reticleNormBottom
            );
            if (snapshot == null) {
                onUniversalCaptureFailed("Could not capture camera frame. Try again in brighter lighting.");
                return;
            }
            backgroundExecutor.execute(() -> decodeCropAndRunOcr(snapshot));
        } catch (NotYetAvailableException e) {
            captureRetryBudget--;
            if (captureRetryBudget <= 0) {
                captureUniversalFrameRequested = false;
                onUniversalCaptureFailed("Camera image not ready yet. Hold steady and tap Scan Any Card again.");
            }
        } catch (Throwable t) {
            captureUniversalFrameRequested = false;
            onUniversalCaptureFailed("Camera capture failed: " + t.getMessage());
        }
    }

    private void decodeCropAndRunOcr(ArCameraImageUtils.CapturedFrameData snapshot) {
        Bitmap cropped = snapshot.decodeCroppedUprightBitmap();
        if (cropped == null) {
            onUniversalCaptureFailed("Could not decode cropped card image. Please try again.");
            return;
        }
        processUniversalCardOcr(cropped);
    }

    private void processUniversalCardOcr(Bitmap croppedBitmap) {
        ArImageSuitabilityValidator.ValidationResult arEval = ArImageSuitabilityValidator.validate(croppedBitmap);
        InputImage mlInput = InputImage.fromBitmap(croppedBitmap, 0);

        textRecognizer.process(mlInput)
                .addOnSuccessListener(visionText -> {
                    String rawText = visionText.getText();
                    VisitingCard parsed = CardParser.parse(rawText);
                    parsed.setUniqueId("scan_" + CardDatabaseHelper.generateUniqueCardId());
                    parsed.setPhysicalWidthMeters(RegisteredCardRegistry.SAMPLE_CARD_PHYSICAL_WIDTH_METERS);

                    OcrConfidenceEvaluator.Evaluation ocrEval = OcrConfidenceEvaluator.evaluate(parsed, rawText);

                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            croppedBitmap.recycle();
                            return;
                        }
                        showConfirmationDialog(parsed, croppedBitmap, ocrEval, arEval);
                    });
                })
                .addOnFailureListener(e -> {
                    VisitingCard empty = new VisitingCard();
                    empty.setUniqueId("scan_" + CardDatabaseHelper.generateUniqueCardId());
                    empty.setPhysicalWidthMeters(RegisteredCardRegistry.SAMPLE_CARD_PHYSICAL_WIDTH_METERS);
                    OcrConfidenceEvaluator.Evaluation ocrEval = OcrConfidenceEvaluator.evaluate(empty, "");

                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            croppedBitmap.recycle();
                            return;
                        }
                        showConfirmationDialog(empty, croppedBitmap, ocrEval, arEval);
                    });
                });
    }

    private void showConfirmationDialog(
            VisitingCard parsedCard,
            Bitmap croppedBitmap,
            OcrConfidenceEvaluator.Evaluation ocrEval,
            ArImageSuitabilityValidator.ValidationResult arEval
    ) {
        ScannedCardConfirmDialog.show(
                this,
                parsedCard,
                croppedBitmap,
                ocrEval,
                arEval,
                new ScannedCardConfirmDialog.ActionCallback() {
                    @Override
                    public void onTrackRequested(
                            VisitingCard confirmedCard,
                            boolean persistPermanently,
                            ScannedCardConfirmDialog.Controller controller
                    ) {
                        registerScannedCardInAr(confirmedCard, croppedBitmap, persistPermanently, controller);
                    }

                    @Override
                    public void onSaveContactOnly(VisitingCard confirmedCard) {
                        dbHelper.insertCard(confirmedCard);
                        Toast.makeText(
                                ArScannerActivity.this,
                                "Contact saved locally (without 3D AR tracking).",
                                Toast.LENGTH_LONG
                        ).show();
                        if (!croppedBitmap.isRecycled()) {
                            croppedBitmap.recycle();
                        }
                        universalScanBusy = false;
                        updateUiTrackingState(UiTrackingState.SEARCHING, null);
                    }

                    @Override
                    public void onOpenFallbackContactView(VisitingCard confirmedCard) {
                        String cachedPath = saveBitmapToTempCache(croppedBitmap, confirmedCard.getUniqueId());
                        if (!cachedPath.isEmpty()) {
                            confirmedCard.setImagePath(cachedPath);
                        }
                        if (!croppedBitmap.isRecycled()) {
                            croppedBitmap.recycle();
                        }
                        universalScanBusy = false;
                        Intent fallbackIntent = new Intent(ArScannerActivity.this, ArDisplayActivity.class);
                        fallbackIntent.putExtra(TransitionHelper.EXTRA_CARD, confirmedCard);
                        fallbackIntent.putExtra(TransitionHelper.EXTRA_IMAGE_PATH, cachedPath);
                        startActivity(fallbackIntent);
                        TransitionHelper.applyFadeTransition(ArScannerActivity.this);
                    }

                    @Override
                    public void onRetake() {
                        if (!croppedBitmap.isRecycled()) {
                            croppedBitmap.recycle();
                        }
                        universalScanBusy = false;
                        updateUiTrackingState(
                                hasEverDetectedCard ? UiTrackingState.TRACKING_LOST : UiTrackingState.SEARCHING,
                                null
                        );
                    }
                }
        );
    }

    private String saveBitmapToTempCache(Bitmap bitmap, String uniqueId) {
        if (bitmap == null || bitmap.isRecycled()) {
            return "";
        }
        File outFile = new File(getCacheDir(), "fallback_" + uniqueId + ".jpg");
        try (FileOutputStream out = new FileOutputStream(outFile)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
            return outFile.getAbsolutePath();
        } catch (IOException e) {
            return "";
        }
    }

    private void registerScannedCardInAr(
            VisitingCard confirmedCard,
            Bitmap croppedBitmap,
            boolean persistPermanently,
            ScannedCardConfirmDialog.Controller controller
    ) {
        backgroundExecutor.execute(() -> {
            Session sessionSnapshot;
            synchronized (sessionLock) {
                sessionSnapshot = arSession;
            }
            if (sessionSnapshot == null) {
                runOnUiThread(() -> controller.showArTrackingFailure("ARCore session is not active."));
                return;
            }

            // Build updated database OFF sessionLock so GL thread and onPause never freeze
            DynamicAugmentedImageDbManager.RuntimeAddResult result =
                    DynamicAugmentedImageDbManager.registerRuntimeCard(
                            this,
                            sessionSnapshot,
                            confirmedCard,
                            croppedBitmap,
                            persistPermanently
                    );

            if (!result.isSuccess() || result.getDatabase() == null) {
                runOnUiThread(() -> {
                    controller.showArTrackingFailure(result.getErrorMessage());
                    binding.tvArTrackingStatus.setText(R.string.ar_status_ar_rejected);
                });
                return;
            }

            // Acquire sessionLock ONLY for the brief pause -> configure -> resume window
            try {
                synchronized (sessionLock) {
                    if (arSession == null || arSession != sessionSnapshot) {
                        return;
                    }
                    arSession.pause();
                    clearAllTrackedEntries(false);
                    Config config = arSession.getConfig();
                    config.setAugmentedImageDatabase(result.getDatabase());
                    arSession.configure(config);
                    if (isActivityResumed) {
                        arSession.resume();
                    }
                }
            } catch (Throwable t) {
                synchronized (sessionLock) {
                    try {
                        if (arSession != null && isActivityResumed) {
                            arSession.resume();
                        }
                    } catch (Throwable ignored) {
                    }
                }
                runOnUiThread(() -> controller.showArTrackingFailure(
                        "ARCore could not reconfigure tracking database: " + t.getMessage()));
                return;
            }

            runOnUiThread(() -> {
                binding.tvArDbInfo.setText(getString(R.string.ar_db_registered_format, result.getTotalCount()));
                controller.dismiss();
                if (!croppedBitmap.isRecycled()) {
                    croppedBitmap.recycle();
                }
                universalScanBusy = false;
                updateUiTrackingState(UiTrackingState.SEARCHING, null);
                Toast.makeText(
                        this,
                        persistPermanently
                                ? "Saved & registered! Point camera at the card to anchor floating labels."
                                : "Registered for this AR session! Point camera at the card.",
                        Toast.LENGTH_LONG
                ).show();
            });
        });
    }

    private void onUniversalCaptureFailed(String message) {
        runOnUiThread(() -> {
            universalScanBusy = false;
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            updateUiTrackingState(
                    hasEverDetectedCard ? UiTrackingState.TRACKING_LOST : UiTrackingState.SEARCHING,
                    null
            );
        });
    }

    private void processAugmentedImages(Frame frame) {
        Collection<AugmentedImage> updatedImages = frame.getUpdatedTrackables(AugmentedImage.class);
        if (updatedImages.isEmpty()) {
            return;
        }

        synchronized (trackedEntries) {
            for (AugmentedImage image : updatedImages) {
                String uniqueId = image.getName();
                if (image.getTrackingState() == TrackingState.TRACKING
                        && image.getTrackingMethod() == AugmentedImage.TrackingMethod.FULL_TRACKING) {
                    hasEverDetectedCard = true;
                    float ex = image.getExtentX() > 0f
                            ? image.getExtentX()
                            : RegisteredCardRegistry.SAMPLE_CARD_PHYSICAL_WIDTH_METERS;
                    float ez = image.getExtentZ() > 0f ? image.getExtentZ() : 0.051f;

                    TrackedCardEntry entry = trackedEntries.get(uniqueId);
                    if (entry == null) {
                        VisitingCard matchedCard = resolveCardByUniqueId(uniqueId);
                        entry = new TrackedCardEntry(matchedCard);
                        entry.extentX = ex;
                        entry.extentZ = ez;
                        entry.panel.prepareCardLabels(matchedCard, ex, ez);
                        trackedEntries.put(uniqueId, entry);
                    } else {
                        entry.extentX = ex;
                        entry.extentZ = ez;
                    }

                    Pose detectedPose = image.getCenterPose();
                    if (entry.anchor == null || hasPoseMovedSignificantly(entry.anchor.getPose(), detectedPose)) {
                        entry.detachAnchor();
                        entry.anchor = image.createAnchor(detectedPose);
                    }
                    entry.activelyTracked = true;
                } else {
                    TrackedCardEntry existing = trackedEntries.get(uniqueId);
                    if (existing != null) {
                        existing.detachAnchor();
                    }
                }
            }
        }
    }

    private VisitingCard resolveCardByUniqueId(String uniqueId) {
        VisitingCard persisted = dbHelper.getRegisteredCardByUniqueId(uniqueId);
        if (persisted != null) {
            return persisted;
        }
        VisitingCard runtime = DynamicAugmentedImageDbManager.getSessionRuntimeCard(uniqueId);
        if (runtime != null) {
            return runtime;
        }
        return RegisteredCardRegistry.getCardForImageName(uniqueId);
    }

    private void applyUpdatedCardToTrackedEntry(VisitingCard updated) {
        primaryTrackedCard = updated;
        DynamicAugmentedImageDbManager.updateSessionRuntimeCard(updated);
        synchronized (trackedEntries) {
            TrackedCardEntry entry = trackedEntries.get(updated.getUniqueId());
            if (entry != null) {
                entry.card = updated;
                entry.panel.prepareCardLabels(updated, entry.extentX, entry.extentZ);
            }
        }
        updateUiTrackingState(UiTrackingState.TRACKING, updated);
    }

    private void handle3DPanelTap(float touchX, float touchY) {
        if (!anyPanelDrawn) {
            return;
        }
        synchronized (trackedEntries) {
            for (TrackedCardEntry entry : trackedEntries.values()) {
                if (entry.activelyTracked && entry.anchor != null
                        && entry.anchor.getTrackingState() == TrackingState.TRACKING) {
                    ArWorldCardPanel.PanelAction action = entry.panel.hitTest(
                            touchX,
                            touchY,
                            surfaceWidth,
                            surfaceHeight,
                            entry.modelMatrix,
                            viewMatrix,
                            projMatrix
                    );
                    if (action != null) {
                        VisitingCard targetCard = entry.card;
                        primaryTrackedCard = targetCard;
                        runOnUiThread(() -> dispatchAction(targetCard, action));
                        return;
                    }
                }
            }
        }
    }

    private void dispatchAction(VisitingCard card, ArWorldCardPanel.PanelAction action) {
        if (card == null) {
            return;
        }
        switch (action) {
            case CALL:
                ContactIntentHelper.dialPhone(this, card.getPhoneNumber());
                break;
            case EMAIL:
                ContactIntentHelper.sendEmail(this, card.getEmail());
                break;
            case WHATSAPP:
                ContactIntentHelper.openWhatsApp(this, card.getEffectiveWhatsAppTarget());
                break;
            case INSTAGRAM:
                ContactIntentHelper.openSocialProfile(this, card.getInstagram(), InputValidator.SocialPlatform.INSTAGRAM);
                break;
            case LINKEDIN:
                ContactIntentHelper.openSocialProfile(this, card.getLinkedin(), InputValidator.SocialPlatform.LINKEDIN);
                break;
            case FACEBOOK:
                ContactIntentHelper.openSocialProfile(this, card.getFacebook(), InputValidator.SocialPlatform.FACEBOOK);
                break;
            case WEBSITE:
                ContactIntentHelper.openWebsite(this, card.getWebsite());
                break;
            case SOCIAL_PRIMARY:
                openPrimarySocialAction(card);
                break;
        }
    }

    private void openPrimarySocialAction(VisitingCard card) {
        if (!card.getLinkedin().isEmpty()) {
            ContactIntentHelper.openSocialProfile(this, card.getLinkedin(), InputValidator.SocialPlatform.LINKEDIN);
        } else if (!card.getInstagram().isEmpty()) {
            ContactIntentHelper.openSocialProfile(this, card.getInstagram(), InputValidator.SocialPlatform.INSTAGRAM);
        } else if (!card.getFacebook().isEmpty()) {
            ContactIntentHelper.openSocialProfile(this, card.getFacebook(), InputValidator.SocialPlatform.FACEBOOK);
        } else {
            ContactIntentHelper.openWhatsApp(this, card.getEffectiveWhatsAppTarget());
        }
    }

    private void updateUiTrackingState(UiTrackingState newState, VisitingCard card) {
        String summary = card == null ? "" : buildSummary(card);
        if (newState == lastUiState && summary.equals(lastSummaryText)) {
            return;
        }
        lastUiState = newState;
        lastSummaryText = summary;

        runOnUiThread(() -> {
            switch (newState) {
                case SEARCHING:
                    binding.tvArTrackingStatus.setText(R.string.ar_status_searching);
                    binding.tvArTrackingStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_cyan));
                    binding.tvArTrackingStatus.setBackgroundResource(R.drawable.bg_cyan_pill);
                    binding.viewUniversalReticle.setVisibility(View.VISIBLE);
                    binding.layoutSearchingHint.setVisibility(View.VISIBLE);
                    binding.tvSearchingPrompt.setText(R.string.ar_searching_instruction);
                    binding.btnUniversalScanCard.setEnabled(true);
                    binding.layoutTrackedActions.setVisibility(View.GONE);
                    break;

                case OCR_PROCESSING:
                    binding.tvArTrackingStatus.setText(R.string.ar_status_ocr_processing);
                    binding.tvArTrackingStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_violet_bright));
                    binding.tvArTrackingStatus.setBackgroundResource(R.drawable.bg_violet_pill);
                    binding.viewUniversalReticle.setVisibility(View.VISIBLE);
                    binding.layoutSearchingHint.setVisibility(View.VISIBLE);
                    binding.btnUniversalScanCard.setEnabled(false);
                    binding.layoutTrackedActions.setVisibility(View.GONE);
                    break;

                case TRACKING:
                    binding.tvArTrackingStatus.setText(R.string.ar_status_detected);
                    binding.tvArTrackingStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success));
                    binding.tvArTrackingStatus.setBackgroundResource(R.drawable.bg_cyan_pill);
                    binding.viewUniversalReticle.setVisibility(View.GONE);
                    binding.layoutSearchingHint.setVisibility(View.GONE);
                    binding.layoutTrackedActions.setVisibility(View.VISIBLE);
                    binding.tvTrackedCardSummary.setText(summary);
                    break;

                case TRACKING_LOST:
                    binding.tvArTrackingStatus.setText(R.string.ar_status_lost);
                    binding.tvArTrackingStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warning));
                    binding.tvArTrackingStatus.setBackgroundResource(R.drawable.bg_violet_pill);
                    binding.viewUniversalReticle.setVisibility(View.VISIBLE);
                    binding.layoutSearchingHint.setVisibility(View.VISIBLE);
                    binding.tvSearchingPrompt.setText(R.string.ar_lost_instruction);
                    binding.btnUniversalScanCard.setEnabled(true);
                    binding.layoutTrackedActions.setVisibility(View.GONE);
                    break;
            }
        });
    }

    private static String buildSummary(VisitingCard card) {
        StringBuilder sb = new StringBuilder();
        sb.append(card.getFullName().isEmpty() ? card.getUniqueId() : card.getFullName());
        if (!card.getDesignation().isEmpty()) {
            sb.append(" • ").append(card.getDesignation());
        }
        if (!card.getCompanyName().isEmpty()) {
            sb.append(" • ").append(card.getCompanyName());
        }
        return sb.toString();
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

    private void showCameraPermissionError() {
        binding.layoutArUnavailable.setVisibility(View.VISIBLE);
        binding.tvArErrorTitle.setText(R.string.permission_camera_title);
        binding.tvArErrorMessage.setText(R.string.permission_camera_desc);
        binding.btnArErrorPrimary.setText(R.string.btn_grant_permission);
        binding.btnArErrorSecondary.setText(R.string.btn_open_settings);

        binding.btnArErrorPrimary.setOnClickListener(v ->
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA));
        binding.btnArErrorSecondary.setOnClickListener(v -> {
            Intent settingsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            settingsIntent.setData(Uri.fromParts("package", getPackageName(), null));
            startActivity(settingsIntent);
        });
    }

    private void showArCoreError(String title, String message, boolean offerOcrFallback) {
        binding.layoutArUnavailable.setVisibility(View.VISIBLE);
        binding.tvArErrorTitle.setText(title);
        binding.tvArErrorMessage.setText(message);

        if (offerOcrFallback) {
            binding.btnArErrorPrimary.setText(R.string.btn_use_ocr_scanner);
            binding.btnArErrorPrimary.setOnClickListener(v -> {
                startActivity(new Intent(this, CameraScanActivity.class));
                finish();
            });
            binding.btnArErrorSecondary.setText(R.string.cancel);
            binding.btnArErrorSecondary.setOnClickListener(v -> finish());
        } else {
            binding.btnArErrorPrimary.setText(R.string.cancel);
            binding.btnArErrorPrimary.setOnClickListener(v -> finish());
            binding.btnArErrorSecondary.setVisibility(View.GONE);
        }
    }

    private void clearAllTrackedEntries(boolean releaseGlTextures) {
        synchronized (trackedEntries) {
            for (TrackedCardEntry entry : trackedEntries.values()) {
                if (releaseGlTextures) {
                    entry.releaseOnGlThread();
                } else {
                    entry.detachAnchor();
                }
            }
            trackedEntries.clear();
        }
    }

    private static boolean hasPoseMovedSignificantly(Pose oldPose, Pose newPose) {
        float dx = oldPose.tx() - newPose.tx();
        float dy = oldPose.ty() - newPose.ty();
        float dz = oldPose.tz() - newPose.tz();
        float distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > 0.000009f) {
            return true;
        }
        float dot = oldPose.qx() * newPose.qx()
                + oldPose.qy() * newPose.qy()
                + oldPose.qz() * newPose.qz()
                + oldPose.qw() * newPose.qw();
        return Math.abs(dot) < 0.9995f;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }
}
