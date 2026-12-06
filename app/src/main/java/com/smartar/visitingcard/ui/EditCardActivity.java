package com.smartar.visitingcard.ui;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.smartar.visitingcard.R;
import com.smartar.visitingcard.data.CardDatabaseHelper;
import com.smartar.visitingcard.databinding.ActivityEditCardBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.util.InputValidator;
import com.smartar.visitingcard.util.TransitionHelper;

/**
 * Allows users to inspect raw OCR text, edit and validate all extracted fields,
 * and save or update the visiting card locally.
 */
public class EditCardActivity extends AppCompatActivity {

    private ActivityEditCardBinding binding;
    private VisitingCard editingCard;
    private CardDatabaseHelper dbHelper;
    private boolean rawOcrExpanded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEditCardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        dbHelper = CardDatabaseHelper.getInstance(this);
        editingCard = extractCardFromIntent(getIntent());
        if (editingCard == null) {
            editingCard = new VisitingCard();
        }

        populateFields();
        setupListeners();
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

    private void populateFields() {
        binding.etFullName.setText(editingCard.getFullName());
        binding.etDesignation.setText(editingCard.getDesignation());
        binding.etCompany.setText(editingCard.getCompanyName());
        binding.etPhone.setText(editingCard.getPhoneNumber());
        binding.etEmail.setText(editingCard.getEmail());
        binding.etWebsite.setText(editingCard.getWebsite());
        binding.etAddress.setText(editingCard.getOfficeAddress());
        binding.etWhatsapp.setText(editingCard.getWhatsapp());
        binding.etLinkedin.setText(editingCard.getLinkedin());
        binding.etInstagram.setText(editingCard.getInstagram());
        binding.etFacebook.setText(editingCard.getFacebook());

        if (!editingCard.getRawOcrText().isEmpty()) {
            binding.btnToggleRawOcr.setVisibility(View.VISIBLE);
            binding.tvRawOcrText.setText(editingCard.getRawOcrText());
        } else {
            binding.btnToggleRawOcr.setVisibility(View.GONE);
            binding.tvRawOcrText.setVisibility(View.GONE);
        }
    }

    private void setupListeners() {
        binding.btnBackEdit.setOnClickListener(v -> finish());

        binding.btnToggleRawOcr.setOnClickListener(v -> {
            rawOcrExpanded = !rawOcrExpanded;
            binding.tvRawOcrText.setVisibility(rawOcrExpanded ? View.VISIBLE : View.GONE);
        });

        binding.btnSaveCard.setOnClickListener(v -> {
            if (!validateAndApplyInputs()) {
                return;
            }
            persistCard();
            Toast.makeText(this, R.string.msg_card_saved, Toast.LENGTH_SHORT).show();

            Intent resultIntent = new Intent();
            resultIntent.putExtra(TransitionHelper.EXTRA_CARD, editingCard);
            setResult(RESULT_OK, resultIntent);
            finish();
        });

        binding.btnSaveAndViewAr.setOnClickListener(v -> {
            if (!validateAndApplyInputs()) {
                return;
            }
            persistCard();
            Toast.makeText(this, R.string.msg_card_saved, Toast.LENGTH_SHORT).show();

            Intent arIntent = new Intent(this, ArDisplayActivity.class);
            arIntent.putExtra(TransitionHelper.EXTRA_CARD, editingCard);
            startActivity(arIntent);
            TransitionHelper.applyFadeTransition(this);
            finish();
        });
    }

    private boolean validateAndApplyInputs() {
        clearErrors();

        String name = textOf(binding.etFullName);
        String designation = textOf(binding.etDesignation);
        String company = textOf(binding.etCompany);
        String phone = textOf(binding.etPhone);
        String email = textOf(binding.etEmail);
        String website = textOf(binding.etWebsite);
        String address = textOf(binding.etAddress);
        String whatsapp = textOf(binding.etWhatsapp);
        String linkedin = textOf(binding.etLinkedin);
        String instagram = textOf(binding.etInstagram);
        String facebook = textOf(binding.etFacebook);

        if (name.isEmpty() && company.isEmpty()) {
            binding.tilFullName.setError(getString(R.string.err_name_or_company_required));
            binding.etFullName.requestFocus();
            return false;
        }

        if (!phone.isEmpty() && !InputValidator.isValidPhone(phone)) {
            binding.tilPhone.setError(getString(R.string.err_invalid_phone));
            binding.etPhone.requestFocus();
            return false;
        }

        if (!email.isEmpty() && !InputValidator.isValidEmail(email)) {
            binding.tilEmail.setError(getString(R.string.err_invalid_email));
            binding.etEmail.requestFocus();
            return false;
        }

        if (!website.isEmpty() && !InputValidator.isValidWebsite(website)) {
            binding.tilWebsite.setError(getString(R.string.err_invalid_website));
            binding.etWebsite.requestFocus();
            return false;
        }

        editingCard.setFullName(name);
        editingCard.setDesignation(designation);
        editingCard.setCompanyName(company);
        editingCard.setPhoneNumber(phone);
        editingCard.setEmail(email);
        editingCard.setWebsite(website.isEmpty() ? "" : InputValidator.normalizeWebsiteUrl(website));
        editingCard.setOfficeAddress(address);
        editingCard.setWhatsapp(whatsapp);
        editingCard.setLinkedin(linkedin.isEmpty() ? "" : InputValidator.normalizeSocialUrl(linkedin, InputValidator.SocialPlatform.LINKEDIN));
        editingCard.setInstagram(instagram.isEmpty() ? "" : InputValidator.normalizeSocialUrl(instagram, InputValidator.SocialPlatform.INSTAGRAM));
        editingCard.setFacebook(facebook.isEmpty() ? "" : InputValidator.normalizeSocialUrl(facebook, InputValidator.SocialPlatform.FACEBOOK));
        return true;
    }

    private void persistCard() {
        if (editingCard.isSavedInDb()) {
            dbHelper.updateCard(editingCard);
        } else {
            dbHelper.insertCard(editingCard);
        }
    }

    private void clearErrors() {
        binding.tilFullName.setError(null);
        binding.tilPhone.setError(null);
        binding.tilEmail.setError(null);
        binding.tilWebsite.setError(null);
    }

    private static String textOf(com.google.android.material.textfield.TextInputEditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }
}
