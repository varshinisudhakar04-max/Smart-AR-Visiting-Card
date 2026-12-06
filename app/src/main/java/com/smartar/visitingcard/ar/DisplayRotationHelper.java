package com.smartar.visitingcard.ar;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.WindowManager;

import com.google.ar.core.Session;

/**
 * Tracks display rotation and viewport size changes to keep the ARCore Session display geometry synced.
 */
public final class DisplayRotationHelper implements DisplayManager.DisplayListener {

    private final DisplayManager displayManager;
    private final Display display;
    private boolean viewportChanged = false;
    private int viewportWidth = 0;
    private int viewportHeight = 0;

    public DisplayRotationHelper(Context context) {
        displayManager = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        WindowManager windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        display = windowManager != null ? windowManager.getDefaultDisplay() : null;
    }

    public void onResume() {
        if (displayManager != null) {
            displayManager.registerDisplayListener(this, null);
        }
    }

    public void onPause() {
        if (displayManager != null) {
            displayManager.unregisterDisplayListener(this);
        }
    }

    public void onSurfaceChanged(int width, int height) {
        viewportWidth = width;
        viewportHeight = height;
        viewportChanged = true;
    }

    public void updateSessionIfNeeded(Session session) {
        if (viewportChanged && display != null && viewportWidth > 0 && viewportHeight > 0) {
            session.setDisplayGeometry(display.getRotation(), viewportWidth, viewportHeight);
            viewportChanged = false;
        }
    }

    @Override
    public void onDisplayAdded(int displayId) {
    }

    @Override
    public void onDisplayRemoved(int displayId) {
    }

    @Override
    public void onDisplayChanged(int displayId) {
        viewportChanged = true;
    }
}
