package com.imbatok.mod;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Modular Material 3 Expressive, Material You & Liquid Glass optical components
 * for ImbaTok 3.0 Studio. Every colour swatch extends {@link Design.ColourSample}
 * or renders directly onto Canvas so frosted/glass decorators never flatten colour previews.
 */
final class StudioComponents {

    private StudioComponents() {}

    static int dp(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    static float dpf(Context c, float dp) {
        return dp * c.getResources().getDisplayMetrics().density;
    }

    static GradientDrawable roundedRect(int fill, float radiusPx, int strokeColor, int strokePx) {
        GradientDrawable d = new Design.ColourSample();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0 && strokeColor != 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    static GradientDrawable expressCardBg(Context c, Skin skin, int accent, boolean highlighted) {
        boolean dark = skin.dark();
        float r = dpf(c, Design.frosted() ? 24f : Design.isExpressive() ? 24f : 18f);
        int fill;
        if (Design.frosted()) {
            fill = dark ? Color.argb(highlighted ? 84 : 58, 28, 32, 48)
                    : Color.argb(highlighted ? 196 : 168, 255, 255, 255);
        } else if (highlighted) {
            fill = Expressive.mix(skin.card, accent, dark ? 0.22f : 0.14f);
        } else {
            fill = skin.card;
        }
        int stroke = highlighted
                ? ((accent & 0x00FFFFFF) | (dark ? 0xAA000000 : 0x88000000))
                : (dark ? 0x1EFFFFFF : 0x16000000);
        return roundedRect(fill, r, stroke, dp(c, highlighted ? 1.5f : 1f));
    }

    static float luminance(int color) {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f;
    }

    static int contrastInk(int bg) {
        return luminance(bg) > 0.56f ? 0xFF111318 : 0xFFFFFFFF;
    }

    // =========================================================================
    //  1. SwatchCircle: Pure visual color circle (no hex text)
    // =========================================================================

    static final class SwatchCircle extends View {
        private int color;
        private int secondaryColor;
        private int tertiaryColor;
        private boolean selected;
        private boolean isCustomWheel;
        private float selectAnim;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arcRect = new RectF();
        private ValueAnimator animator;

        SwatchCircle(Context c, int color, boolean selected) {
            super(c);
            this.color = color;
            this.selected = selected;
            this.selectAnim = selected ? 1f : 0f;
            ringPaint.setStyle(Paint.Style.STROKE);
            checkPaint.setStyle(Paint.Style.STROKE);
            checkPaint.setStrokeCap(Paint.Cap.ROUND);
            checkPaint.setStrokeJoin(Paint.Join.ROUND);
            setFocusable(true);
            setClickable(true);
        }

        void setTriTone(int primary, int secondary, int tertiary) {
            this.color = primary;
            this.secondaryColor = secondary;
            this.tertiaryColor = tertiary;
            invalidate();
        }

        void setCustomWheelMode(boolean on) {
            this.isCustomWheel = on;
            invalidate();
        }

        void setColorValue(int color) {
            this.color = color;
            invalidate();
        }

        int getColorValue() {
            return color;
        }

        void setSelectedState(boolean chosen, boolean animate) {
            if (this.selected == chosen && !animate) {
                selectAnim = chosen ? 1f : 0f;
                invalidate();
                return;
            }
            this.selected = chosen;
            if (animator != null) animator.cancel();
            if (!animate || !Motion.enabled(getContext())) {
                selectAnim = chosen ? 1f : 0f;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(selectAnim, chosen ? 1f : 0f);
            animator.setDuration(240L);
            animator.setInterpolator(new OvershootInterpolator(1.3f));
            animator.addUpdateListener(a -> {
                selectAnim = (Float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int s = dp(getContext(), 48);
            setMeasuredDimension(resolveSize(s, widthMeasureSpec), resolveSize(s, heightMeasureSpec));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float cx = w * 0.5f, cy = h * 0.5f;
            float d = getResources().getDisplayMetrics().density;
            float outerR = Math.min(w, h) * 0.5f - 2.5f * d;
            float innerR = outerR - (selected ? 4.2f * d * selectAnim : 1.5f * d);

            // Selection halo ring
            if (selectAnim > 0.02f) {
                ringPaint.setStrokeWidth(2.4f * d);
                int halo = isCustomWheel ? color : (secondaryColor != 0 ? color : color);
                if (Color.alpha(halo) < 80) halo = 0xFF7C5CFF;
                ringPaint.setColor(halo);
                ringPaint.setAlpha(Math.round(255 * Math.min(1f, selectAnim)));
                canvas.drawCircle(cx, cy, outerR - 1f * d, ringPaint);
            }

            // Fill: Rainbow hue ring icon for custom wheel, tri-tone Material pill, or pure circle
            if (isCustomWheel && Color.alpha(color) == 0) {
                int[] sweepColors = {
                        0xFFFF4D4D, 0xFFFFB84D, 0xFFFFFF4D, 0xFF4DFF88,
                        0xFF4DD2FF, 0xFF6B5BFF, 0xFFFF4DD2, 0xFFFF4D4D
                };
                android.graphics.SweepGradient sg = new android.graphics.SweepGradient(cx, cy, sweepColors, null);
                fillPaint.setShader(sg);
                canvas.drawCircle(cx, cy, innerR, fillPaint);
                fillPaint.setShader(null);
                fillPaint.setColor(0x55FFFFFF);
                canvas.drawCircle(cx, cy, innerR * 0.44f, fillPaint);
            } else if (secondaryColor != 0 && tertiaryColor != 0) {
                arcRect.set(cx - innerR, cy - innerR, cx + innerR, cy + innerR);
                fillPaint.setShader(null);
                fillPaint.setColor(color);
                canvas.drawArc(arcRect, 180f, 180f, true, fillPaint);
                fillPaint.setColor(secondaryColor);
                canvas.drawArc(arcRect, 90f, 90f, true, fillPaint);
                fillPaint.setColor(tertiaryColor);
                canvas.drawArc(arcRect, 0f, 90f, true, fillPaint);
            } else {
                fillPaint.setShader(null);
                fillPaint.setColor(color);
                canvas.drawCircle(cx, cy, innerR, fillPaint);
            }

            // Crisp hairline rim so black/white swatches stay distinct
            ringPaint.setStrokeWidth(1.1f * d);
            ringPaint.setColor(luminance(color) > 0.72f ? 0x33000000 : 0x38FFFFFF);
            canvas.drawCircle(cx, cy, innerR - 0.5f * d, ringPaint);

            // Checkmark inside active swatch
            if (selectAnim > 0.25f) {
                checkPaint.setColor(contrastInk(color));
                checkPaint.setAlpha(Math.round(255 * Math.min(1f, (selectAnim - 0.25f) / 0.75f)));
                checkPaint.setStrokeWidth(2.2f * d);
                float r = innerR * 0.36f;
                Path tick = new Path();
                tick.moveTo(cx - r * 0.9f, cy + r * 0.05f);
                tick.lineTo(cx - r * 0.15f, cy + r * 0.8f);
                tick.lineTo(cx + r * 0.95f, cy - r * 0.55f);
                canvas.drawPath(tick, checkPaint);
            }
        }
    }

    // =========================================================================
    //  2. ColorRoleRow: Role label + visual color circle (opens ColorWheelPicker)
    // =========================================================================

    static View colorRoleRow(Context c, Skin skin, int accent, String title, String note,
                             int currentColor, boolean hasCustom, Runnable onClick, Runnable onReset) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        row.setBackground(expressCardBg(c, skin, accent, false));
        row.setOnClickListener(v -> {
            Motion.press(v);
            onClick.run();
        });

        SwatchCircle preview = new SwatchCircle(c, currentColor, hasCustom);
        preview.setClickable(false);
        preview.setFocusable(false);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(c, 42), dp(c, 42));
        dotLp.rightMargin = dp(c, 14);
        row.addView(preview, dotLp);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextColor(skin.text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);

        if (note != null && !note.isEmpty()) {
            TextView sub = new TextView(c);
            sub.setText(note);
            sub.setTextColor(skin.muted());
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            sub.setMaxLines(1);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(sub);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (hasCustom && onReset != null) {
            TextView resetBtn = new TextView(c);
            resetBtn.setText(Local.of("Сброс"));
            resetBtn.setTextColor(accent);
            resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            resetBtn.setTypeface(Typeface.DEFAULT_BOLD);
            resetBtn.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 6));
            resetBtn.setBackground(roundedRect(Expressive.mix(skin.card, accent, 0.16f), dpf(c, 12f), 0, 0));
            resetBtn.setOnClickListener(v -> {
                Motion.press(v);
                onReset.run();
            });
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.leftMargin = dp(c, 8);
            row.addView(resetBtn, rLp);
        }
        return row;
    }

    // =========================================================================
    //  3. ThemePreviewCard: Visual theme card with mini mock UI & color dots
    // =========================================================================

    static final class ThemePreviewCard extends LinearLayout {
        ThemePreviewCard(Context c, Skin skin, int presetIndex, boolean chosen, Runnable onTap) {
            super(c);
            boolean dark = skin.dark();
            int[] p = Themes.presetPreview(presetIndex, dark);
            int bg = p[0], card = p[1], accent = p[2], text = p[3];

            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
            float radius = dpf(c, Design.isExpressive() ? 22f : 16f);
            int stroke = chosen ? accent : (skin.dark() ? 0x22FFFFFF : 0x18000000);
            setBackground(roundedRect(skin.card, radius, stroke, dp(c, chosen ? 2.2f : 1f)));

            // Mini phone mock preview
            MiniThemeArt art = new MiniThemeArt(c, bg, card, accent, text, chosen);
            addView(art, new LayoutParams(dp(c, 108), dp(c, 68)));

            // Preset name
            TextView name = new TextView(c);
            name.setText(Themes.presetName(presetIndex));
            name.setTextColor(chosen ? accent : skin.text);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            name.setTypeface(chosen ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            LayoutParams nLp = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nLp.topMargin = dp(c, 6);
            addView(name, nLp);

            setOnClickListener(v -> {
                Motion.press(v);
                onTap.run();
            });
        }

        private static final class MiniThemeArt extends View {
            private final int bg, card, accent, text;
            private final boolean chosen;
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();

            MiniThemeArt(Context c, int bg, int card, int accent, int text, boolean chosen) {
                super(c);
                this.bg = bg;
                this.card = card;
                this.accent = accent;
                this.text = text;
                this.chosen = chosen;
            }

            @Override
            protected void onDraw(Canvas canvas) {
                float w = getWidth(), h = getHeight();
                float d = getResources().getDisplayMetrics().density;
                r.set(0, 0, w, h);
                p.setColor(bg);
                canvas.drawRoundRect(r, 12f * d, 12f * d, p);

                // Top header bar lines
                p.setColor(text);
                p.setAlpha(210);
                r.set(10f * d, 10f * d, w * 0.52f, 15f * d);
                canvas.drawRoundRect(r, 2.5f * d, 2.5f * d, p);

                // Inner surface card
                p.setAlpha(255);
                p.setColor(card);
                r.set(8f * d, 22f * d, w - 8f * d, h - 10f * d);
                canvas.drawRoundRect(r, 9f * d, 9f * d, p);

                // Content bar inside card
                p.setColor(text);
                p.setAlpha(150);
                r.set(14f * d, 30f * d, w * 0.65f, 35f * d);
                canvas.drawRoundRect(r, 2.5f * d, 2.5f * d, p);

                // Accent pill button + toggle dot
                p.setAlpha(255);
                p.setColor(accent);
                r.set(14f * d, h - 24f * d, w * 0.48f, h - 15f * d);
                canvas.drawRoundRect(r, 5f * d, 5f * d, p);

                canvas.drawCircle(w - 19f * d, 13f * d, 5f * d, p);
                if (chosen) {
                    p.setColor(contrastInk(accent));
                    p.setStrokeWidth(1.6f * d);
                    p.setStyle(Paint.Style.STROKE);
                    canvas.drawLine(w - 21.5f * d, 13f * d, w - 19.5f * d, 15f * d, p);
                    canvas.drawLine(w - 19.5f * d, 15f * d, w - 16f * d, 11f * d, p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
        }
    }

    // =========================================================================
    //  4. StylePreviewCard: Visual card for Expressive / Material You / Liquid Glass / Acrylic
    // =========================================================================

    static View stylePreviewCard(Context c, Skin skin, UiStyle style, boolean active, int accent,
                                 Runnable onSelect, Runnable onLongPress) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        float rad = dpf(c, Design.isExpressive() ? 22f : 16f);
        card.setBackground(roundedRect(skin.card, rad, active ? accent : (skin.dark() ? 0x22FFFFFF : 0x16000000),
                dp(c, active ? 2.2f : 1f)));

        MiniStyleArt art = new MiniStyleArt(c, style, skin.dark(), accent, active);
        card.addView(art, new LinearLayout.LayoutParams(dp(c, 132), dp(c, 74)));

        TextView title = new TextView(c);
        title.setText(style.name);
        title.setTextColor(active ? accent : skin.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(c, 8);
        card.addView(title, tLp);

        TextView badge = new TextView(c);
        String kind = style.base == UiStyle.GLASS ? "Optics • Blur"
                : style.base == UiStyle.FLUENT ? "Acrylic • Depth"
                : style.bounce >= 1.0f ? "Expressive • Spring" : "Dynamic • Clean";
        badge.setText(kind);
        badge.setTextColor(skin.muted());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        badge.setSingleLine(true);
        card.addView(badge);

        card.setOnClickListener(v -> {
            Motion.press(v);
            onSelect.run();
        });
        if (onLongPress != null) {
            card.setOnLongClickListener(v -> {
                onLongPress.run();
                return true;
            });
        }
        return card;
    }

    private static final class MiniStyleArt extends View {
        private final UiStyle style;
        private final boolean dark;
        private final int accent;
        private final boolean active;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        MiniStyleArt(Context c, UiStyle style, boolean dark, int accent, boolean active) {
            super(c);
            this.style = style;
            this.dark = dark;
            this.accent = accent;
            this.active = active;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float d = getResources().getDisplayMetrics().density;
            r.set(0, 0, w, h);

            if (style.base == UiStyle.GLASS) {
                p.setShader(new LinearGradient(0, 0, w, h,
                        new int[]{0xFF1A2540, 0xFF3E2A5C, 0xFF15384B}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(r, 14f * d, 14f * d, p);
                p.setShader(null);
                // Glowing bokeh behind glass
                p.setColor(accent);
                p.setAlpha(135);
                canvas.drawCircle(w * 0.28f, h * 0.35f, 18f * d, p);
                p.setColor(0xFF06B6D4);
                p.setAlpha(120);
                canvas.drawCircle(w * 0.72f, h * 0.65f, 20f * d, p);
                // Glass pane
                r.set(12f * d, 14f * d, w - 12f * d, h - 14f * d);
                p.setColor(0x3CFFFFFF);
                canvas.drawRoundRect(r, 12f * d, 12f * d, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.3f * d);
                p.setColor(0x99FFFFFF);
                canvas.drawRoundRect(r, 12f * d, 12f * d, p);
                p.setStyle(Paint.Style.FILL);
            } else if (style.base == UiStyle.FLUENT) {
                p.setColor(dark ? 0xFF101218 : 0xFFE9EDF5);
                canvas.drawRoundRect(r, 12f * d, 12f * d, p);
                r.set(10f * d, 12f * d, w - 10f * d, h - 12f * d);
                p.setColor(dark ? 0xFF202532 : 0xFFFFFFFF);
                canvas.drawRoundRect(r, 8f * d, 8f * d, p);
                p.setColor(accent);
                r.set(16f * d, 22f * d, 20f * d, h - 22f * d);
                canvas.drawRoundRect(r, 2f * d, 2f * d, p);
            } else if (style.bounce >= 1.0f) {
                // Material 3 Expressive: oversized bubbly pills + dynamic accent card
                int g = dark ? 0xFF15121D : 0xFFF5F1FA;
                p.setColor(g);
                canvas.drawRoundRect(r, 16f * d, 16f * d, p);
                p.setColor(Expressive.mix(g, accent, 0.26f));
                r.set(10f * d, 12f * d, w * 0.64f, h - 14f * d);
                canvas.drawRoundRect(r, 14f * d, 14f * d, p);
                p.setColor(accent);
                r.set(w * 0.68f, 12f * d, w - 10f * d, h - 14f * d);
                canvas.drawRoundRect(r, 14f * d, 14f * d, p);
            } else {
                // Material You: calmer tonal tiles
                int g = dark ? 0xFF141518 : 0xFFF2F3F6;
                p.setColor(g);
                canvas.drawRoundRect(r, 12f * d, 12f * d, p);
                p.setColor(dark ? 0xFF22242A : 0xFFFFFFFF);
                r.set(10f * d, 12f * d, w - 10f * d, h * 0.56f);
                canvas.drawRoundRect(r, 9f * d, 9f * d, p);
                p.setColor(Expressive.mix(g, accent, 0.22f));
                r.set(10f * d, h * 0.64f, w - 10f * d, h - 12f * d);
                canvas.drawRoundRect(r, 9f * d, 9f * d, p);
            }
            if (active) {
                p.setColor(accent);
                canvas.drawCircle(w - 14f * d, 14f * d, 6f * d, p);
            }
        }
    }

    // =========================================================================
    //  5. GlassOpticsPreviewCard: Real-time optical preview above Liquid Glass sliders
    // =========================================================================

    static final class GlassOpticsPreviewCard extends View {
        private final GlassOptics optics = new GlassOptics();
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cardRect = new RectF();
        private final int accent;
        private float touchX = -1f, touchY = -1f;

        GlassOpticsPreviewCard(Context c, int accent) {
            super(c);
            this.accent = accent;
            setClickable(true);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(getContext(), 96));
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                touchX = event.getX();
                touchY = event.getY();
                invalidate();
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                touchX = -1f;
                invalidate();
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float d = getResources().getDisplayMetrics().density;
            cardRect.set(0, 0, w, h);

            // Rich colorful background shapes behind glass so refraction & dispersion are clearly visible
            bgPaint.setShader(new LinearGradient(0, 0, w, h,
                    new int[]{0xFF11182C, Expressive.mix(0xFF1A1E36, accent, 0.45f), 0xFF0E2936},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(cardRect, 20f * d, 20f * d, bgPaint);
            bgPaint.setShader(null);

            bgPaint.setColor(accent);
            bgPaint.setAlpha(200);
            canvas.drawCircle(w * 0.20f, h * 0.48f, 26f * d, bgPaint);
            bgPaint.setColor(0xFF00D4FF);
            bgPaint.setAlpha(185);
            canvas.drawCircle(w * 0.55f, h * 0.25f, 22f * d, bgPaint);
            bgPaint.setColor(0xFFFF4FD8);
            bgPaint.setAlpha(175);
            canvas.drawCircle(w * 0.84f, h * 0.65f, 24f * d, bgPaint);

            // Overlay floating glass slab rendered via GlassOptics.drawCustom with live Design tuning
            float pad = 12f * d;
            RectF slab = new RectF(pad, pad, w - pad, h - pad);
            optics.drawCustom(canvas, this, slab, 18f * d, 18f * d,
                    0x26FFFFFF, touchX >= 0 ? 1f : 0f,
                    Design.glassBlur(), Design.glassRefraction(),
                    Design.glassDispersion(), Design.glassSpecular());

            if (touchX >= 0 && Design.glassTouchGlow()) {
                bgPaint.setShader(new android.graphics.RadialGradient(touchX, touchY, 54f * d,
                        0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(slab, 18f * d, 18f * d, bgPaint);
                bgPaint.setShader(null);
            }

            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(14f * getResources().getDisplayMetrics().scaledDensity);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(Local.of("Нажми и проведи по стеклу"), w * 0.5f, h * 0.55f, textPaint);
        }
    }

    // =========================================================================
    //  6. StudioDock: 4-tab Expressive / Liquid Glass bottom dock
    // =========================================================================

    interface TabSelected { void onTab(int index); }

    static View studioDock(Context c, Skin skin, int accent, int activeTab, String[] labels,
                           String[] icons, TabSelected callback) {
        boolean dark = skin.dark();
        LinearLayout dock = new LinearLayout(c);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
        dock.setElevation(dpf(c, 12f));

        int dockFill = Design.frosted()
                ? (dark ? Color.argb(180, 22, 24, 34) : Color.argb(218, 250, 251, 255))
                : Expressive.mix(skin.page, skin.card, 0.85f);
        int dockStroke = dark ? 0x36FFFFFF : 0x22000000;
        dock.setBackground(roundedRect(dockFill, dpf(c, 28f), dockStroke, dp(c, 1f)));

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean sel = i == activeTab;

            LinearLayout item = new LinearLayout(c);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(c, 6), dp(c, 7), dp(c, 6), dp(c, 7));

            if (sel) {
                int pillFill = Expressive.mix(dockFill, accent, dark ? 0.30f : 0.18f);
                item.setBackground(roundedRect(pillFill, dpf(c, 22f),
                        Design.frosted() ? ((accent & 0x00FFFFFF) | 0x55000000) : 0, dp(c, 1f)));
            }

            ImageView iv = new ImageView(c);
            int iconColor = sel ? (dark ? Color.WHITE : accent) : skin.muted();
            iv.setImageDrawable(SettingsGlyph.make(icons[i], iconColor));
            item.addView(iv, new LinearLayout.LayoutParams(dp(c, 21), dp(c, 21)));

            TextView tv = new TextView(c);
            tv.setText(labels[i]);
            tv.setTextColor(sel ? (dark ? Color.WHITE : accent) : skin.muted());
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tv.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvLp.topMargin = dp(c, 2);
            item.addView(tv, tvLp);

            item.setOnClickListener(v -> {
                Motion.press(v);
                callback.onTab(idx);
            });
            dock.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return dock;
    }

    // =========================================================================
    //  7. ExpressiveSlider & ChipFlow & FontCarousel & AvatarShapeCarousel
    // =========================================================================

    interface OnSliderChanged { void onChange(int value); }

    static View expressiveSlider(Context c, Skin skin, int accent, String title, int value, int min, int max,
                                 String unit, OnSliderChanged onChanged) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 10));

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = new TextView(c);
        label.setText(title);
        label.setTextColor(skin.text);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView badge = new TextView(c);
        badge.setText(value + unit);
        badge.setTextColor(accent);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(dp(c, 9), dp(c, 3), dp(c, 9), dp(c, 3));
        badge.setBackground(roundedRect(Expressive.mix(skin.card, accent, 0.16f), dpf(c, 10f), 0, 0));
        header.addView(badge);
        box.addView(header);

        SeekBar bar = new SeekBar(c);
        bar.setMax(Math.max(1, max - min));
        bar.setProgress(Math.max(0, Math.min(max - min, value - min)));
        Expressive.slider(bar, accent, skin.muted());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                badge.setText(v + unit);
                if (fromUser) onChanged.onChange(v);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(c, 6);
        box.addView(bar, barLp);
        return box;
    }

    interface OnChipPicked { void onPick(int index); }

    static View chipFlow(Context c, Skin skin, int accent, String[] labels, int selected, OnChipPicked cb) {
        HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(c, 16), dp(c, 4), dp(c, 16), dp(c, 6));

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean sel = idx == selected;
            TextView chip = new TextView(c);
            chip.setText(labels[i]);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setMinWidth(dp(c, 58));
            chip.setGravity(Gravity.CENTER);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            chip.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            chip.setTextColor(sel ? contrastInk(accent) : skin.text);
            chip.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
            int fill = sel ? accent : Expressive.mix(skin.card, skin.text, skin.dark() ? 0.08f : 0.05f);
            chip.setBackground(roundedRect(fill, dpf(c, 18f),
                    sel ? 0 : (skin.dark() ? 0x22FFFFFF : 0x16000000), dp(c, 1f)));
            chip.setOnClickListener(v -> {
                Motion.press(v);
                cb.onPick(idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(c, 8);
            row.addView(chip, lp);
        }
        scroll.addView(row);
        return scroll;
    }

    interface OnStringPicked { void onPick(String value); }

    static View fontCarousel(Context c, Skin skin, int accent, java.util.List<String> keys,
                             java.util.List<String> names, String current,
                             OnStringPicked onPick) {
        final HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6));

        View selectedTile = null;
        for (int i = 0; i < keys.size(); i++) {
            final String key = keys.get(i);
            final String name = names.get(i);
            boolean sel = key.equals(current);

            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setMinimumWidth(dp(c, 108));
            tile.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
            tile.setBackground(roundedRect(
                    sel ? Expressive.mix(skin.card, accent, 0.20f) : skin.card,
                    dpf(c, 18f),
                    sel ? accent : (skin.dark() ? 0x24FFFFFF : 0x18000000),
                    dp(c, sel ? 2f : 1f)));

            TextView sample = new TextView(c);
            sample.setText("Аа Bb");
            sample.setTextColor(sel ? accent : skin.text);
            sample.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
            sample.setTypeface(Fonts.previewTypeface(c, key));
            sample.setSingleLine(true);
            tile.addView(sample);

            TextView lbl = new TextView(c);
            lbl.setText(name);
            lbl.setTextColor(sel ? accent : skin.muted());
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            lbl.setTypeface(Fonts.previewTypeface(c, key));
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            lbl.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lLp.topMargin = dp(c, 4);
            tile.addView(lbl, lLp);

            tile.setOnClickListener(v -> {
                Motion.press(v);
                onPick.onPick(key);
            });
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) tLp.leftMargin = dp(c, 10);
            row.addView(tile, tLp);
            if (sel) selectedTile = tile;
        }
        scroll.addView(row);

        if (selectedTile != null) {
            final View target = selectedTile;
            scroll.post(() -> {
                int center = target.getLeft() - (scroll.getWidth() - target.getWidth()) / 2;
                scroll.smoothScrollTo(Math.max(0, center), 0);
            });
        }
        return scroll;
    }

    static View avatarShapeCarousel(Context c, Skin skin, int accent, String current,
                                    OnStringPicked onPick) {
        final HorizontalScrollView scroll = new HorizontalScrollView(c);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6));

        View selectedTile = null;
        for (int i = 0; i < AvatarShape.ALL.length; i++) {
            final String key = AvatarShape.ALL[i];
            boolean sel = key.equals(current);

            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setMinimumWidth(dp(c, 96));
            tile.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
            tile.setBackground(roundedRect(
                    sel ? Expressive.mix(skin.card, accent, 0.18f) : skin.card,
                    dpf(c, 18f),
                    sel ? accent : (skin.dark() ? 0x24FFFFFF : 0x18000000),
                    dp(c, sel ? 2f : 1f)));

            ImageView iv = new ImageView(c);
            Bitmap bmp = AvatarShape.picture(key, dp(c, 46), accent);
            if (bmp != null) iv.setImageBitmap(bmp);
            tile.addView(iv, new LinearLayout.LayoutParams(dp(c, 46), dp(c, 46)));

            TextView lbl = new TextView(c);
            lbl.setText(AvatarShape.nameOf(key));
            lbl.setTextColor(sel ? accent : skin.muted());
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            lbl.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            lbl.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lLp.topMargin = dp(c, 6);
            tile.addView(lbl, lLp);

            tile.setOnClickListener(v -> {
                Motion.press(v);
                onPick.onPick(key);
            });
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) tLp.leftMargin = dp(c, 10);
            row.addView(tile, tLp);
            if (sel) selectedTile = tile;
        }
        scroll.addView(row);

        if (selectedTile != null) {
            final View target = selectedTile;
            scroll.post(() -> {
                int center = target.getLeft() - (scroll.getWidth() - target.getWidth()) / 2;
                scroll.smoothScrollTo(Math.max(0, center), 0);
            });
        }
        return scroll;
    }
}
