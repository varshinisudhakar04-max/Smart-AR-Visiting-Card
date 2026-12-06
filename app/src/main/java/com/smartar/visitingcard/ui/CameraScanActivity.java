package com.smartar.visitingcard.ui;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.smartar.visitingcard.R;
import com.smartar.visitingcard.databinding.ActivityCameraScanBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.TransitionHelper;

import java.io.File;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Live CameraX scanning screen with visiting-card framing guide, tap-to-focus, torch toggle,
 * gallery import, and graceful permission-denial handling.
 */
public class CameraScanActivity extends AppCompatActivity {

    public static final String EXTRA_CAPTURE_FOR_REGISTRATION = "extra_capture_for_registration";

    private ActivityCameraScanBinding binding;
    private ImageCapture imageCapture;
    private Camera boundCamera;
    private boolean torchEnabled = false;
    private boolean permissionRequestedOnce = false;
    private boolean captureForRegistration = false;
    private ObjectAnimator laserAnimator;

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    showCameraUi();
                    startCamera();
                } else {
                    showPermissionDeniedUi();
                }
            });

    private final ActivityResultLauncher<String> galleryPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    launchProcessingWithUri(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCameraScanBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        captureForRegistration = getIntent().getBooleanExtra(EXTRA_CAPTURE_FOR_REGISTRATION, false);
        if (captureForRegistration) {
            binding.tvCameraTitle.setText(R.string.register_capture_title);
            binding.btnManualEntryQuick.setVisibility(View.INVISIBLE);
        }

        setupControls();
        startLaserAnimation();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasCameraPermission()) {
            showCameraUi();
            startCamera();
        } else if (!permissionRequestedOnce) {
            permissionRequestedOnce = true;
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        } else {
            showPermissionDeniedUi();
        }
    }

    private void setupControls() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnFlash.setOnClickListener(v -> toggleTorch());

        binding.btnCapture.setOnClickListener(v -> captureVisitingCard());

        binding.btnGallery.setOnClickListener(v -> galleryPickerLauncher.launch("image/*"));
        binding.btnDeniedGallery.setOnClickListener(v -> galleryPickerLauncher.launch("image/*"));

        binding.btnManualEntryQuick.setOnClickListener(v -> {
            Intent intent = new Intent(this, EditCardActivity.class);
            intent.putExtra(TransitionHelper.EXTRA_CARD, new VisitingCard());
            startActivity(intent);
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnGrantPermission.setOnClickListener(v ->
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA));

        binding.btnOpenSettings.setOnClickListener(v -> {
            Intent settingsIntent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            settingsIntent.setData(Uri.fromParts("package", getPackageName(), null));
            startActivity(settingsIntent);
        });

        binding.previewView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP && boundCamera != null) {
                MeteringPoint point = binding.previewView.getMeteringPointFactory()
                        .createPoint(event.getX(), event.getY());
                FocusMeteringAction action = new FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build();
                boundCamera.getCameraControl().startFocusAndMetering(action);
                v.performClick();
            }
            return true;
        });
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void showCameraUi() {
        binding.layoutPermissionDenied.setVisibility(View.GONE);
    }

    private void showPermissionDeniedUi() {
        binding.layoutPermissionDenied.setVisibility(View.VISIBLE);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(binding.previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .build();

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;
                cameraProvider.unbindAll();
                boundCamera = cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);

                boolean hasFlash = boundCamera.getCameraInfo().hasFlashUnit();
                binding.btnFlash.setVisibility(hasFlash ? View.VISIBLE : View.INVISIBLE);
                torchEnabled = false;
                binding.btnFlash.setImageResource(R.drawable.ic_flash_off);
            } catch (ExecutionException | InterruptedException | IllegalArgumentException e) {
                Toast.makeText(this, "Unable to initialize camera preview.", Toast.LENGTH_SHORT).show();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void toggleTorch() {
        if (boundCamera == null || !boundCamera.getCameraInfo().hasFlashUnit()) {
            return;
        }
        torchEnabled = !torchEnabled;
        boundCamera.getCameraControl().enableTorch(torchEnabled);
        binding.btnFlash.setImageResource(torchEnabled ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
    }

    private void captureVisitingCard() {
        if (imageCapture == null) {
            Toast.makeText(this, R.string.msg_capture_failed, Toast.LENGTH_SHORT).show();
            return;
        }

        binding.btnCapture.setEnabled(false);
        File outputFile = new File(getCacheDir(), "card_scan_" + System.currentTimeMillis() + ".jpg");
        ImageCapture.OutputFileOptions outputOptions = new ImageCapture.OutputFileOptions.Builder(outputFile).build();

        imageCapture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        binding.btnCapture.setEnabled(true);
                        if (captureForRegistration) {
                            Intent result = new Intent();
                            result.putExtra(TransitionHelper.EXTRA_IMAGE_PATH, outputFile.getAbsolutePath());
                            setResult(RESULT_OK, result);
                            finish();
                            return;
                        }
                        Intent intent = new Intent(CameraScanActivity.this, ScanningProcessingActivity.class);
                        intent.putExtra(TransitionHelper.EXTRA_IMAGE_PATH, outputFile.getAbsolutePath());
                        startActivity(intent);
                        TransitionHelper.applyFadeTransition(CameraScanActivity.this);
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        binding.btnCapture.setEnabled(true);
                        Toast.makeText(CameraScanActivity.this, R.string.msg_capture_failed, Toast.LENGTH_SHORT).show();
                    }
                }
        );
    }

    private void launchProcessingWithUri(Uri uri) {
        if (captureForRegistration) {
            Intent result = new Intent();
            result.putExtra(TransitionHelper.EXTRA_IMAGE_URI, uri.toString());
            setResult(RESULT_OK, result);
            finish();
            return;
        }
        Intent intent = new Intent(this, ScanningProcessingActivity.class);
        intent.putExtra(TransitionHelper.EXTRA_IMAGE_URI, uri.toString());
        startActivity(intent);
        TransitionHelper.applyFadeTransition(this);
    }

    private void startLaserAnimation() {
        binding.viewScannerFrame.post(() -> {
            int frameHeight = binding.viewScannerFrame.getHeight();
            if (frameHeight <= 0) {
                return;
            }
            float travel = Math.max(40f, frameHeight - 40f);
            laserAnimator = ObjectAnimator.ofFloat(binding.viewScanLaser, "translationY", 0f, travel);
            laserAnimator.setDuration(1800L);
            laserAnimator.setRepeatCount(ValueAnimator.INFINITE);
            laserAnimator.setRepeatMode(ValueAnimator.REVERSE);
            laserAnimator.setInterpolator(new LinearInterpolator());
            laserAnimator.start();
        });
    }

    @Override
    protected void onDestroy() {
        if (laserAnimator != null) {
            laserAnimator.cancel();
        }
        super.onDestroy();
    }
}
