package com.smartar.visitingcard.ar;

import android.app.Activity;
import android.content.Context;

import com.google.ar.core.ArCoreApk;
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException;

/**
 * Checks Google ARCore availability safely so AR spatial features enhance supported devices
 * without blocking non-ARCore devices.
 */
public final class ArCoreSupportManager {

    public interface AvailabilityCallback {
        void onAvailabilityChecked(boolean arCoreReady, String statusLabel);
    }

    private ArCoreSupportManager() {
    }

    public static void checkAvailability(Context context, AvailabilityCallback callback) {
        try {
            ArCoreApk.getInstance().checkAvailabilityAsync(context, availability -> {
                if (availability.isSupported()) {
                    if (availability == ArCoreApk.Availability.SUPPORTED_INSTALLED) {
                        callback.onAvailabilityChecked(true, "ARCore Spatial Active");
                    } else {
                        callback.onAvailabilityChecked(false, "ARCore Ready (Install Services)");
                    }
                } else {
                    callback.onAvailabilityChecked(false, "AR Sensor HUD Active");
                }
            });
        } catch (Throwable t) {
            callback.onAvailabilityChecked(false, "AR Sensor HUD Active");
        }
    }

    public static boolean promptArCoreInstallIfSupported(Activity activity) {
        try {
            ArCoreApk.InstallStatus status = ArCoreApk.getInstance().requestInstall(activity, true);
            return status == ArCoreApk.InstallStatus.INSTALLED;
        } catch (UnavailableUserDeclinedInstallationException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }
}
