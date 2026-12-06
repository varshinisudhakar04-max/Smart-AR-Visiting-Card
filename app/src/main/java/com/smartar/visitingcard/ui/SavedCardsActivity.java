package com.smartar.visitingcard.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.smartar.visitingcard.R;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivitySavedCardsBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.ContactIntentHelper;
import com.smartar.visitingcard.util.TransitionHelper;

import java.util.List;

/**
 * Displays all locally saved visiting cards with live search, AR preview, edit, call, and delete actions.
 */
public class SavedCardsActivity extends AppCompatActivity implements SavedCardAdapter.CardActionListener {

    private ActivitySavedCardsBinding binding;
    private CardDatabaseHelper dbHelper;
    private SavedCardAdapter adapter;
    private String currentQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySavedCardsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);
        adapter = new SavedCardAdapter(this);

        binding.rvSavedCards.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSavedCards.setAdapter(adapter);

        binding.btnBackSaved.setOnClickListener(v -> finish());

        binding.btnAddManual.setOnClickListener(v -> {
            Intent intent = new Intent(this, EditCardActivity.class);
            intent.putExtra(TransitionHelper.EXTRA_CARD, new VisitingCard());
            startActivity(intent);
            TransitionHelper.applyFadeTransition(this);
        });

        binding.btnScanFirstCard.setOnClickListener(v -> {
            startActivity(new Intent(this, CameraScanActivity.class));
            TransitionHelper.applyFadeTransition(this);
        });

        binding.etSearchCards.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s == null ? "" : s.toString();
                loadSavedCards();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadSavedCards();
    }

    private void loadSavedCards() {
        List<VisitingCard> cards = dbHelper.searchCards(currentQuery);
        adapter.submitList(cards);

        int totalCount = dbHelper.getCardCount();
        binding.tvSavedCountHeader.setText(getString(R.string.saved_count_format, totalCount));

        boolean empty = cards.isEmpty();
        binding.layoutEmptySaved.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvSavedCards.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onViewAr(VisitingCard card) {
        Intent intent = new Intent(this, ArDisplayActivity.class);
        intent.putExtra(TransitionHelper.EXTRA_CARD, card);
        startActivity(intent);
        TransitionHelper.applyFadeTransition(this);
    }

    @Override
    public void onCall(VisitingCard card) {
        ContactIntentHelper.dialPhone(this, card.getPhoneNumber());
    }

    @Override
    public void onEdit(VisitingCard card) {
        Intent intent = new Intent(this, EditCardActivity.class);
        intent.putExtra(TransitionHelper.EXTRA_CARD, card);
        startActivity(intent);
        TransitionHelper.applyFadeTransition(this);
    }

    @Override
    public void onDelete(VisitingCard card) {
        String label = !card.getFullName().isEmpty()
                ? card.getFullName()
                : (!card.getCompanyName().isEmpty() ? card.getCompanyName() : "this card");

        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_delete_title)
                .setMessage(getString(R.string.confirm_delete_msg, label))
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    dbHelper.deleteCard(card.getId());
                    Toast.makeText(this, R.string.msg_card_deleted, Toast.LENGTH_SHORT).show();
                    loadSavedCards();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
