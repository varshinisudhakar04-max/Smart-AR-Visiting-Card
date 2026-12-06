package com.smartar.visitingcard.ui;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.appcompat.app.AppCompatActivity;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.smartar.visitingcard.R;
import com.smartar.visitingcard.databinding.ActivityScanningProcessingBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.ocr.CardParser;
import com.smartar.visitingcard.util.TransitionHelper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Runs Google ML Kit on-device Text Recognition on the captured visiting card image,
 * parses structured fields, and transitions to the AR Information Display screen.
 */
public class ScanningProcessingActivity extends AppCompatActivity {

    private ActivityScanningProcessingBinding binding;
    private ObjectAnimator laserAnimator;
    private TextRecognizer textRecognizer;
    private String resolvedImagePath = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityScanningProcessingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

        binding.btnRetakePhoto.setOnClickListener(v -> finish());
        binding.btnEnterManually.setOnClickListener(v -> {
            VisitingCard manualCard = new VisitingCard();
            manualCard.setImagePath(resolvedImagePath);
            Intent intent = new Intent(this, EditCardActivity.class);
            intent.putExtra(TransitionHelper.EXTRA_CARD, manualCard);
            startActivity(intent);
            TransitionHelper.applyFadeTransition(this);
            finish();
        });

        startLaserAnimation();
        beginOcrPipeline();
    }

    private void beginOcrPipeline() {
        String pathExtra = getIntent().getStringExtra(TransitionHelper.EXTRA_IMAGE_PATH);
        String uriExtra = getIntent().getStringExtra(TransitionHelper.EXTRA_IMAGE_URI);

        Uri targetUri = null;
        if (pathExtra != null && !pathExtra.isEmpty()) {
            File file = new File(pathExtra);
            if (file.exists()) {
                resolvedImagePath = pathExtra;
                targetUri = Uri.fromFile(file);
            }
        } else if (uriExtra != null && !uriExtra.isEmpty()) {
            Uri pickedUri = Uri.parse(uriExtra);
            resolvedImagePath = copyUriToCache(pickedUri);
            if (!resolvedImagePath.isEmpty()) {
                targetUri = Uri.fromFile(new File(resolvedImagePath));
            } else {
                targetUri = pickedUri;
            }
        }

        if (targetUri == null) {
            showNoTextDetected();
            return;
        }

        displayPreviewThumbnail(targetUri);
        binding.tvProcessingStatus.setText(R.string.processing_step_ocr);

        try {
            InputImage inputImage = InputImage.fromFilePath(this, targetUri);
            textRecognizer.process(inputImage)
                    .addOnSuccessListener(visionText -> {
                        String rawText = visionText.getText();
                        if (rawText == null || rawText.trim().isEmpty()) {
                            showNoTextDetected();
                            return;
                        }

                        binding.tvProcessingStatus.setText(R.string.processing_step_parse);
                        VisitingCard parsedCard = CardParser.parse(rawText);
                        parsedCard.setImagePath(resolvedImagePath);

                        new Handler(Looper.getMainLooper()).postDelayed(() -> openArDisplay(parsedCard), 350L);
                    })
                    .addOnFailureListener(e -> showNoTextDetected());
        } catch (IOException e) {
            showNoTextDetected();
        }
    }

    private void openArDisplay(VisitingCard card) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Intent intent = new Intent(this, ArDisplayActivity.class);
        intent.putExtra(TransitionHelper.EXTRA_CARD, card);
        intent.putExtra(TransitionHelper.EXTRA_IMAGE_PATH, resolvedImagePath);
        startActivity(intent);
        TransitionHelper.applyFadeTransition(this);
        finish();
    }

    private void showNoTextDetected() {
        stopLaserAnimation();
        binding.progressScanning.setVisibility(View.GONE);
        binding.tvProcessingStatus.setVisibility(View.GONE);
        binding.viewLaserSweep.setVisibility(View.GONE);
        binding.layoutNoText.setVisibility(View.VISIBLE);
    }

    private void displayPreviewThumbnail(Uri uri) {
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream == null) {
                return;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = 2;
            Bitmap bitmap = BitmapFactory.decodeStream(stream, null, opts);
            if (bitmap != null) {
                binding.ivCapturedPreview.setImageBitmap(bitmap);
            }
        } catch (IOException ignored) {
        }
    }

    private String copyUriToCache(Uri uri) {
        File cacheFile = new File(getCacheDir(), "gallery_card_" + System.currentTimeMillis() + ".jpg");
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(cacheFile)) {
            if (in == null) {
                return "";
            }
            byte[] buffer = new byte[8192];
            int len;
            while ((len = in.read(buffer)) != -1) {
                out.write(buffer, 0, len);
            }
            return cacheFile.getAbsolutePath();
        } catch (IOException e) {
            return "";
        }
    }

    private void startLaserAnimation() {
        binding.framePreviewBox.post(() -> {
            int height = binding.framePreviewBox.getHeight();
            if (height <= 0) {
                return;
            }
            float travel = Math.max(40f, height - 36f);
            laserAnimator = ObjectAnimator.ofFloat(binding.viewLaserSweep, "translationY", 0f, travel);
            laserAnimator.setDuration(1400L);
            laserAnimator.setRepeatCount(ValueAnimator.INFINITE);
            laserAnimator.setRepeatMode(ValueAnimator.REVERSE);
            laserAnimator.setInterpolator(new LinearInterpolator());
            laserAnimator.start();
        });
    }

    private void stopLaserAnimation() {
        if (laserAnimator != null) {
            laserAnimator.cancel();
        }
    }

    @Override
    protected void onDestroy() {
        stopLaserAnimation();
        if (textRecognizer != null) {
            textRecognizer.close();
        }
        super.onDestroy();
    }
}
