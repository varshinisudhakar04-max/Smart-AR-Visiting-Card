package com.smartar.visitingcard.util;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.ContactsContract;
import android.widget.Toast;

import com.smartar.visitingcard.R;
import com.smartar.visitingcard.model.VisitingCard;

/**
 * Launches real Android system intents for calling, emailing, WhatsApp, browsing, social profiles,
 * and pre-filling the device Contacts app.
 */
public final class ContactIntentHelper {

    private ContactIntentHelper() {
    }

    public static void dialPhone(Context context, String rawPhone) {
        String dialNumber = InputValidator.normalizePhoneForDial(rawPhone);
        if (dialNumber.isEmpty()) {
            Toast.makeText(context, R.string.msg_no_valid_phone, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(dialNumber)));
        launchSafely(context, intent, context.getString(R.string.msg_no_dialer_app));
    }

    public static void sendEmail(Context context, String email) {
        if (!InputValidator.isValidEmail(email)) {
            Toast.makeText(context, R.string.msg_no_valid_email, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("mailto:" + Uri.encode(email.trim())));
        launchSafely(context, intent, context.getString(R.string.msg_no_email_app));
    }

    public static void openWhatsApp(Context context, String target) {
        String url = InputValidator.normalizeSocialUrl(target, InputValidator.SocialPlatform.WHATSAPP);
        if (url.isEmpty()) {
            Toast.makeText(context, R.string.msg_no_valid_whatsapp, Toast.LENGTH_SHORT).show();
            return;
        }

        PackageManager pm = context.getPackageManager();
        boolean hasWhatsApp = isPackageInstalled(pm, "com.whatsapp") || isPackageInstalled(pm, "com.whatsapp.w4b");
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        if (hasWhatsApp) {
            if (isPackageInstalled(pm, "com.whatsapp")) {
                intent.setPackage("com.whatsapp");
            } else {
                intent.setPackage("com.whatsapp.w4b");
            }
        }

        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            // Fallback to browser wa.me link if specific package didn't handle it
            Intent webIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            launchSafely(context, webIntent, context.getString(R.string.msg_whatsapp_unavailable));
        }
    }

    public static void openWebsite(Context context, String rawUrl) {
        if (!InputValidator.isValidWebsite(rawUrl)) {
            Toast.makeText(context, R.string.msg_no_valid_website, Toast.LENGTH_SHORT).show();
            return;
        }
        openExternalUrl(context, InputValidator.normalizeWebsiteUrl(rawUrl), context.getString(R.string.msg_no_browser_app));
    }

    public static void openSocialProfile(Context context, String rawValue, InputValidator.SocialPlatform platform) {
        String url = InputValidator.normalizeSocialUrl(rawValue, platform);
        if (url.isEmpty()) {
            Toast.makeText(context, R.string.msg_social_link_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        openExternalUrl(context, url, context.getString(R.string.msg_no_browser_app));
    }

    public static void openAddToPhoneContacts(Context context, VisitingCard card) {
        Intent intent = new Intent(ContactsContract.Intents.Insert.ACTION);
        intent.setType(ContactsContract.RawContacts.CONTENT_TYPE);

        if (!card.getFullName().isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.NAME, card.getFullName());
        }
        if (!card.getCompanyName().isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.COMPANY, card.getCompanyName());
        }
        if (!card.getDesignation().isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.JOB_TITLE, card.getDesignation());
        }
        if (!card.getPhoneNumber().isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.PHONE, card.getPhoneNumber());
            intent.putExtra(ContactsContract.Intents.Insert.PHONE_TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_WORK);
        }
        if (!card.getEmail().isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.EMAIL, card.getEmail());
            intent.putExtra(ContactsContract.Intents.Insert.EMAIL_TYPE, ContactsContract.CommonDataKinds.Email.TYPE_WORK);
        }
        if (!card.getOfficeAddress().isEmpty()) {
            intent.putExtra(ContactsContract.Intents.Insert.POSTAL, card.getOfficeAddress());
            intent.putExtra(ContactsContract.Intents.Insert.POSTAL_TYPE, ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK);
        }

        StringBuilder notes = new StringBuilder();
        if (!card.getWebsite().isEmpty()) {
            notes.append("Website: ").append(card.getWebsite()).append("\n");
        }
        if (!card.getLinkedin().isEmpty()) {
            notes.append("LinkedIn: ").append(card.getLinkedin()).append("\n");
        }
        if (!card.getInstagram().isEmpty()) {
            notes.append("Instagram: ").append(card.getInstagram()).append("\n");
        }
        if (!card.getFacebook().isEmpty()) {
            notes.append("Facebook: ").append(card.getFacebook()).append("\n");
        }
        if (!card.getWhatsapp().isEmpty()) {
            notes.append("WhatsApp: ").append(card.getWhatsapp());
        }
        if (notes.length() > 0) {
            intent.putExtra(ContactsContract.Intents.Insert.NOTES, notes.toString().trim());
        }

        launchSafely(context, intent, context.getString(R.string.msg_no_contacts_app));
    }

    private static void openExternalUrl(Context context, String url, String fallbackMessage) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        launchSafely(context, intent, fallbackMessage);
    }

    private static void launchSafely(Context context, Intent intent, String errorMessage) {
        try {
            context.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show();
        }
    }

    private static boolean isPackageInstalled(PackageManager pm, String packageName) {
        try {
            pm.getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
