package com.smartar.visitingcard.ar;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;

import com.smartar.visitingcard.model.VisitingCard;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders a futuristic multi-label 3D AR interface around the physical visiting card:
 * - Glowing neon cyan corner brackets framing the physical card without hiding it
 * - Separate colourful, translucent floating AR labels for Name/Role, Company, Phone,
 *   Email, Website, and Socials arranged around the card's perimeter
 * - Glowing leader lines connecting each floating label to anchor pins on the card edge
 * - Per-label 3D ray-plane hit-testing for interactive Phone, Email, Website, and Social labels
 */
public class ArWorldCardPanel {

    public enum PanelAction {
        CALL,
        EMAIL,
        WHATSAPP,
        INSTAGRAM,
        LINKEDIN,
        FACEBOOK,
        WEBSITE,
        SOCIAL_PRIMARY
    }

    public static final class FloatingLabelSpec {
        public final String tag;
        public final String title;
        public final String value;
        public final String actionChip;
        public final PanelAction action;
        public final int accentColor;
        public final int bgStartColor;
        public final int bgEndColor;
        public final float centerX;
        public final float liftY;
        public final float centerZ;
        public final float widthMeters;
        public final float heightMeters;
        public final float pinX;
        public final float pinZ;
        public final float edgeX;
        public final float edgeZ;

        FloatingLabelSpec(
                String tag,
                String title,
                String value,
                String actionChip,
                PanelAction action,
                int accentColor,
                int bgStartColor,
                int bgEndColor,
                float centerX,
                float liftY,
                float centerZ,
                float widthMeters,
                float heightMeters,
                float pinX,
                float pinZ,
                float edgeX,
                float edgeZ
        ) {
            this.tag = tag;
            this.title = title;
            this.value = value;
            this.actionChip = actionChip;
            this.action = action;
            this.accentColor = accentColor;
            this.bgStartColor = bgStartColor;
            this.bgEndColor = bgEndColor;
            this.centerX = centerX;
            this.liftY = liftY;
            this.centerZ = centerZ;
            this.widthMeters = widthMeters;
            this.heightMeters = heightMeters;
            this.pinX = pinX;
            this.pinZ = pinZ;
            this.edgeX = edgeX;
            this.edgeZ = edgeZ;
        }
    }

    private static final class LabelRenderNode {
        final FloatingLabelSpec spec;
        Bitmap pendingBitmap;
        int textureId = -1;
        boolean needsUpload = false;

        LabelRenderNode(FloatingLabelSpec spec, Bitmap bitmap) {
            this.spec = spec;
            this.pendingBitmap = bitmap;
            this.needsUpload = bitmap != null;
        }
    }

    private static final int LABEL_TEX_W = 512;
    private static final int LABEL_TEX_H = 168;

    private static final String QUAD_VERTEX_SHADER =
            "uniform mat4 u_MvpMatrix;\n"
                    + "attribute vec3 a_Position;\n"
                    + "attribute vec2 a_TexCoord;\n"
                    + "varying vec2 v_TexCoord;\n"
                    + "void main() {\n"
                    + "   gl_Position = u_MvpMatrix * vec4(a_Position, 1.0);\n"
                    + "   v_TexCoord = a_TexCoord;\n"
                    + "}\n";

    private static final String QUAD_FRAGMENT_SHADER =
            "precision mediump float;\n"
                    + "uniform sampler2D u_Texture;\n"
                    + "varying vec2 v_TexCoord;\n"
                    + "void main() {\n"
                    + "   gl_FragColor = texture2D(u_Texture, v_TexCoord);\n"
                    + "}\n";

    private static final String LINE_VERTEX_SHADER =
            "uniform mat4 u_MvpMatrix;\n"
                    + "attribute vec3 a_Position;\n"
                    + "void main() {\n"
                    + "   gl_Position = u_MvpMatrix * vec4(a_Position, 1.0);\n"
                    + "}\n";

    private static final String LINE_FRAGMENT_SHADER =
            "precision mediump float;\n"
                    + "uniform vec4 u_Color;\n"
                    + "void main() {\n"
                    + "   gl_FragColor = u_Color;\n"
                    + "}\n";

    private int quadProgram;
    private int quadMvpUniform;
    private int quadPosAttr;
    private int quadTexAttr;
    private int quadTexUniform;

    private int lineProgram;
    private int lineMvpUniform;
    private int linePosAttr;
    private int lineColorUniform;

    private FloatBuffer quadVertexBuffer;
    private FloatBuffer quadTexBuffer;
    private FloatBuffer lineBuffer;

    private final List<LabelRenderNode> labelNodes = new ArrayList<>();
    private final float[] mvpMatrix = new float[16];
    private final float[] mvMatrix = new float[16];

    /**
     * Computes non-overlapping 3D floating label specifications around the physical card footprint.
     * Pure-Java geometric computation (unit-testable without Android Context).
     */
    public static List<FloatingLabelSpec> buildLabelLayout(VisitingCard card, float cardExtentX, float cardExtentZ) {
        List<FloatingLabelSpec> specs = new ArrayList<>();
        if (card == null) {
            return specs;
        }

        float halfX = Math.max(0.040f, cardExtentX * 0.5f);
        float halfZ = Math.max(0.024f, cardExtentZ * 0.5f);

        String displayName = !card.getFullName().isEmpty()
                ? card.getFullName()
                : (!card.getCompanyName().isEmpty() ? card.getCompanyName() : "Scanned Card");
        String role = !card.getDesignation().isEmpty() ? card.getDesignation() : "Contact Profile";

        // 1. Top-Left: Name & Designation (Neon Cyan)
        specs.add(new FloatingLabelSpec(
                "NAME",
                displayName,
                role,
                "ID",
                null,
                0xFF00E5FF,
                0xD70A1C3A,
                0xCD0C3452,
                -0.036f,
                0.015f,
                -halfZ - 0.023f,
                0.092f,
                0.030f,
                -halfX * 0.52f,
                -halfZ,
                -0.036f,
                -halfZ - 0.008f
        ));

        // 2. Top-Right: Company (Electric Violet)
        if (!card.getCompanyName().isEmpty()) {
            specs.add(new FloatingLabelSpec(
                    "COMPANY",
                    "COMPANY",
                    card.getCompanyName(),
                    "ORG",
                    null,
                    0xFFB87BFF,
                    0xD7201044,
                    0xCD3A1860,
                    0.056f,
                    0.017f,
                    -halfZ - 0.023f,
                    0.080f,
                    0.028f,
                    halfX * 0.55f,
                    -halfZ,
                    0.056f,
                    -halfZ - 0.009f
            ));
        }

        // 3. Left: Phone (Interactive - Emerald Teal)
        if (!card.getPhoneNumber().isEmpty()) {
            specs.add(new FloatingLabelSpec(
                    "PHONE",
                    "PHONE",
                    card.getPhoneNumber(),
                    "CALL",
                    PanelAction.CALL,
                    0xFF10B981,
                    0xD7082A28,
                    0xCD0A443A,
                    -halfX - 0.049f,
                    0.013f,
                    0.002f,
                    0.088f,
                    0.028f,
                    -halfX,
                    0.002f,
                    -halfX - 0.005f,
                    0.002f
            ));
        }

        // 4. Right: Email (Interactive - Amber Coral)
        if (!card.getEmail().isEmpty()) {
            specs.add(new FloatingLabelSpec(
                    "EMAIL",
                    "EMAIL",
                    card.getEmail(),
                    "MAIL",
                    PanelAction.EMAIL,
                    0xFFFF9F43,
                    0xD7301A0E,
                    0xCD482412,
                    halfX + 0.050f,
                    0.013f,
                    0.002f,
                    0.090f,
                    0.028f,
                    halfX,
                    0.002f,
                    halfX + 0.005f,
                    0.002f
            ));
        }

        // 5. Bottom-Left: Website (Interactive - Electric Blue)
        if (!card.getWebsite().isEmpty()) {
            specs.add(new FloatingLabelSpec(
                    "WEBSITE",
                    "WEBSITE",
                    compactHost(card.getWebsite(), card.getWebsite()),
                    "OPEN",
                    PanelAction.WEBSITE,
                    0xFF38BDF8,
                    0xD70A1A3E,
                    0xCD103060,
                    -0.036f,
                    0.015f,
                    halfZ + 0.023f,
                    0.090f,
                    0.028f,
                    -halfX * 0.50f,
                    halfZ,
                    -0.036f,
                    halfZ + 0.009f
            ));
        }

        // 6. Bottom-Right: Social / WhatsApp (Interactive - Neon Pink)
        String socialText = buildSocialChipText(card);
        if (!socialText.isEmpty()) {
            specs.add(new FloatingLabelSpec(
                    "SOCIAL",
                    "CONNECT",
                    socialText,
                    "GO",
                    PanelAction.SOCIAL_PRIMARY,
                    0xFFEC4899,
                    0xD7300C30,
                    0xCD4E1242,
                    0.054f,
                    0.015f,
                    halfZ + 0.023f,
                    0.082f,
                    0.028f,
                    halfX * 0.52f,
                    halfZ,
                    0.054f,
                    halfZ + 0.009f
            ));
        }

        return specs;
    }

    /**
     * Generates lightweight translucent glassmorphic Bitmap textures for every floating label.
     * Safe to invoke from any thread; OpenGL texture upload happens on the GL thread.
     */
    public synchronized void prepareCardLabels(VisitingCard card, float cardExtentX, float cardExtentZ) {
        recyclePendingBitmapsLocked();
        List<FloatingLabelSpec> specs = buildLabelLayout(card, cardExtentX, cardExtentZ);
        for (FloatingLabelSpec spec : specs) {
            Bitmap bmp = renderLabelBitmap(spec);
            labelNodes.add(new LabelRenderNode(spec, bmp));
        }
    }

    public void createOnGlThread() {
        quadProgram = createProgram(QUAD_VERTEX_SHADER, QUAD_FRAGMENT_SHADER);
        quadMvpUniform = GLES20.glGetUniformLocation(quadProgram, "u_MvpMatrix");
        quadPosAttr = GLES20.glGetAttribLocation(quadProgram, "a_Position");
        quadTexAttr = GLES20.glGetAttribLocation(quadProgram, "a_TexCoord");
        quadTexUniform = GLES20.glGetUniformLocation(quadProgram, "u_Texture");

        lineProgram = createProgram(LINE_VERTEX_SHADER, LINE_FRAGMENT_SHADER);
        lineMvpUniform = GLES20.glGetUniformLocation(lineProgram, "u_MvpMatrix");
        linePosAttr = GLES20.glGetAttribLocation(lineProgram, "a_Position");
        lineColorUniform = GLES20.glGetUniformLocation(lineProgram, "u_Color");

        float[] texCoords = new float[]{
                0f, 0f,
                0f, 1f,
                1f, 0f,
                1f, 1f
        };
        quadTexBuffer = allocateFloatBuffer(texCoords);
        quadVertexBuffer = ByteBuffer.allocateDirect(12 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        lineBuffer = ByteBuffer.allocateDirect(24 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    public synchronized void draw(
            float[] anchorModelMatrix,
            float[] viewMatrix,
            float[] projMatrix,
            float cardExtentX,
            float cardExtentZ
    ) {
        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, anchorModelMatrix, 0);
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0);

        float halfCardX = Math.max(0.035f, cardExtentX * 0.5f);
        float halfCardZ = Math.max(0.020f, cardExtentZ * 0.5f);

        // 1. Draw futuristic neon cyan AR corner brackets around the physical card footprint
        drawCornerBrackets(halfCardX, halfCardZ);

        // Subtle breathing float synchronized across all labels (still 100% anchored to card pose)
        float floatWave = (float) Math.sin(SystemClock.uptimeMillis() * 0.0028) * 0.0014f;

        // 2. Draw glowing leader lines from card anchor pins to each floating label
        for (LabelRenderNode node : labelNodes) {
            FloatingLabelSpec s = node.spec;
            float liftY = s.liftY + floatWave;
            drawLeaderLine(s.pinX, 0.002f, s.pinZ, s.edgeX, liftY, s.edgeZ, s.accentColor);
        }

        // 3. Draw each translucent colorful floating AR label quad
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        GLES20.glUseProgram(quadProgram);
        GLES20.glUniformMatrix4fv(quadMvpUniform, 1, false, mvpMatrix, 0);

        for (LabelRenderNode node : labelNodes) {
            uploadLabelTextureIfNeeded(node);
            if (node.textureId <= 0) {
                continue;
            }
            FloatingLabelSpec s = node.spec;
            float hw = s.widthMeters * 0.5f;
            float hh = s.heightMeters * 0.5f;
            float y = s.liftY + floatWave;

            float[] quadVertices = new float[]{
                    s.centerX - hw, y, s.centerZ - hh,
                    s.centerX - hw, y, s.centerZ + hh,
                    s.centerX + hw, y, s.centerZ - hh,
                    s.centerX + hw, y, s.centerZ + hh
            };
            quadVertexBuffer.clear();
            quadVertexBuffer.put(quadVertices);
            quadVertexBuffer.position(0);
            quadTexBuffer.position(0);

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, node.textureId);
            GLES20.glUniform1i(quadTexUniform, 0);

            GLES20.glEnableVertexAttribArray(quadPosAttr);
            GLES20.glVertexAttribPointer(quadPosAttr, 3, GLES20.GL_FLOAT, false, 0, quadVertexBuffer);
            GLES20.glEnableVertexAttribArray(quadTexAttr);
            GLES20.glVertexAttribPointer(quadTexAttr, 2, GLES20.GL_FLOAT, false, 0, quadTexBuffer);

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }

        GLES20.glDisableVertexAttribArray(quadPosAttr);
        GLES20.glDisableVertexAttribArray(quadTexAttr);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    /**
     * Performs per-label 3D ray-plane intersection in the card's anchor coordinate space so tapping
     * directly on the floating Phone, Email, Website, or Social label triggers its action.
     */
    public synchronized PanelAction hitTest(
            float touchX,
            float touchY,
            int viewportW,
            int viewportH,
            float[] anchorModelMatrix,
            float[] viewMatrix,
            float[] projMatrix
    ) {
        if (viewportW <= 0 || viewportH <= 0) {
            return null;
        }

        float[] mv = new float[16];
        float[] mvp = new float[16];
        float[] invMvp = new float[16];
        Matrix.multiplyMM(mv, 0, viewMatrix, 0, anchorModelMatrix, 0);
        Matrix.multiplyMM(mvp, 0, projMatrix, 0, mv, 0);
        if (!Matrix.invertM(invMvp, 0, mvp, 0)) {
            return null;
        }

        float ndcX = (2.0f * touchX) / viewportW - 1.0f;
        float ndcY = 1.0f - (2.0f * touchY) / viewportH;

        float[] nearWorld = new float[4];
        float[] farWorld = new float[4];
        Matrix.multiplyMV(nearWorld, 0, invMvp, 0, new float[]{ndcX, ndcY, -1.0f, 1.0f}, 0);
        Matrix.multiplyMV(farWorld, 0, invMvp, 0, new float[]{ndcX, ndcY, 1.0f, 1.0f}, 0);

        if (Math.abs(nearWorld[3]) < 1e-6f || Math.abs(farWorld[3]) < 1e-6f) {
            return null;
        }
        for (int i = 0; i < 3; i++) {
            nearWorld[i] /= nearWorld[3];
            farWorld[i] /= farWorld[3];
        }

        float dy = farWorld[1] - nearWorld[1];
        if (Math.abs(dy) < 1e-6f) {
            return null;
        }

        for (LabelRenderNode node : labelNodes) {
            FloatingLabelSpec s = node.spec;
            if (s.action == null) {
                continue;
            }
            float t = (s.liftY - nearWorld[1]) / dy;
            if (t < 0f || t > 1f) {
                continue;
            }
            float hitX = nearWorld[0] + t * (farWorld[0] - nearWorld[0]);
            float hitZ = nearWorld[2] + t * (farWorld[2] - nearWorld[2]);

            // Slight touch tolerance (+6mm) around each 3D label for comfortable finger tapping
            float hw = s.widthMeters * 0.5f + 0.006f;
            float hh = s.heightMeters * 0.5f + 0.006f;
            if (hitX >= (s.centerX - hw) && hitX <= (s.centerX + hw)
                    && hitZ >= (s.centerZ - hh) && hitZ <= (s.centerZ + hh)) {
                return s.action;
            }
        }
        return null;
    }

    public synchronized void releaseOnGlThread() {
        int[] texToDelete = new int[labelNodes.size()];
        int count = 0;
        for (LabelRenderNode node : labelNodes) {
            if (node.textureId > 0) {
                texToDelete[count++] = node.textureId;
                node.textureId = -1;
            }
        }
        if (count > 0) {
            GLES20.glDeleteTextures(count, texToDelete, 0);
        }
        recyclePendingBitmapsLocked();
    }

    private void recyclePendingBitmapsLocked() {
        for (LabelRenderNode node : labelNodes) {
            if (node.pendingBitmap != null && !node.pendingBitmap.isRecycled()) {
                node.pendingBitmap.recycle();
                node.pendingBitmap = null;
            }
        }
        labelNodes.clear();
    }

    private void uploadLabelTextureIfNeeded(LabelRenderNode node) {
        if (node.needsUpload && node.pendingBitmap != null && !node.pendingBitmap.isRecycled()) {
            if (node.textureId <= 0) {
                int[] textures = new int[1];
                GLES20.glGenTextures(1, textures, 0);
                node.textureId = textures[0];
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, node.textureId);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            } else {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, node.textureId);
            }
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, node.pendingBitmap, 0);
            node.pendingBitmap.recycle();
            node.pendingBitmap = null;
            node.needsUpload = false;
        }
    }

    private void drawCornerBrackets(float hx, float hz) {
        float cornerLenX = Math.min(0.014f, hx * 0.35f);
        float cornerLenZ = Math.min(0.012f, hz * 0.40f);
        float y = 0.002f;

        float[] lines = new float[]{
                // Top-left
                -hx, y, -hz, -hx + cornerLenX, y, -hz,
                -hx, y, -hz, -hx, y, -hz + cornerLenZ,
                // Top-right
                hx, y, -hz, hx - cornerLenX, y, -hz,
                hx, y, -hz, hx, y, -hz + cornerLenZ,
                // Bottom-left
                -hx, y, hz, -hx + cornerLenX, y, hz,
                -hx, y, hz, -hx, y, hz - cornerLenZ,
                // Bottom-right
                hx, y, hz, hx - cornerLenX, y, hz,
                hx, y, hz, hx, y, hz - cornerLenZ
        };

        for (int i = 0; i < lines.length; i += 6) {
            drawSegment(lines[i], lines[i + 1], lines[i + 2], lines[i + 3], lines[i + 4], lines[i + 5],
                    0.0f, 0.90f, 1.0f, 0.95f, 6.0f);
        }
    }

    private void drawLeaderLine(float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        float r = Color.red(color) / 255f;
        float g = Color.green(color) / 255f;
        float b = Color.blue(color) / 255f;
        drawSegment(x1, y1, z1, x2, y2, z2, r, g, b, 0.88f, 3.5f);
    }

    private void drawSegment(
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float r, float g, float b, float a, float width
    ) {
        lineBuffer.clear();
        lineBuffer.put(new float[]{x1, y1, z1, x2, y2, z2});
        lineBuffer.position(0);

        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(lineProgram);
        GLES20.glUniformMatrix4fv(lineMvpUniform, 1, false, mvpMatrix, 0);
        GLES20.glUniform4f(lineColorUniform, r, g, b, a);
        GLES20.glLineWidth(width);
        GLES20.glEnableVertexAttribArray(linePosAttr);
        GLES20.glVertexAttribPointer(linePosAttr, 3, GLES20.GL_FLOAT, false, 0, lineBuffer);
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2);
        GLES20.glDisableVertexAttribArray(linePosAttr);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private static Bitmap renderLabelBitmap(FloatingLabelSpec spec) {
        Bitmap bitmap = Bitmap.createBitmap(LABEL_TEX_W, LABEL_TEX_H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        RectF rect = new RectF(6f, 6f, LABEL_TEX_W - 6f, LABEL_TEX_H - 6f);
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, LABEL_TEX_W, LABEL_TEX_H,
                spec.bgStartColor, spec.bgEndColor, Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(rect, 30f, 30f, bgPaint);

        // Glowing neon outer stroke
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(4.5f);
        borderPaint.setColor(spec.accentColor);
        canvas.drawRoundRect(rect, 30f, 30f, borderPaint);

        // Left colored neon accent bar
        Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        barPaint.setColor(spec.accentColor);
        canvas.drawRoundRect(new RectF(22f, 28f, 32f, LABEL_TEX_H - 28f), 5f, 5f, barPaint);

        // Action chip badge on right for interactive labels (CALL / MAIL / OPEN / GO)
        float textRightLimit = LABEL_TEX_W - 26f;
        if (spec.action != null && !spec.actionChip.isEmpty()) {
            RectF chipRect = new RectF(LABEL_TEX_W - 118f, 44f, LABEL_TEX_W - 22f, LABEL_TEX_H - 44f);
            Paint chipBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            chipBg.setColor(spec.accentColor);
            canvas.drawRoundRect(chipRect, 20f, 20f, chipBg);

            Paint chipText = new Paint(Paint.ANTI_ALIAS_FLAG);
            chipText.setColor(Color.parseColor("#070B19"));
            chipText.setTextSize(24f);
            chipText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            chipText.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(spec.actionChip, chipRect.centerX(), chipRect.centerY() + 8f, chipText);
            textRightLimit = chipRect.left - 14f;
        }

        float textLeft = 50f;
        float availW = Math.max(120f, textRightLimit - textLeft);

        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor("NAME".equals(spec.tag) ? Color.WHITE : spec.accentColor);
        titlePaint.setTextSize("NAME".equals(spec.tag) ? 34f : 23f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        CharSequence titleEllipsized = TextUtils.ellipsize(spec.title, titlePaint, availW, TextUtils.TruncateAt.END);
        canvas.drawText(titleEllipsized, 0, titleEllipsized.length(), textLeft, "NAME".equals(spec.tag) ? 72f : 58f, titlePaint);

        TextPaint valuePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        valuePaint.setColor("NAME".equals(spec.tag) ? spec.accentColor : Color.parseColor("#F8FAFC"));
        valuePaint.setTextSize("NAME".equals(spec.tag) ? 25f : 29f);
        valuePaint.setTypeface(Typeface.create(Typeface.DEFAULT, "NAME".equals(spec.tag) ? Typeface.BOLD : Typeface.NORMAL));
        CharSequence valEllipsized = TextUtils.ellipsize(spec.value, valuePaint, availW, TextUtils.TruncateAt.END);
        canvas.drawText(valEllipsized, 0, valEllipsized.length(), textLeft, "NAME".equals(spec.tag) ? 118f : 114f, valuePaint);

        return bitmap;
    }

    private static String buildSocialChipText(VisitingCard card) {
        StringBuilder sb = new StringBuilder();
        if (!card.getEffectiveWhatsAppTarget().isEmpty()) sb.append("WA");
        if (!card.getInstagram().isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append("IG");
        }
        if (!card.getLinkedin().isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append("IN");
        }
        if (!card.getFacebook().isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append("FB");
        }
        return sb.toString();
    }

    private static String compactHost(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        return raw.replace("https://", "").replace("http://", "").replaceAll("/$", "");
    }

    private static FloatBuffer allocateFloatBuffer(float[] data) {
        FloatBuffer buffer = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        buffer.put(data);
        buffer.position(0);
        return buffer;
    }

    private static int createProgram(String vertexCode, String fragmentCode) {
        int v = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER);
        GLES20.glShaderSource(v, vertexCode);
        GLES20.glCompileShader(v);

        int f = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER);
        GLES20.glShaderSource(f, fragmentCode);
        GLES20.glCompileShader(f);

        int prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, v);
        GLES20.glAttachShader(prog, f);
        GLES20.glLinkProgram(prog);
        return prog;
    }
}
