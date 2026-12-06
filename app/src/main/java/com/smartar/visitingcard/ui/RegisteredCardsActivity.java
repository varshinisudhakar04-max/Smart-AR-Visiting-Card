package com.smartar.visitingcard.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.smartar.visitingcard.R;
import com.smartar.visitingcard.ar.DynamicAugmentedImageDbManager;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivityRegisteredCardsBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.ContactIntentHelper;
import com.smartar.visitingcard.util.TransitionHelper;

import java.util.List;

/**
 * Displays all cards registered in the ARCore Augmented Images database (including the
 * default Alex Johnson sample card and user-registered cards) with search and deletion.
 */
public class RegisteredCardsActivity extends AppCompatActivity implements RegisteredCardAdapter.Listener {

    private ActivityRegisteredCardsBinding binding;
    private CardDatabaseHelper dbHelper;
    private RegisteredCardAdapter adapter;
    private String searchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisteredCardsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);
        adapter = new RegisteredCardAdapter(this);

        binding.rvRegisteredCards.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRegisteredCards.setAdapter(adapter);

        binding.btnBackRegistered.setOnClickListener(v -> finish());
        binding.btnAddRegisteredCard.setOnClickListener(v -> openRegisterScreen());
        binding.btnEmptyRegisterNew.setOnClickListener(v -> openRegisterScreen());

        binding.btnLaunchArFromRegistered.setOnClickListener(v -> {
            startActivity(new Intent(this, ArScannerActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.etSearchRegistered.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString();
                refreshCards();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCards();
    }

    private void openRegisterScreen() {
        startActivity(new Intent(this, RegisterCardActivity.class));
        TransitionHelper.applyFadeTransition(this);
    }

    private void refreshCards() {
        List<VisitingCard> cards = dbHelper.searchRegisteredCards(searchQuery);
        adapter.submitList(cards);

        int total = dbHelper.getRegisteredCardCount();
        binding.tvRegisteredCount.setText(getString(R.string.registered_count_format, total));

        boolean empty = cards.isEmpty();
        binding.layoutEmptyRegistered.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvRegisteredCards.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onCardClicked(VisitingCard card) {
        ImageView preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setPadding(24, 24, 24, 12);
        Bitmap bmp = DynamicAugmentedImageDbManager.loadCardBitmap(this, card);
        if (bmp != null) {
            preview.setImageBitmap(bmp);
        }

        String details = "ID: " + card.getUniqueId() + "\n"
                + (card.getCompanyName().isEmpty() ? "" : "Company: " + card.getCompanyName() + "\n")
                + (card.getDesignation().isEmpty() ? "" : "Role: " + card.getDesignation() + "\n")
                + (card.getPhoneNumber().isEmpty() ? "" : "Phone: " + card.getPhoneNumber() + "\n")
                + (card.getEmail().isEmpty() ? "" : "Email: " + card.getEmail());

        new AlertDialog.Builder(this)
                .setTitle(card.getFullName().isEmpty() ? "Registered Card" : card.getFullName())
                .setMessage(details.trim())
                .setView(preview)
                .setPositiveButton(R.string.btn_start_ar_scanner, (d, w) -> {
                    startActivity(new Intent(this, ArScannerActivity.class));
                    TransitionHelper.applyFadeTransition(this);
                })
                .setNegativeButton("Close", null)
                .show();
    }

    @Override
    public void onCallClicked(VisitingCard card) {
        ContactIntentHelper.dialPhone(this, card.getPhoneNumber());
    }

    @Override
    public void onDeleteClicked(VisitingCard card) {
        if (card.isSampleTarget()) {
            Toast.makeText(this, "Default Alex Johnson sample target cannot be deleted.", Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_delete_registered_title)
                .setMessage(getString(R.string.confirm_delete_registered_msg, card.getFullName()))
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    int deleted = dbHelper.deleteRegisteredCardByUniqueId(card.getUniqueId());
                    if (deleted > 0) {
                        DynamicAugmentedImageDbManager.deleteStoredCardImage(card.getImagePath());
                        DynamicAugmentedImageDbManager.markDatabaseDirty(this);
                        Toast.makeText(this, R.string.msg_registered_card_deleted, Toast.LENGTH_SHORT).show();
                        refreshCards();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
