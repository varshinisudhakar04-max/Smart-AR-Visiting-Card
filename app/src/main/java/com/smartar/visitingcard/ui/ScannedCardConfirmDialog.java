package com.smartar.visitingcard.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import com.smartar.visitingcard.R;
import com.smartar.visitingcard.ar.ArImageSuitabilityValidator;
import com.smartar.visitingcard.databinding.DialogConfirmScannedCardBinding;
import com.smartar.visitingcard.model.VisitingCard;
import com.smartar.visitingcard.ocr.OcrConfidenceEvaluator;
import com.smartar.visitingcard.util.InputValidator;

/**
 * Editable confirmation dialog displayed after ML Kit OCR extraction on any unregistered
 * visiting card, allowing review/editing before ARCore database registration or contact saving.
 */
public final class ScannedCardConfirmDialog {

    public interface ActionCallback {
        void onTrackRequested(VisitingCard confirmedCard, boolean persistPermanently, Controller controller);
        void onSaveContactOnly(VisitingCard confirmedCard);
        void onOpenFallbackContactView(VisitingCard confirmedCard);
        void onRetake();
    }

    public static final class Controller {
        private final Dialog dialog;
        private final DialogConfirmScannedCardBinding binding;

        Controller(Dialog dialog, DialogConfirmScannedCardBinding binding) {
            this.dialog = dialog;
            this.binding = binding;
        }

        public void dismiss() {
            if (dialog.isShowing()) {
                dialog.dismiss();
            }
        }

        public void setBusy(boolean busy) {
            binding.progressConfirmAr.setVisibility(busy ? View.VISIBLE : View.GONE);
            binding.btnConfirmSaveAndTrack.setEnabled(!busy);
            binding.btnConfirmTrackOnly.setEnabled(!busy);
            binding.btnConfirmSaveOnly.setEnabled(!busy);
            binding.btnConfirmFallbackView.setEnabled(!busy);
            binding.btnConfirmRetake.setEnabled(!busy);
        }

        public void showArTrackingFailure(String message) {
            setBusy(false);
            binding.tvConfirmArFailureBanner.setVisibility(View.VISIBLE);
            binding.tvConfirmArFailureBanner.setText(message);
            binding.btnConfirmSaveAndTrack.setEnabled(false);
            binding.btnConfirmTrackOnly.setEnabled(false);
            binding.btnConfirmSaveAndTrack.setAlpha(0.45f);
            binding.btnConfirmTrackOnly.setAlpha(0.45f);
        }
    }

    private ScannedCardConfirmDialog() {
    }

    public static void show(
            Context context,
            VisitingCard parsedCard,
            Bitmap croppedBitmap,
            OcrConfidenceEvaluator.Evaluation ocrEval,
            ArImageSuitabilityValidator.ValidationResult arEval,
            ActionCallback callback
    ) {
        DialogConfirmScannedCardBinding binding = DialogConfirmScannedCardBinding.inflate(LayoutInflater.from(context));

        if (croppedBitmap != null && !croppedBitmap.isRecycled()) {
            binding.ivConfirmCardThumb.setImageBitmap(croppedBitmap);
        }

        binding.tvConfirmOcrStatus.setText("OCR: " + ocrEval.getStatusMessage());
        int ocrColor = (!ocrEval.hasReadableText() || ocrEval.isUncertain())
                ? R.color.status_warning
                : R.color.accent_cyan;
        binding.tvConfirmOcrStatus.setTextColor(ContextCompat.getColor(context, ocrColor));

        if (arEval != null) {
            binding.tvConfirmArQuality.setText("AR Suitability: " + arEval.getStatusTitle() + " — " + arEval.getMessage());
            int arColor = arEval.isSuitable() ? R.color.status_success : R.color.status_warning;
            binding.tvConfirmArQuality.setTextColor(ContextCompat.getColor(context, arColor));
        }

        binding.etConfirmName.setText(parsedCard.getFullName());
        binding.etConfirmCompany.setText(parsedCard.getCompanyName());
        binding.etConfirmDesignation.setText(parsedCard.getDesignation());
        binding.etConfirmPhone.setText(parsedCard.getPhoneNumber());
        binding.etConfirmEmail.setText(parsedCard.getEmail());
        binding.etConfirmWebsite.setText(parsedCard.getWebsite());

        if (!parsedCard.getRawOcrText().isEmpty()) {
            binding.tvConfirmRawOcr.setText(parsedCard.getRawOcrText());
        } else {
            binding.btnConfirmRawOcr.setVisibility(View.GONE);
        }

        final boolean[] rawVisible = {false};
        binding.btnConfirmRawOcr.setOnClickListener(v -> {
            rawVisible[0] = !rawVisible[0];
            binding.tvConfirmRawOcr.setVisibility(rawVisible[0] ? View.VISIBLE : View.GONE);
        });

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(binding.getRoot())
                .setCancelable(true)
                .create();

        Controller controller = new Controller(dialog, binding);

        binding.btnConfirmSaveAndTrack.setOnClickListener(v -> {
            if (applyAndValidate(context, binding, parsedCard)) {
                controller.setBusy(true);
                callback.onTrackRequested(parsedCard, true, controller);
            }
        });

        binding.btnConfirmTrackOnly.setOnClickListener(v -> {
            if (applyAndValidate(context, binding, parsedCard)) {
                controller.setBusy(true);
                callback.onTrackRequested(parsedCard, false, controller);
            }
        });

        binding.btnConfirmSaveOnly.setOnClickListener(v -> {
            if (applyAndValidate(context, binding, parsedCard)) {
                callback.onSaveContactOnly(parsedCard);
                controller.dismiss();
            }
        });

        binding.btnConfirmFallbackView.setOnClickListener(v -> {
            if (applyAndValidate(context, binding, parsedCard)) {
                controller.dismiss();
                callback.onOpenFallbackContactView(parsedCard);
            }
        });

        binding.btnConfirmRetake.setOnClickListener(v -> {
            controller.dismiss();
            callback.onRetake();
        });

        dialog.setOnCancelListener(d -> callback.onRetake());
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static boolean applyAndValidate(
            Context context,
            DialogConfirmScannedCardBinding binding,
            VisitingCard card
    ) {
        binding.tilConfirmName.setError(null);
        binding.tilConfirmPhone.setError(null);
        binding.tilConfirmEmail.setError(null);
        binding.tilConfirmWebsite.setError(null);

        String name = textOf(binding.etConfirmName);
        String company = textOf(binding.etConfirmCompany);
        String designation = textOf(binding.etConfirmDesignation);
        String phone = textOf(binding.etConfirmPhone);
        String email = textOf(binding.etConfirmEmail);
        String website = textOf(binding.etConfirmWebsite);

        if (name.isEmpty() && company.isEmpty()) {
            binding.tilConfirmName.setError(context.getString(R.string.err_name_or_company_required));
            binding.etConfirmName.requestFocus();
            return false;
        }
        if (!phone.isEmpty() && !InputValidator.isValidPhone(phone)) {
            binding.tilConfirmPhone.setError(context.getString(R.string.err_invalid_phone));
            binding.etConfirmPhone.requestFocus();
            return false;
        }
        if (!email.isEmpty() && !InputValidator.isValidEmail(email)) {
            binding.tilConfirmEmail.setError(context.getString(R.string.err_invalid_email));
            binding.etConfirmEmail.requestFocus();
            return false;
        }
        if (!website.isEmpty() && !InputValidator.isValidWebsite(website)) {
            binding.tilConfirmWebsite.setError(context.getString(R.string.err_invalid_website));
            binding.etConfirmWebsite.requestFocus();
            return false;
        }

        card.setFullName(name);
        card.setCompanyName(company);
        card.setDesignation(designation);
        card.setPhoneNumber(phone);
        card.setEmail(email);
        card.setWebsite(website.isEmpty() ? "" : InputValidator.normalizeWebsiteUrl(website));
        if (card.getWhatsapp().isEmpty() && !phone.isEmpty()) {
            card.setWhatsapp(phone);
        }
        return true;
    }

    private static String textOf(com.google.android.material.textfield.TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }
}
