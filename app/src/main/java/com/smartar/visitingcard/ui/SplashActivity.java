package com.smartar.visitingcard.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.OvershootInterpolator;

import androidx.appcompat.app.AppCompatActivity;

import com.smartar.visitingcard.databinding.ActivitySplashBinding;
import com.smartar.visitingcard.util.TransitionHelper;

/**
 * Animated splash screen introducing Smart AR Visiting Card.
 */
public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DELAY_MS = 1600L;

    private ActivitySplashBinding binding;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable navigateRunnable = this::openHomeScreen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        playEntranceAnimation();
        handler.postDelayed(navigateRunnable, SPLASH_DELAY_MS);
    }

    private void playEntranceAnimation() {
        binding.ivSplashLogo.setScaleX(0.7f);
        binding.ivSplashLogo.setScaleY(0.7f);
        binding.ivSplashLogo.setAlpha(0f);
        binding.ivSplashLogo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(750L)
                .setInterpolator(new OvershootInterpolator(1.2f))
                .start();

        binding.tvSplashTitle.setAlpha(0f);
        binding.tvSplashTitle.setTranslationY(20f);
        binding.tvSplashTitle.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(220L)
                .setDuration(550L)
                .start();

        binding.tvSplashTagline.setAlpha(0f);
        binding.tvSplashTagline.animate()
                .alpha(1f)
                .setStartDelay(420L)
                .setDuration(500L)
                .start();
    }

    private void openHomeScreen() {
        Intent intent = new Intent(this, HomeActivity.class);
        startActivity(intent);
        TransitionHelper.applyFadeTransition(this);
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(navigateRunnable);
        super.onDestroy();
    }
}
