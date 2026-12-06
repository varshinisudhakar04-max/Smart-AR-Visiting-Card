package com.smartar.visitingcard.util;

import android.app.Activity;
import android.os.Build;

import com.smartar.visitingcard.R;

/**
 * Provides smooth cross-fade activity transitions across Android API levels.
 */
public final class TransitionHelper {

    public static final String EXTRA_CARD = "extra_visiting_card";
    public static final String EXTRA_IMAGE_URI = "extra_image_uri";
    public static final String EXTRA_IMAGE_PATH = "extra_image_path";

    private TransitionHelper() {
    }

    @SuppressWarnings("deprecation")
    public static void applyFadeTransition(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, R.anim.fade_in, R.anim.fade_out);
        } else {
            activity.overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        }
    }
}
