package com.imbatok.mod;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;

/**
 * Material 3 Expressive feed action button customizer & custom like icons.
 * All preferences are cached in memory for zero-jank scrolling.
 */
public final class RailStyle {

    private RailStyle() {}

    public static final String KEY_SHAPE = "rail_shape";
    public static final String KEY_BG_MODE = "rail_bg_mode"; // 0=Material You, 1=Liquid Glass, 2=Tonal
    public static final String KEY_LIKE_ICON = "rail_like_icon";
    public static final String KEY_DISC_SHAPE = "rail_disc_shape";
    public static final String KEY_DISC_SPIN = "rail_disc_spin";
    public static final String KEY_FOLLOW_SHAPE = "rail_follow_shape";
    public static final String KEY_SCALE = "rail_scale"; // 80..120 (%)
    public static final String KEY_ALPHA = "rail_alpha"; // 20..100 (%)

    public static final String[] SHAPES = {
            "none", "circle", "rounded", "clover", "burst", "sun", "pentagon", "pill"
    };
    public static final String[] DISC_SHAPES = {
            "circle", "vinyl", "clover", "rounded", "hexagon"
    };
    public static final String[] LIKE_ICONS = {
            "tiktok", "youtube", "twitch", "instagram", "twitter", "tg_star"
    };

    public static final int BG_MATERIAL_YOU = 0;
    public static final int BG_LIQUID_GLASS = 1;
    public static final int BG_TONAL = 2;

    private static volatile String cShape, cDiscShape, cFollowShape, cLikeIcon;
    private static volatile int cBgMode = -1, cScale = -1, cAlpha = -1;
    private static volatile Boolean cDiscSpin;

    private static SharedPreferences prefs() {
        Context c = ImbaTok.context();
        return c == null ? null : c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
    }

    static void reloadSettings() {
        cShape = cDiscShape = cFollowShape = cLikeIcon = null;
        cBgMode = cScale = cAlpha = -1;
        cDiscSpin = null;
    }

    public static String shape() {
        if (cShape != null) return cShape;
        SharedPreferences p = prefs();
        if (p == null) return "none";
        cShape = p.getString(KEY_SHAPE, "none");
        return cShape;
    }

    public static void setShape(String v) {
        cShape = v;
        SharedPreferences p = prefs();
        if (p != null) p.edit().putString(KEY_SHAPE, v).apply();
        FeedRail.restyle();
    }

    public static int bgMode() {
        if (cBgMode >= 0) return cBgMode;
        SharedPreferences p = prefs();
        if (p == null) return BG_MATERIAL_YOU;
        cBgMode = Math.max(0, Math.min(2, p.getInt(KEY_BG_MODE, BG_MATERIAL_YOU)));
        return cBgMode;
    }

    public static void setBgMode(int m) {
        cBgMode = Math.max(0, Math.min(2, m));
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_BG_MODE, cBgMode).apply();
        FeedRail.restyle();
    }

    public static String likeIcon() {
        if (cLikeIcon != null) return cLikeIcon;
        SharedPreferences p = prefs();
        if (p == null) return "tiktok";
        cLikeIcon = p.getString(KEY_LIKE_ICON, "tiktok");
        return cLikeIcon;
    }

    public static void setLikeIcon(String v) {
        cLikeIcon = v;
        SharedPreferences p = prefs();
        if (p != null) p.edit().putString(KEY_LIKE_ICON, v).apply();
        FeedRail.restyle();
    }

    public static String discShape() {
        if (cDiscShape != null) return cDiscShape;
        SharedPreferences p = prefs();
        if (p == null) return "circle";
        cDiscShape = p.getString(KEY_DISC_SHAPE, "circle");
        return cDiscShape;
    }

    public static void setDiscShape(String v) {
        cDiscShape = v;
        SharedPreferences p = prefs();
        if (p != null) p.edit().putString(KEY_DISC_SHAPE, v).apply();
    }

    public static boolean discSpin() {
        if (cDiscSpin != null) return cDiscSpin;
        SharedPreferences p = prefs();
        if (p == null) return true;
        cDiscSpin = p.getBoolean(KEY_DISC_SPIN, true);
        return cDiscSpin;
    }

    public static void setDiscSpin(boolean on) {
        cDiscSpin = on;
        SharedPreferences p = prefs();
        if (p != null) p.edit().putBoolean(KEY_DISC_SPIN, on).apply();
    }

    public static String followShape() {
        if (cFollowShape != null) return cFollowShape;
        SharedPreferences p = prefs();
        if (p == null) return "circle";
        cFollowShape = p.getString(KEY_FOLLOW_SHAPE, "circle");
        return cFollowShape;
    }

    public static void setFollowShape(String v) {
        cFollowShape = v;
        SharedPreferences p = prefs();
        if (p != null) p.edit().putString(KEY_FOLLOW_SHAPE, v).apply();
    }

    public static int scalePct() {
        if (cScale >= 0) return cScale;
        SharedPreferences p = prefs();
        if (p == null) return 100;
        cScale = Math.max(80, Math.min(120, p.getInt(KEY_SCALE, 100)));
        return cScale;
    }

    public static void setScalePct(int v) {
        cScale = Math.max(80, Math.min(120, v));
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_SCALE, cScale).apply();
        FeedRail.restyle();
    }

    public static int alphaPct() {
        if (cAlpha >= 0) return cAlpha;
        SharedPreferences p = prefs();
        if (p == null) return 75;
        cAlpha = Math.max(20, Math.min(100, p.getInt(KEY_ALPHA, 75)));
        return cAlpha;
    }

    public static void setAlphaPct(int v) {
        cAlpha = Math.max(20, Math.min(100, v));
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_ALPHA, cAlpha).apply();
        FeedRail.restyle();
    }

    public static void applyPreset(int preset) {
        if (preset == 0) { // Minimal
            setShape("circle");
            setBgMode(BG_TONAL);
            setLikeIcon("instagram");
            setDiscShape("circle");
            setFollowShape("circle");
            setScalePct(92);
            setAlphaPct(55);
        } else if (preset == 1) { // Expressive M3
            setShape("clover");
            setBgMode(BG_MATERIAL_YOU);
            setLikeIcon("twitter");
            setDiscShape("clover");
            setFollowShape("burst");
            setScalePct(104);
            setAlphaPct(85);
        } else { // Liquid Glass
            setShape("rounded");
            setBgMode(BG_LIQUID_GLASS);
            setLikeIcon("tg_star");
            setDiscShape("vinyl");
            setFollowShape("rounded");
            setScalePct(100);
            setAlphaPct(78);
        }
    }

    public static void resetDefaults() {
        setShape("none");
        setBgMode(BG_MATERIAL_YOU);
        setLikeIcon("tiktok");
        setDiscShape("circle");
        setDiscSpin(true);
        setFollowShape("circle");
        setScalePct(100);
        setAlphaPct(75);
    }

    /** Apply container shape & custom like icon to a native FeedRail slot. */
    static void dress(View slot, int kind) {
        if (slot == null) return;
        String sh = shape();
        if ("none".equals(sh)) {
            if (slot.getBackground() instanceof ExpressiveContainer) {
                slot.setBackground(null);
            }
            return;
        }
        Drawable bg = slot.getBackground();
        if (!(bg instanceof ExpressiveContainer)) {
            slot.setBackground(new ExpressiveContainer(slot));
        } else {
            bg.invalidateSelf();
        }
    }

    /** Expressive M3 / Liquid Glass container drawable for feed rail buttons. */
    static final class ExpressiveContainer extends Drawable {
        private final View host;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();

        ExpressiveContainer(View host) {
            this.host = host;
            stroke.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            String sh = shape();
            if ("none".equals(sh)) return;
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float d = host.getResources().getDisplayMetrics().density;
            float scale = scalePct() / 100f;
            float size = Math.min(b.width(), Math.max(42f * d, b.width())) * 0.86f * scale;
            float cx = b.centerX();
            float cy = b.top + Math.min(b.height() * 0.42f, 24f * d);
            float r = size / 2f;

            int mode = bgMode();
            int alpha = Math.round(alphaPct() * 2.55f);
            int baseColor;
            if (mode == BG_MATERIAL_YOU) {
                baseColor = (Accent.colour() & 0x00FFFFFF) | (Math.min(220, alpha) << 24);
            } else if (mode == BG_LIQUID_GLASS) {
                baseColor = (0x1C1E26 & 0x00FFFFFF) | (Math.min(180, alpha) << 24);
            } else {
                baseColor = (0x141418 & 0x00FFFFFF) | (Math.min(200, alpha) << 24);
            }
            fill.setColor(baseColor);

            path.reset();
            if ("pill".equals(sh)) {
                box.set(cx - r * 0.9f, cy - r * 1.15f, cx + r * 0.9f, cy + r * 1.15f);
                path.addRoundRect(box, r * 0.9f, r * 0.9f, Path.Direction.CW);
            } else if ("circle".equals(sh)) {
                path.addCircle(cx, cy, r, Path.Direction.CW);
            } else {
                AvatarShape.addNamedShape(path, sh, cx, cy, r);
            }
            canvas.drawPath(path, fill);

            if (mode == BG_LIQUID_GLASS || mode == BG_MATERIAL_YOU) {
                stroke.setStrokeWidth(Math.max(1f, d * 0.8f));
                stroke.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                        new int[]{0x90FFFFFF, 0x20FFFFFF}, null, Shader.TileMode.CLAMP));
                canvas.drawPath(path, stroke);
                stroke.setShader(null);
            }
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { fill.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Draw any of the 6 custom Like icons inside (cx, cy, radius). */
    static void drawLikeGlyph(Canvas canvas, String style, float cx, float cy, float r, boolean active, int activeColor, Paint paint) {
        paint.setStyle(active ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(Math.max(1.5f, r * 0.16f));
        paint.setColor(active ? activeColor : 0xFFFFFFFF);

        Path p = new Path();
        if ("youtube".equals(style)) {
            // Thumbs up
            p.moveTo(cx - r * 0.25f, cy - r * 0.1f);
            p.lineTo(cx + r * 0.05f, cy - r * 0.72f);
            p.quadTo(cx + r * 0.28f, cy - r * 0.72f, cx + r * 0.22f, cy - r * 0.25f);
            p.lineTo(cx + r * 0.62f, cy - r * 0.25f);
            p.quadTo(cx + r * 0.78f, cy - r * 0.25f, cx + r * 0.72f, cy - r * 0.02f);
            p.lineTo(cx + r * 0.56f, cy + r * 0.58f);
            p.quadTo(cx + r * 0.50f, cy + r * 0.72f, cx + r * 0.32f, cy + r * 0.72f);
            p.lineTo(cx - r * 0.25f, cy + r * 0.72f);
            p.close();
            p.addRect(cx - r * 0.68f, cy - r * 0.1f, cx - r * 0.36f, cy + r * 0.72f, Path.Direction.CW);
            canvas.drawPath(p, paint);
        } else if ("tg_star".equals(style)) {
            // 5-point star / Telegram reaction
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2 + i * Math.PI / 5.0;
                float rad = (i % 2 == 0) ? r * 0.85f : r * 0.38f;
                float px = cx + (float) (Math.cos(a) * rad);
                float py = cy + (float) (Math.sin(a) * rad);
                if (i == 0) p.moveTo(px, py); else p.lineTo(px, py);
            }
            p.close();
            canvas.drawPath(p, paint);
        } else if ("twitch".equals(style)) {
            // Bold geometric Twitch-style heart
            p.moveTo(cx, cy + r * 0.72f);
            p.lineTo(cx - r * 0.76f, cy - r * 0.02f);
            p.lineTo(cx - r * 0.76f, cy - r * 0.44f);
            p.lineTo(cx - r * 0.36f, cy - r * 0.68f);
            p.lineTo(cx, cy - r * 0.36f);
            p.lineTo(cx + r * 0.36f, cy - r * 0.68f);
            p.lineTo(cx + r * 0.76f, cy - r * 0.44f);
            p.lineTo(cx + r * 0.76f, cy - r * 0.02f);
            p.close();
            canvas.drawPath(p, paint);
        } else {
            // Smooth heart (tiktok / instagram / twitter)
            float k = "instagram".equals(style) ? 0.92f : 1.0f;
            p.moveTo(cx, cy + r * 0.68f * k);
            p.cubicTo(cx - r * 0.95f * k, cy + r * 0.1f, cx - r * 0.95f * k, cy - r * 0.72f * k, cx, cy - r * 0.28f * k);
            p.cubicTo(cx + r * 0.95f * k, cy - r * 0.72f * k, cx + r * 0.95f * k, cy + r * 0.1f, cx, cy + r * 0.68f * k);
            p.close();
            canvas.drawPath(p, paint);
            if ("twitter".equals(style) && active) {
                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(Math.max(1f, r * 0.1f));
                ring.setColor((activeColor & 0x00FFFFFF) | 0x88000000);
                canvas.drawCircle(cx, cy, r * 1.08f, ring);
            }
        }
    }

    /** Interactive live preview card for the Feed Button Customizer settings page. */
    static View preview(Context context, Skin skin) {
        return new PreviewView(context, skin);
    }

    private static final class PreviewView extends View {
        private final Skin skin;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();
        private boolean liked = true;
        private boolean followed = false;
        private float followMorph = 0f;
        private float likePulse = 1f;
        private final float d;

        PreviewView(Context context, Skin skin) {
            super(context);
            this.skin = skin;
            this.d = context.getResources().getDisplayMetrics().density;
            setOnClickListener(v -> {
                liked = !liked;
                followed = !followed;
                ValueAnimator anim = ValueAnimator.ofFloat(followMorph, followed ? 1f : 0f);
                anim.setDuration(280);
                anim.setInterpolator(new OvershootInterpolator(1.6f));
                anim.addUpdateListener(a -> {
                    followMorph = (Float) a.getAnimatedValue();
                    invalidate();
                });
                anim.start();
                ValueAnimator p = ValueAnimator.ofFloat(0.75f, 1.15f, 1f);
                p.setDuration(260);
                p.addUpdateListener(a -> {
                    likePulse = (Float) a.getAnimatedValue();
                    invalidate();
                });
                p.start();
            });
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.round(132 * d));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            box.set(0, 0, w, h);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Expressive.mix(skin.card, 0xFF0E0F14, 0.72f));
            canvas.drawRoundRect(box, 20 * d, 20 * d, paint);

            text.setColor(0xBBFFFFFF);
            text.setTextSize(12 * d);
            text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(Local.of("Нажми для теста лайка и «+»"), 16 * d, 24 * d, text);

            float cy = h * 0.58f;
            float step = (w - 40 * d) / 5f;
            String sh = shape();
            int mode = bgMode();

            for (int i = 0; i < 5; i++) {
                float cx = 20 * d + step * (i + 0.5f);
                float r = 20 * d * (scalePct() / 100f);
                if (!"none".equals(sh)) {
                    int alpha = Math.round(alphaPct() * 2.55f);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(mode == BG_MATERIAL_YOU ? ((Accent.colour() & 0xFFFFFF) | (Math.min(210, alpha) << 24))
                            : mode == BG_LIQUID_GLASS ? ((0x222632 & 0xFFFFFF) | (Math.min(180, alpha) << 24))
                            : ((0x18181E & 0xFFFFFF) | (Math.min(190, alpha) << 24)));
                    path.reset();
                    if ("pill".equals(sh)) {
                        RectF pr = new RectF(cx - r * 0.9f, cy - r * 1.1f, cx + r * 0.9f, cy + r * 1.1f);
                        path.addRoundRect(pr, r * 0.9f, r * 0.9f, Path.Direction.CW);
                    } else if ("circle".equals(sh)) {
                        path.addCircle(cx, cy, r, Path.Direction.CW);
                    } else {
                        AvatarShape.addNamedShape(path, sh, cx, cy, r);
                    }
                    canvas.drawPath(path, paint);
                }

                float gr = 10 * d;
                if (i == 0) {
                    canvas.save();
                    canvas.scale(likePulse, likePulse, cx, cy);
                    drawLikeGlyph(canvas, likeIcon(), cx, cy, gr, liked, Accent.colour(), paint);
                    canvas.restore();
                } else if (i == 1) {
                    // Comment bubble
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.8f * d);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawCircle(cx, cy - 1 * d, gr * 0.78f, paint);
                } else if (i == 2) {
                    // Bookmark
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.8f * d);
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawRect(cx - gr * 0.5f, cy - gr * 0.7f, cx + gr * 0.5f, cy + gr * 0.7f, paint);
                } else if (i == 3) {
                    // Follow + / check morph badge
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Accent.colour());
                    path.reset();
                    AvatarShape.addNamedShape(path, followShape(), cx, cy, gr * 1.1f);
                    canvas.drawPath(path, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2f * d);
                    paint.setColor(0xFFFFFFFF);
                    canvas.save();
                    canvas.rotate(followMorph * 45f, cx, cy);
                    float arm = gr * 0.55f * (1f - followMorph * 0.25f);
                    canvas.drawLine(cx - arm, cy, cx + arm, cy, paint);
                    canvas.drawLine(cx, cy - arm, cx, cy + arm, paint);
                    canvas.restore();
                } else {
                    // Music disc
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF22222A);
                    path.reset();
                    AvatarShape.addNamedShape(path, discShape(), cx, cy, gr * 1.25f);
                    canvas.drawPath(path, paint);
                    paint.setColor(Accent.colour());
                    canvas.drawCircle(cx, cy, gr * 0.42f, paint);
                }
            }
        }
    }
}
