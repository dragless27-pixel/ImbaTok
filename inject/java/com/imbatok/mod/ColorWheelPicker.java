package com.imbatok.mod;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Visual color wheel & swatch circle picker for ImbaTok 3.0.
 * Zero text-first UX: interactive Hue ring + 2D Saturation/Value disc/square,
 * optional opacity slider, 16 quick color circles, and an optional toggleable HEX field.
 */
final class ColorWheelPicker {

    interface OnPicked {
        void onColor(int argb);
    }

    private static final int[] QUICK_SWATCHES = {
            0xFF7C5CFF, 0xFF3B82F6, 0xFF06B6D4, 0xFF10B981,
            0xFFF59E0B, 0xFFFF5722, 0xFFE53935, 0xFFFF4FD8,
            0xFFEC4899, 0xFF8B5CF6, 0xFF6366F1, 0xFF14B8A6,
            0xFF0A0B10, 0xFF181B24, 0xFFE2E8F0, 0xFFFFFFFF
    };

    private ColorWheelPicker() {}

    static void show(Activity activity, Skin skin, String title, int initialColor, boolean allowAlpha, OnPicked callback) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        final float d = activity.getResources().getDisplayMetrics().density;
        final float[] hsv = new float[3];
        Color.colorToHSV(initialColor | 0xFF000000, hsv);
        final int[] alpha = {allowAlpha ? Color.alpha(initialColor) : 255};
        if (allowAlpha && alpha[0] == 0) alpha[0] = 255;

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        // Top live color preview pill + optional HEX toggle chip
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(dp(d, 4), 0, dp(d, 4), dp(d, 10));

        final SwatchPreview preview = new SwatchPreview(activity);
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(0, dp(d, 44), 1f);
        prevLp.rightMargin = dp(d, 8);
        topRow.addView(preview, prevLp);

        final TextView hexBtn = new TextView(activity);
        hexBtn.setText("HEX");
        hexBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hexBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hexBtn.setGravity(Gravity.CENTER);
        hexBtn.setPadding(dp(d, 12), dp(d, 8), dp(d, 12), dp(d, 8));
        hexBtn.setTextColor(skin.text);
        Design.ColourSample hexBg = new Design.ColourSample();
        hexBg.setColor((skin.text & 0x00FFFFFF) | 0x16000000);
        hexBg.setCornerRadius(dp(d, 16));
        hexBtn.setBackground(hexBg);
        topRow.addView(hexBtn);
        body.addView(topRow);

        // Collapsible HEX input row (hidden by default — visual circles come first!)
        final EditText hexInput = new EditText(activity);
        hexInput.setVisibility(View.GONE);
        hexInput.setSingleLine(true);
        hexInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hexInput.setTextColor(skin.text);
        hexInput.setHintTextColor(skin.muted());
        hexInput.setHint(allowAlpha ? "#AARRGGBB" : "#RRGGBB");
        hexInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        hexInput.setPadding(dp(d, 14), dp(d, 10), dp(d, 14), dp(d, 10));
        Design.ColourSample inputBg = new Design.ColourSample();
        inputBg.setColor((skin.text & 0x00FFFFFF) | 0x12000000);
        inputBg.setCornerRadius(dp(d, 14));
        hexInput.setBackground(inputBg);
        LinearLayout.LayoutParams hexLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hexLp.bottomMargin = dp(d, 10);
        body.addView(hexInput, hexLp);

        // Main Wheel View (Hue outer ring + inner SV square)
        final WheelView wheel = new WheelView(activity, hsv);
        LinearLayout.LayoutParams wheelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 224));
        wheelLp.bottomMargin = dp(d, 10);
        body.addView(wheel, wheelLp);

        // Alpha slider (when allowAlpha)
        final AlphaBar alphaBar = allowAlpha ? new AlphaBar(activity) : null;
        if (alphaBar != null) {
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 30));
            aLp.bottomMargin = dp(d, 12);
            body.addView(alphaBar, aLp);
        }

        // 2x8 Quick Swatch Circles Grid (drawn natively on Canvas so Design.decorate never alters them)
        final SwatchGrid grid = new SwatchGrid(activity, QUICK_SWATCHES, skin);
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 86));
        body.addView(grid, gridLp);

        final boolean[] syncingHex = {false};
        final Runnable updateUi = () -> {
            int argb = Color.HSVToColor(alpha[0], hsv);
            preview.setColor(argb, allowAlpha);
            grid.setSelectedColor(argb | 0xFF000000);
            if (alphaBar != null) alphaBar.setColor(argb | 0xFF000000, alpha[0]);
            if (!syncingHex[0]) {
                syncingHex[0] = true;
                hexInput.setText(allowAlpha
                        ? String.format("#%08X", argb)
                        : String.format("#%06X", argb & 0xFFFFFF));
                syncingHex[0] = false;
            }
        };

        wheel.onChange = () -> {
            updateUi.run();
        };
        if (alphaBar != null) {
            alphaBar.onAlpha = a -> {
                alpha[0] = a;
                updateUi.run();
            };
        }
        grid.onPick = col -> {
            Color.colorToHSV(col | 0xFF000000, hsv);
            wheel.invalidate();
            updateUi.run();
        };

        hexBtn.setOnClickListener(v -> {
            boolean show = hexInput.getVisibility() != View.VISIBLE;
            hexInput.setVisibility(show ? View.VISIBLE : View.GONE);
        });
        hexInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (syncingHex[0]) return;
                String raw = s.toString().trim();
                if (!raw.startsWith("#")) raw = "#" + raw;
                if (raw.length() != 7 && raw.length() != 9) return;
                try {
                    int parsed = Color.parseColor(raw);
                    syncingHex[0] = true;
                    Color.colorToHSV(parsed | 0xFF000000, hsv);
                    if (allowAlpha && raw.length() == 9) alpha[0] = Color.alpha(parsed);
                    wheel.invalidate();
                    preview.setColor(Color.HSVToColor(alpha[0], hsv), allowAlpha);
                    grid.setSelectedColor(parsed | 0xFF000000);
                    if (alphaBar != null) alphaBar.setColor(parsed | 0xFF000000, alpha[0]);
                    syncingHex[0] = false;
                } catch (Throwable ignored) {
                    syncingHex[0] = false;
                }
            }
        });

        updateUi.run();

        Panel.with(activity, skin, title)
                .compact()
                .view(body)
                .primary(Text.SAVE, () -> {
                    if (callback != null) callback.onColor(Color.HSVToColor(alpha[0], hsv));
                })
                .quiet(Text.CANCEL, null)
                .show();
    }

    private static int dp(float d, int v) {
        return Math.round(v * d);
    }

    /** Pill showing selected color with checkerboard under semi-transparent values and hex/label contrast. */
    private static final class SwatchPreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float d;
        private int color;
        private boolean showAlpha;

        SwatchPreview(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            text.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            text.setTextSize(13 * d);
            text.setTextAlign(Paint.Align.CENTER);
        }

        void setColor(int argb, boolean showAlpha) {
            this.color = argb;
            this.showAlpha = showAlpha;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            rect.set(0, 0, w, h);
            if (showAlpha && Color.alpha(color) < 255) {
                paint.setColor(0xFFCBD5E1);
                canvas.drawRoundRect(rect, r, r, paint);
            }
            paint.setColor(color);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f * d);
            paint.setColor(0x33FFFFFF);
            canvas.drawRoundRect(rect, r, r, paint);
            paint.setStyle(Paint.Style.FILL);

            int solid = NavBar.mix(0xFF14161F, color | 0xFF000000, Color.alpha(color) / 255f);
            text.setColor(NavBar.bright(solid) >= 0.56f ? 0xFF11131A : 0xFFFFFFFF);
            String label = showAlpha
                    ? Math.round(Color.alpha(color) * 100f / 255f) + "%  ·  #" + String.format("%06X", color & 0xFFFFFF)
                    : String.format("#%06X", color & 0xFFFFFF);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(label, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, text);
        }
    }

    /** Interactive Hue Ring + inner Saturation/Value Square. */
    private static final class WheelView extends View {
        private final float[] hsv;
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF svRect = new RectF();
        private final float d;
        private float cx, cy, outerR, innerR, ringW;
        private int mode; // 1 = ring, 2 = sv
        private float lastHueShader = -1f;
        Runnable onChange;

        WheelView(Context c, float[] hsv) {
            super(c);
            this.hsv = hsv;
            this.d = c.getResources().getDisplayMetrics().density;
            ringPaint.setStyle(Paint.Style.STROKE);
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            cx = w / 2f;
            cy = h / 2f;
            float maxR = Math.min(w, h) / 2f - 8 * d;
            ringW = Math.max(18 * d, maxR * 0.22f);
            outerR = maxR - ringW / 2f;
            innerR = maxR - ringW - 10 * d;
            float halfBox = innerR * 0.68f;
            svRect.set(cx - halfBox, cy - halfBox, cx + halfBox, cy + halfBox);
            int[] hues = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
            ringPaint.setStrokeWidth(ringW);
            ringPaint.setShader(new SweepGradient(cx, cy, hues, null));
            lastHueShader = -1f;
        }

        @Override protected void onDraw(Canvas canvas) {
            if (svRect.isEmpty()) return;
            canvas.drawCircle(cx, cy, outerR, ringPaint);

            if (Math.abs(lastHueShader - hsv[0]) > 0.2f || boxPaint.getShader() == null) {
                lastHueShader = hsv[0];
                int pureHue = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
                Shader sat = new LinearGradient(svRect.left, svRect.top, svRect.right, svRect.top,
                        0xFFFFFFFF, pureHue, Shader.TileMode.CLAMP);
                Shader val = new LinearGradient(svRect.left, svRect.top, svRect.left, svRect.bottom,
                        0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
                boxPaint.setShader(new ComposeShader(sat, val, PorterDuff.Mode.SRC_OVER));
            }
            float corner = 12 * d;
            canvas.drawRoundRect(svRect, corner, corner, boxPaint);
            cursorPaint.setStyle(Paint.Style.STROKE);
            cursorPaint.setStrokeWidth(1 * d);
            cursorPaint.setColor(0x33FFFFFF);
            canvas.drawRoundRect(svRect, corner, corner, cursorPaint);

            // Hue handle on ring
            double rad = Math.toRadians(hsv[0]);
            float hx = cx + (float) (Math.cos(rad) * outerR);
            float hy = cy + (float) (Math.sin(rad) * outerR);
            drawKnob(canvas, hx, hy, ringW * 0.44f, Color.HSVToColor(new float[]{hsv[0], 1f, 1f}));

            // SV handle inside box
            float sx = svRect.left + hsv[1] * svRect.width();
            float sy = svRect.top + (1f - hsv[2]) * svRect.height();
            drawKnob(canvas, sx, sy, 9 * d, Color.HSVToColor(hsv));
        }

        private void drawKnob(Canvas canvas, float x, float y, float r, int fill) {
            cursorPaint.setStyle(Paint.Style.FILL);
            cursorPaint.setColor(0x55000000);
            canvas.drawCircle(x, y + d, r + 1.5f * d, cursorPaint);
            cursorPaint.setColor(fill);
            canvas.drawCircle(x, y, r, cursorPaint);
            cursorPaint.setStyle(Paint.Style.STROKE);
            cursorPaint.setStrokeWidth(2.5f * d);
            cursorPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, y, r, cursorPaint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX(), y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    float dist = (float) Math.hypot(x - cx, y - cy);
                    if (dist >= outerR - ringW * 0.7f && dist <= outerR + ringW * 0.7f) {
                        mode = 1;
                    } else if (svRect.contains(x, y) || dist < outerR - ringW * 0.5f) {
                        mode = 2;
                    } else {
                        return false;
                    }
                    updateFromTouch(x, y);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (mode != 0) updateFromTouch(x, y);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mode = 0;
                    return true;
            }
            return false;
        }

        private void updateFromTouch(float x, float y) {
            if (mode == 1) {
                float deg = (float) Math.toDegrees(Math.atan2(y - cy, x - cx));
                if (deg < 0) deg += 360f;
                hsv[0] = deg;
            } else if (mode == 2) {
                hsv[1] = Math.max(0f, Math.min(1f, (x - svRect.left) / Math.max(1f, svRect.width())));
                hsv[2] = Math.max(0f, Math.min(1f, 1f - (y - svRect.top) / Math.max(1f, svRect.height())));
            }
            invalidate();
            if (onChange != null) onChange.run();
        }
    }

    /** Opacity slider with smooth gradient pill. */
    private static final class AlphaBar extends View {
        interface OnAlpha { void changed(int alpha); }
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final float d;
        private int baseColor = 0xFF7C5CFF, alpha = 255;
        OnAlpha onAlpha;

        AlphaBar(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
        }

        void setColor(int opaqueColor, int alpha) {
            this.baseColor = opaqueColor | 0xFF000000;
            this.alpha = Math.max(0, Math.min(255, alpha));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), pad = 12 * d;
            box.set(pad, h * 0.25f, w - pad, h * 0.75f);
            float r = box.height() / 2f;
            paint.setShader(null);
            paint.setColor(0xFF94A3B8);
            canvas.drawRoundRect(box, r, r, paint);
            paint.setShader(new LinearGradient(box.left, 0, box.right, 0,
                    baseColor & 0x00FFFFFF, baseColor, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(box, r, r, paint);
            paint.setShader(null);

            float kx = box.left + (alpha / 255f) * box.width();
            float ky = h / 2f, kr = 10 * d;
            paint.setColor(0x55000000);
            canvas.drawCircle(kx, ky + d, kr + d, paint);
            paint.setColor((baseColor & 0x00FFFFFF) | (alpha << 24));
            canvas.drawCircle(kx, ky, kr, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.4f * d);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(kx, ky, kr, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float pad = 12 * d, w = Math.max(1f, getWidth() - 2 * pad);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                case MotionEvent.ACTION_MOVE:
                    float frac = Math.max(0f, Math.min(1f, (event.getX() - pad) / w));
                    alpha = Math.round(frac * 255f);
                    invalidate();
                    if (onAlpha != null) onAlpha.changed(alpha);
                    return true;
            }
            return false;
        }
    }

    /** 2x8 grid of crisp color swatch circles (immune to Design.decorate). */
    private static final class SwatchGrid extends View {
        interface OnPick { void picked(int color); }
        private final int[] colors;
        private final Skin skin;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private int selected;
        OnPick onPick;

        SwatchGrid(Context c, int[] colors, Skin skin) {
            super(c);
            this.colors = colors;
            this.skin = skin;
            this.d = c.getResources().getDisplayMetrics().density;
        }

        void setSelectedColor(int opaque) {
            if (selected != opaque) {
                selected = opaque;
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            int cols = 8, rows = 2;
            float cw = getWidth() / (float) cols;
            float ch = getHeight() / (float) rows;
            float r = Math.min(cw, ch) * 0.36f;
            for (int i = 0; i < colors.length; i++) {
                int c = i % cols, row = i / cols;
                float cx = cw * (c + 0.5f), cy = ch * (row + 0.5f);
                int col = colors[i];
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(col);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1f * d);
                paint.setColor((skin.text & 0x00FFFFFF) | 0x2A000000);
                canvas.drawCircle(cx, cy, r, paint);
                if ((col | 0xFF000000) == (selected | 0xFF000000)) {
                    paint.setStrokeWidth(2.4f * d);
                    paint.setColor(skin.text);
                    canvas.drawCircle(cx, cy, r + 3.5f * d, paint);
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                int cols = 8, rows = 2;
                int c = Math.max(0, Math.min(cols - 1, (int) (event.getX() / Math.max(1f, getWidth() / (float) cols))));
                int r = Math.max(0, Math.min(rows - 1, (int) (event.getY() / Math.max(1f, getHeight() / (float) rows))));
                int idx = r * cols + c;
                if (idx >= 0 && idx < colors.length && onPick != null) {
                    onPick.picked(colors[idx]);
                }
                return true;
            }
            return event.getActionMasked() == MotionEvent.ACTION_DOWN;
        }
    }
}
