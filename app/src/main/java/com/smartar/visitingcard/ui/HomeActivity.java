package com.smartar.visitingcard.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.smartar.visitingcard.R;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivityHomeBinding;
import com.smartar.visitingcard.util.TransitionHelper;

/**
 * Main hub providing quick access to scanning visiting cards, saved cards, and project overview.
 */
public class HomeActivity extends AppCompatActivity {

    private ActivityHomeBinding binding;
    private CardDatabaseHelper dbHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);

        binding.btnStartArScanner.setOnClickListener(v -> {
            startActivity(new Intent(this, ArScannerActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnRegisterNewCard.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterCardActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnRegisteredCards.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisteredCardsActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnScanCard.setOnClickListener(v -> {
            startActivity(new Intent(this, CameraScanActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnSavedCards.setOnClickListener(v -> {
            startActivity(new Intent(this, SavedCardsActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnAboutProject.setOnClickListener(v -> {
            startActivity(new Intent(this, AboutActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateSavedCardsBadge();
    }

    private void updateSavedCardsBadge() {
        int savedCount = dbHelper.getCardCount();
        if (savedCount > 0) {
            binding.tvSavedBadge.setVisibility(View.VISIBLE);
            binding.tvSavedBadge.setText(getString(R.string.saved_count_format, savedCount));
        } else {
            binding.tvSavedBadge.setVisibility(View.GONE);
        }

        int registeredCount = dbHelper.getRegisteredCardCount();
        binding.tvRegisteredBadge.setText(getString(R.string.registered_count_format, registeredCount));
    }
}
