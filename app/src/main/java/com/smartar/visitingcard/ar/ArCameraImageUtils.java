package com.smartar.visitingcard.ar;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.media.Image;

import com.google.ar.core.CameraConfig;
import com.google.ar.core.CameraConfigFilter;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import com.google.ar.core.Session;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * Extracts CPU camera frames from an active ARCore Session quickly on the GL thread
 * (copying raw YUV bytes and closing the Image immediately) and performs JPEG cropping
 * and rotation off-thread to prevent UI or GL freezes.
 */
public final class ArCameraImageUtils {

    /**
     * Lightweight snapshot of an ARCore CPU frame that owns its own copied NV21 byte buffer
     * so the underlying android.media.Image can be closed immediately on the GL thread.
     */
    public static final class CapturedFrameData {
        private final byte[] nv21;
        private final int imgWidth;
        private final int imgHeight;
        private final int cropLeft;
        private final int cropTop;
        private final int cropRight;
        private final int cropBottom;
        private final int rotateDegrees;

        CapturedFrameData(
                byte[] nv21,
                int imgWidth,
                int imgHeight,
                int cropLeft,
                int cropTop,
                int cropRight,
                int cropBottom,
                int rotateDegrees
        ) {
            this.nv21 = nv21;
            this.imgWidth = imgWidth;
            this.imgHeight = imgHeight;
            this.cropLeft = cropLeft;
            this.cropTop = cropTop;
            this.cropRight = cropRight;
            this.cropBottom = cropBottom;
            this.rotateDegrees = rotateDegrees;
        }

        /**
         * Decodes and crops the upright Bitmap. Safe to call on a background thread.
         */
        public Bitmap decodeCroppedUprightBitmap() {
            YuvImage yuvImage = new YuvImage(nv21, ImageFormat.NV21, imgWidth, imgHeight, null);
            ByteArrayOutputStream jpegOut = new ByteArrayOutputStream();
            if (!yuvImage.compressToJpeg(new Rect(cropLeft, cropTop, cropRight, cropBottom), 94, jpegOut)) {
                return null;
            }
            byte[] jpegBytes = jpegOut.toByteArray();
            Bitmap cropped = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.length);
            if (cropped == null || rotateDegrees == 0) {
                return cropped;
            }

            Matrix matrix = new Matrix();
            matrix.postRotate(rotateDegrees);
            Bitmap upright = Bitmap.createBitmap(
                    cropped, 0, 0, cropped.getWidth(), cropped.getHeight(), matrix, true);
            if (upright != cropped) {
                cropped.recycle();
            }
            return upright;
        }
    }

    private ArCameraImageUtils() {
    }

    /**
     * Selects the highest-resolution CPU image CameraConfig supported by the device so OCR
     * can read small visiting-card typography accurately.
     */
    public static void selectBestCpuResolutionConfig(Session session) {
        try {
            CameraConfigFilter filter = new CameraConfigFilter(session);
            List<CameraConfig> configs = session.getSupportedCameraConfigs(filter);
            if (configs == null || configs.isEmpty()) {
                return;
            }
            CameraConfig best = configs.get(0);
            int bestPixels = best.getImageSize().getWidth() * best.getImageSize().getHeight();
            for (CameraConfig cfg : configs) {
                int pixels = cfg.getImageSize().getWidth() * cfg.getImageSize().getHeight();
                if (pixels > bestPixels) {
                    best = cfg;
                    bestPixels = pixels;
                }
            }
            session.setCameraConfig(best);
        } catch (Throwable ignored) {
            // Fall back to default ARCore CameraConfig
        }
    }

    /**
     * Quickly copies raw YUV bytes and maps reticle bounds so the caller can close the
     * ARCore Image immediately and run Bitmap decoding/cropping on a background thread.
     */
    public static CapturedFrameData snapshotFrameForBackgroundCrop(
            Frame frame,
            Image image,
            float normLeft,
            float normTop,
            float normRight,
            float normBottom
    ) {
        if (frame == null || image == null) {
            return null;
        }
        int imgW = image.getWidth();
        int imgH = image.getHeight();
        if (imgW <= 0 || imgH <= 0) {
            return null;
        }

        float[] viewCorners = new float[]{
                normLeft, normTop,
                normRight, normTop,
                normLeft, normBottom
        };
        float[] imageCorners = new float[6];
        frame.transformCoordinates2d(
                Coordinates2d.VIEW_NORMALIZED,
                viewCorners,
                Coordinates2d.IMAGE_PIXELS,
                imageCorners
        );

        float tlX = imageCorners[0];
        float tlY = imageCorners[1];
        float trX = imageCorners[2];
        float trY = imageCorners[3];
        float blX = imageCorners[4];
        float blY = imageCorners[5];

        float brX = trX + (blX - tlX);
        float brY = trY + (blY - tlY);

        int cropLeft = clampInt(Math.floor(min4(tlX, trX, blX, brX)), 0, imgW - 2);
        int cropTop = clampInt(Math.floor(min4(tlY, trY, blY, brY)), 0, imgH - 2);
        int cropRight = clampInt(Math.ceil(max4(tlX, trX, blX, brX)), cropLeft + 2, imgW);
        int cropBottom = clampInt(Math.ceil(max4(tlY, trY, blY, brY)), cropTop + 2, imgH);

        cropLeft &= ~1;
        cropTop &= ~1;
        if ((cropRight - cropLeft) < 32 || (cropBottom - cropTop) < 32) {
            cropLeft = 0;
            cropTop = 0;
            cropRight = imgW;
            cropBottom = imgH;
        }

        byte[] nv21 = yuv420888ToNv21(image);
        double angleDeg = Math.toDegrees(Math.atan2(trY - tlY, trX - tlX));
        int rotateDegrees = snapToRightAngle(-angleDeg);

        return new CapturedFrameData(
                nv21, imgW, imgH, cropLeft, cropTop, cropRight, cropBottom, rotateDegrees
        );
    }

    private static byte[] yuv420888ToNv21(Image image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int ySize = width * height;
        int uvSize = width * height / 2;
        byte[] nv21 = new byte[ySize + uvSize];

        Image.Plane[] planes = image.getPlanes();
        ByteBuffer yBuffer = planes[0].getBuffer().duplicate();
        ByteBuffer uBuffer = planes[1].getBuffer().duplicate();
        ByteBuffer vBuffer = planes[2].getBuffer().duplicate();

        int yRowStride = planes[0].getRowStride();
        int yPixelStride = planes[0].getPixelStride();
        int pos = 0;
        if (yRowStride == width && yPixelStride == 1) {
            yBuffer.position(0);
            yBuffer.get(nv21, 0, ySize);
            pos = ySize;
        } else if (yPixelStride == 1) {
            for (int row = 0; row < height; row++) {
                yBuffer.position(row * yRowStride);
                yBuffer.get(nv21, pos, width);
                pos += width;
            }
        } else {
            for (int row = 0; row < height; row++) {
                int rowStart = row * yRowStride;
                for (int col = 0; col < width; col++) {
                    nv21[pos++] = yBuffer.get(rowStart + col * yPixelStride);
                }
            }
        }

        int uvHeight = height / 2;
        int uvWidth = width / 2;
        int uRowStride = planes[1].getRowStride();
        int uPixelStride = planes[1].getPixelStride();
        int vRowStride = planes[2].getRowStride();
        int vPixelStride = planes[2].getPixelStride();

        for (int row = 0; row < uvHeight; row++) {
            int uRowStart = row * uRowStride;
            int vRowStart = row * vRowStride;
            for (int col = 0; col < uvWidth; col++) {
                nv21[pos++] = vBuffer.get(vRowStart + col * vPixelStride);
                nv21[pos++] = uBuffer.get(uRowStart + col * uPixelStride);
            }
        }
        return nv21;
    }

    private static int snapToRightAngle(double deg) {
        double normalized = ((deg % 360.0) + 360.0) % 360.0;
        if (normalized >= 45.0 && normalized < 135.0) {
            return 90;
        } else if (normalized >= 135.0 && normalized < 225.0) {
            return 180;
        } else if (normalized >= 225.0 && normalized < 315.0) {
            return 270;
        }
        return 0;
    }

    private static float min4(float a, float b, float c, float d) {
        return Math.min(Math.min(a, b), Math.min(c, d));
    }

    private static float max4(float a, float b, float c, float d) {
        return Math.max(Math.max(a, b), Math.max(c, d));
    }

    private static int clampInt(double val, int min, int max) {
        return (int) Math.max(min, Math.min(max, val));
    }
}
