package com.imbatok.mod;

import java.lang.ref.WeakReference;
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
    public static final String KEY_SPACING = "rail_spacing"; // 0..12 (dp)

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
    private static volatile int cBgMode = -1, cScale = -1, cAlpha = -1, cSpacing = -1;
    private static volatile Boolean cDiscSpin;

    private static SharedPreferences prefs() {
        Context c = ImbaTok.context();
        return c == null ? null : c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
    }

    static void reloadSettings() {
        cShape = cDiscShape = cFollowShape = cLikeIcon = null;
        cBgMode = cScale = cAlpha = cSpacing = -1;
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

    public static int spacingDp() {
        if (cSpacing >= 0) return cSpacing;
        SharedPreferences p = prefs();
        if (p == null) return 4;
        cSpacing = Math.max(0, Math.min(12, p.getInt(KEY_SPACING, 4)));
        return cSpacing;
    }

    public static void setSpacingDp(int v) {
        cSpacing = Math.max(0, Math.min(12, v));
        SharedPreferences p = prefs();
        if (p != null) p.edit().putInt(KEY_SPACING, cSpacing).apply();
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

    private static final int ORIG_BG_TAG = 0x4D617271;
    private static final int FOLLOW_TAG = 0x4D617272;
    private static final int DISC_TAG = 0x4D617273;
    private static final int BOUNCE_TAG = 0x4D617274;
    private static final int PREV_LIKED_TAG = 0x4D617275;
    private static final int DEFER_TAG = 0x4D617276;
    private static final int LIKE_WATCH_TAG = 0x4D617277;
    private static final int[] WIN_LOC = new int[2];
    private static final java.util.WeakHashMap<Class<?>, java.lang.reflect.Method> LOTTIE_PROGRESS =
            new java.util.WeakHashMap<Class<?>, java.lang.reflect.Method>();
    private static volatile java.lang.reflect.Method tuxTintMethod;
    private static volatile boolean tuxTintProbed;

    static boolean isDefault() {
        return "none".equals(shape())
                && "tiktok".equals(likeIcon())
                && "circle".equals(discShape())
                && discSpin()
                && "circle".equals(followShape());
    }

    /** Apply container shape & custom like icon to a native FeedRail slot. */
    static void dress(View slot, int kind) {
        if (slot == null) return;
        tick(slot, kind);
    }

    /** Strict spatial & size guard: ONLY right 25% action rail Views in bounded dp range, never caption/description containers. */
    static boolean isRightRailView(View v, float d, float minWdp, float maxWdp, float minHdp, float maxHdp) {
        if (v == null || !v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE) return false;
        int w = v.getWidth(), h = v.getHeight();
        if (w <= 0 || h <= 0) return false;
        if (w < minWdp * d || w > maxWdp * d || h < minHdp * d || h > maxHdp * d) return false;
        if (isForbiddenCaptionContainer(v)) return false;
        int screenW = v.getResources().getDisplayMetrics().widthPixels;
        if (screenW <= 0) return false;
        v.getLocationInWindow(WIN_LOC);
        float centerX = WIN_LOC[0] + w * 0.5f;
        return centerX >= screenW * 0.75f && WIN_LOC[0] >= screenW * 0.65f && WIN_LOC[0] + w <= screenW + 16f * d;
    }

    private static boolean isForbiddenCaptionContainer(View v) {
        String name = Names.of(v);
        if (!name.isEmpty()) {
            String low = name.toLowerCase(java.util.Locale.ROOT);
            if (low.contains("caption") || low.contains("desc") || low.contains("author")
                    || low.contains("title") || low.contains("nickname") || low.contains("bottom")) {
                return true;
            }
        }
        return false;
    }

    /** Called before frame and on bind: maintains containers, contrast, custom like glyph, and music disc. */
    static void tick(View slot, int kind) {
        if (slot == null || !slot.isAttachedToWindow()) return;
        float d = slot.getResources().getDisplayMetrics().density;
        if (slot.getWidth() == 0 || slot.getHeight() == 0) {
            if (!Boolean.TRUE.equals(slot.getTag(DEFER_TAG))) {
                slot.setTag(DEFER_TAG, Boolean.TRUE);
                slot.post(() -> {
                    slot.setTag(DEFER_TAG, null);
                    tick(slot, kind);
                });
            }
            return;
        }
        ImageView icon = findIconView(slot, d, 0);
        View host = chooseHost(slot, icon, d);

        String sh = shape();
        boolean validHost = host != null && isRightRailView(host, d, 28f, 76f, 28f, 112f);
        if ("none".equals(sh) || !validHost) {
            if (host != null && host.getBackground() instanceof ExpressiveContainer) {
                Object prev = host.getTag(ORIG_BG_TAG);
                host.setBackground(prev instanceof Drawable ? (Drawable) prev : null);
                host.setTag(ORIG_BG_TAG, null);
            }
            if (slot != host && slot.getBackground() instanceof ExpressiveContainer) {
                Object prev = slot.getTag(ORIG_BG_TAG);
                slot.setBackground(prev instanceof Drawable ? (Drawable) prev : null);
                slot.setTag(ORIG_BG_TAG, null);
            }
        } else {
            if (slot != host && slot.getBackground() instanceof ExpressiveContainer) {
                Object prev = slot.getTag(ORIG_BG_TAG);
                slot.setBackground(prev instanceof Drawable ? (Drawable) prev : null);
                slot.setTag(ORIG_BG_TAG, null);
            }
            host.setWillNotDraw(false);
            Drawable bg = host.getBackground();
            if (!(bg instanceof ExpressiveContainer)) {
                host.setTag(ORIG_BG_TAG, bg);
                host.setBackground(new ExpressiveContainer(host, icon));
            } else {
                ((ExpressiveContainer) bg).bindIcon(icon);
                bg.invalidateSelf();
            }
        }

        // Custom Like icon (kind == 0) + auto-contrast tinting on all buttons
        if (kind == 0 && icon != null) {
            applyCustomLike(slot, icon);
        } else if (icon != null) {
            applyAutoContrast(icon, kind, sh);
        }

        if (kind == 3) {
            dressDiscFromSlot(slot);
        }
        // Keep count labels ("17,5 тыс.") comfortably clear of shaped rail containers
        nudgeCountLabel(host != null ? host : slot, icon, d, !"none".equals(sh) && validHost);
    }

    private static void nudgeCountLabel(View container, ImageView icon, float d, boolean active) {
        if (!(container instanceof ViewGroup)) return;
        float push = active ? spacingDp() * d : 0f;
        ViewGroup g = (ViewGroup) container;
        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            if (child instanceof android.widget.TextView && child != icon && child.getVisibility() == View.VISIBLE) {
                if (icon == null || child.getTop() >= icon.getBottom() - 6f * d) {
                    if (Math.abs(child.getTranslationY() - push) > 0.5f) child.setTranslationY(push);
                }
            }
        }
    }

    /** Locate the primary action icon inside a FeedRail slot (digg, comment, fav, share). */
    private static ImageView findIconView(View view, float d, int depth) {
        if (view == null || depth > 6 || view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof ImageView) {
            int w = view.getWidth(), h = view.getHeight();
            if ((w == 0 || (w >= 16f * d && w <= 72f * d)) && (h == 0 || (h >= 16f * d && h <= 72f * d))) {
                return (ImageView) view;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView found = findIconView(g.getChildAt(i), d, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Pick the compact wrapper View that holds the icon inside the right rail, never an oversized full-row parent. */
    private static View chooseHost(View slot, ImageView icon, float d) {
        if (icon != null && isRightRailView(icon, d, 24f, 72f, 24f, 72f)) {
            android.view.ViewParent p = icon.getParent();
            View best = icon;
            for (int i = 0; i < 4 && p instanceof View; i++) {
                View v = (View) p;
                if (isRightRailView(v, d, 28f, 76f, 28f, 112f)) {
                    best = v;
                }
                if (v == slot) break;
                p = v.getParent();
            }
            return best;
        }
        if (isRightRailView(slot, d, 28f, 76f, 28f, 112f)) return slot;
        return icon;
    }

    static int containerFillColor() {
        int mode = bgMode();
        int alpha = Math.round(alphaPct() * 2.55f);
        if (mode == BG_MATERIAL_YOU) {
            return (Accent.colour() & 0x00FFFFFF) | (Math.min(232, alpha) << 24);
        }
        if (mode == BG_LIQUID_GLASS) {
            // Frosted luminous crystal fill on light surfaces, deep smoky crystal on dark surfaces
            boolean light = !Themes.isDark();
            int tint = light ? 0xEEF4FF : 0x1D2230;
            int a = light ? Math.min(220, Math.max(150, alpha)) : Math.min(185, alpha);
            return (tint & 0x00FFFFFF) | (a << 24);
        }
        int tonalTint = !Themes.isDark() ? 0xEAEEF6 : 0x14161D;
        return (tonalTint & 0x00FFFFFF) | (Math.min(210, alpha) << 24);
    }

    private static boolean darkInkOnContainer() {
        if ("none".equals(shape())) return false;
        if (alphaPct() < 35) return false;
        int fill = containerFillColor();
        return NavBar.bright(fill | 0xFF000000) >= 0.54f;
    }

    private static void setTuxTintIfPresent(ImageView icon, int ink) {
        try {
            Class<?> cls = icon.getClass();
            if (!cls.getName().contains("TuxIconView")) return;
            if (!tuxTintProbed) {
                tuxTintProbed = true;
                try { tuxTintMethod = cls.getMethod("setTintColor", int.class); } catch (Throwable ignored) {}
            }
            if (tuxTintMethod != null) tuxTintMethod.invoke(icon, ink);
        } catch (Throwable ignored) {}
    }

    private static void applyAutoContrast(ImageView icon, int kind, String sh) {
        if (icon == null) return;
        // Preserve active bookmark/favorite gold tint
        if (kind == 2 && (icon.isSelected() || icon.isActivated())) {
            if (icon.getTag(BOUNCE_TAG) != null) {
                icon.clearColorFilter();
                icon.setTag(BOUNCE_TAG, null);
            }
            return;
        }
        // Preserve active liked heart tint
        if (kind == 0 && detectLiked(icon, icon, icon.getDrawable())) {
            if (icon.getTag(BOUNCE_TAG) != null) {
                icon.clearColorFilter();
                icon.setTag(BOUNCE_TAG, null);
            }
            return;
        }
        boolean darkInk = darkInkOnContainer();
        if (darkInk) {
            icon.setColorFilter(0xFF14151B, android.graphics.PorterDuff.Mode.SRC_IN);
            setTuxTintIfPresent(icon, 0xFF14151B);
            icon.setTag(BOUNCE_TAG, Boolean.TRUE);
        } else if (Boolean.TRUE.equals(icon.getTag(BOUNCE_TAG))) {
            icon.clearColorFilter();
            setTuxTintIfPresent(icon, 0xFFFFFFFF);
            icon.setTag(BOUNCE_TAG, null);
        }
    }

    private static void applyCustomLike(View slot, ImageView icon) {
        String style = likeIcon();
        Drawable shown = icon.getDrawable();
        if ("tiktok".equals(style)) {
            if (icon.getForeground() instanceof CustomLikeDrawable) {
                icon.setForeground(null);
                icon.setImageAlpha(255);
                if (shown != null) shown.setAlpha(255);
            }
            applyAutoContrast(icon, 0, shape());
            return;
        }
        boolean liked = detectLiked(slot, icon, shown);
        Object prev = icon.getTag(PREV_LIKED_TAG);
        if (prev instanceof Boolean && ((Boolean) prev) != liked) {
            icon.animate().cancel();
            icon.setScaleX(0.76f);
            icon.setScaleY(0.76f);
            icon.animate().scaleX(1f).scaleY(1f).setDuration(260)
                    .setInterpolator(new OvershootInterpolator(2.2f)).start();
        }
        icon.setTag(PREV_LIKED_TAG, Boolean.valueOf(liked));

        int inactiveColor = darkInkOnContainer() ? 0xFF14151B : 0xFFFFFFFF;
        int activeColor = LikeColors.colour();
        if (darkInkOnContainer() && NavBar.bright(activeColor | 0xFF000000) >= 0.62f) {
            activeColor = Expressive.mix(activeColor, 0xFF14151B, 0.38f);
        }

        icon.setImageAlpha(0);
        if (shown != null && shown.getAlpha() != 0) shown.setAlpha(0);
        Drawable fg = icon.getForeground();
        if (fg instanceof CustomLikeDrawable) {
            ((CustomLikeDrawable) fg).update(style, liked, activeColor, inactiveColor);
        } else {
            icon.setForeground(new CustomLikeDrawable(style, liked, activeColor, inactiveColor, icon));
        }
        if (!Boolean.TRUE.equals(icon.getTag(LIKE_WATCH_TAG))) {
            icon.setTag(LIKE_WATCH_TAG, Boolean.TRUE);
            final WeakReference<View> slotRef = new WeakReference<>(slot);
            final WeakReference<ImageView> iconRef = new WeakReference<>(icon);
            icon.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                View s = slotRef.get();
                ImageView iv = iconRef.get();
                if (s != null && iv != null && iv.isAttachedToWindow()) {
                    iv.post(() -> tick(s, 0));
                }
            });
        }
    }

    private static boolean detectLiked(View slot, ImageView icon, Drawable shown) {
        if (icon.isSelected() || icon.isActivated() || slot.isSelected() || slot.isActivated()) return true;
        CharSequence cd = icon.getContentDescription();
        if (cd == null) cd = slot.getContentDescription();
        if (cd != null) {
            String s = cd.toString().toLowerCase(java.util.Locale.ROOT);
            if (s.contains("unlike") || s.contains("liked") || s.contains("cancel like")
                    || s.contains("убрать лайк") || s.contains("отменить") || s.contains("скасувати")) {
                return true;
            }
        }
        if (shown != null) {
            String cname = shown.getClass().getName();
            if (cname.contains("Lottie")) {
                try {
                    Class<?> cls = shown.getClass();
                    java.lang.reflect.Method m;
                    synchronized (LOTTIE_PROGRESS) {
                        m = LOTTIE_PROGRESS.get(cls);
                        if (m == null && !LOTTIE_PROGRESS.containsKey(cls)) {
                            try { m = cls.getMethod("getProgress"); } catch (Throwable ignored) {}
                            LOTTIE_PROGRESS.put(cls, m);
                        }
                    }
                    if (m != null) {
                        Object p = m.invoke(shown);
                        if (p instanceof Number && ((Number) p).floatValue() > 0.35f) return true;
                    }
                } catch (Throwable ignored) {}
            }
            if (shown.getColorFilter() != null) return true;
        }
        return false;
    }

    /** Expressive follow '+' / checkmark badge styling on FeedAvatarDefaultAssem. */
    static void dressAvatar(Object component) {
        if (component == null) return;
        try {
            Object content = component.getClass().getMethod("getContentView").invoke(component);
            if (!(content instanceof View)) return;
            View root = (View) content;
            float d = root.getResources().getDisplayMetrics().density;
            if (root.getWidth() == 0) {
                root.post(() -> dressAvatarView(root, d));
            } else {
                dressAvatarView(root, d);
            }
        } catch (Throwable ignored) {}
    }

    private static void dressAvatarView(View root, float d) {
        String fShape = followShape();
        if ("circle".equals(fShape) && "none".equals(shape())) return;
        View badge = findFollowBadge(root, root, d, 0);
        if (badge == null) return;
        badge.setWillNotDraw(false);
        Drawable bg = badge.getBackground();
        if (!(bg instanceof FollowBadgeDrawable)) {
            badge.setBackground(new FollowBadgeDrawable(badge));
        } else {
            bg.invalidateSelf();
        }
    }

    private static View findFollowBadge(View root, View v, float d, int depth) {
        if (v == null || depth > 5 || v.getVisibility() != View.VISIBLE) return null;
        if (v != root && isRightRailView(v, d, 16f, 36f, 16f, 36f)) {
            int[] ra = new int[2], va = new int[2];
            root.getLocationInWindow(ra);
            v.getLocationInWindow(va);
            if (va[1] - ra[1] >= root.getHeight() * 0.45f) return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findFollowBadge(root, g.getChildAt(i), d, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Style music disc frame & spin toggle strictly inside the right 25% action rail. */
    private static void dressDiscFromSlot(View slot) {
        if (slot == null || !slot.isAttachedToWindow()) return;
        float d = slot.getResources().getDisplayMetrics().density;
        if (!isRightRailView(slot, d, 24f, 96f, 24f, 140f)) return;
        View p = slot;
        for (int i = 0; i < 4 && p != null && p.getParent() instanceof View; i++) {
            View cand = (View) p.getParent();
            if (cand.getWidth() > 0 && cand.getWidth() > 140f * d) break;
            p = cand;
            String n = Names.of(p);
            if ("lje".equals(n) || i == 2) break;
        }
        if (!(p instanceof ViewGroup)) return;
        View disc = findMusicDisc((ViewGroup) p, d, 0);
        if (disc == null) return;
        if (!discSpin()) {
            disc.clearAnimation();
            disc.setRotation(0f);
            if (disc instanceof ViewGroup) {
                ViewGroup dg = (ViewGroup) disc;
                for (int i = 0; i < dg.getChildCount(); i++) {
                    View ch = dg.getChildAt(i);
                    ch.clearAnimation();
                    ch.setRotation(0f);
                }
            }
        }
        String dShape = discShape();
        if ("circle".equals(dShape) || !isRightRailView(disc, d, 32f, 64f, 32f, 64f)) {
            if (disc.getForeground() instanceof DiscFrameDrawable) disc.setForeground(null);
            return;
        }
        Drawable fg = disc.getForeground();
        if (!(fg instanceof DiscFrameDrawable)) {
            disc.setForeground(new DiscFrameDrawable(disc));
        } else {
            fg.invalidateSelf();
        }
    }

    private static View findMusicDisc(View view, float d, int depth) {
        if (view == null || depth > 5) return null;
        if (isForbiddenCaptionContainer(view)) return null;
        String n = Names.of(view);
        boolean rightSizeDisc = isRightRailView(view, d, 32f, 64f, 32f, 64f);
        if (("pnv".equals(n) || "videomusiccoverblock".equals(n)) && rightSizeDisc) return view;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findMusicDisc(g.getChildAt(i), d, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Custom live-feed Like icon drawable rendered in foreground over hidden TikTok heart. */
    static final class CustomLikeDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final WeakReference<ImageView> host;
        private String style;
        private boolean active;
        private int activeColor;
        private int inactiveColor;

        CustomLikeDrawable(String style, boolean active, int activeColor, int inactiveColor, ImageView host) {
            this.style = style;
            this.active = active;
            this.activeColor = activeColor;
            this.inactiveColor = inactiveColor;
            this.host = new WeakReference<>(host);
        }

        void update(String style, boolean active, int activeColor, int inactiveColor) {
            if (!style.equals(this.style) || this.active != active
                    || this.activeColor != activeColor || this.inactiveColor != inactiveColor) {
                this.style = style;
                this.active = active;
                this.activeColor = activeColor;
                this.inactiveColor = inactiveColor;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            ImageView v = host.get();
            if (v != null && !"tiktok".equals(likeIcon())) {
                v.setImageAlpha(0);
                Drawable orig = v.getDrawable();
                if (orig != null && orig.getAlpha() != 0) orig.setAlpha(0);
            }
            int pL = v == null ? 0 : v.getPaddingLeft();
            int pT = v == null ? 0 : v.getPaddingTop();
            int pR = v == null ? 0 : v.getPaddingRight();
            int pB = v == null ? 0 : v.getPaddingBottom();
            float w = Math.max(1f, b.width() - pL - pR);
            float h = Math.max(1f, b.height() - pT - pB);
            float cx = b.left + pL + w / 2f;
            float cy = b.top + pT + h / 2f;
            float d = v != null ? v.getResources().getDisplayMetrics().density : 3f;
            float r = Math.min(24f * d, Math.min(w, h) * 0.34f);
            paint.setColor(active ? activeColor : inactiveColor);
            drawLikeGlyph(canvas, style, cx, cy, r, active, activeColor, inactiveColor, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static final class FollowBadgeDrawable extends Drawable {
        private final WeakReference<View> host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        FollowBadgeDrawable(View host) {
            this.host = new WeakReference<>(host);
        }

        @Override
        public void draw(Canvas canvas) {
            View hView = host.get();
            if (hView == null) return;
            float d = hView.getResources().getDisplayMetrics().density;
            if (!isRightRailView(hView, d, 14f, 36f, 14f, 36f)) return;
            Rect b = getBounds();
            if (b.isEmpty() || b.width() > 36f * d || b.height() > 36f * d) return;
            float cx = b.centerX(), cy = b.centerY();
            float r = Math.min(b.width(), b.height()) * 0.46f;
            // Subtle dark cutout halo separates the '+' badge from Cookie/Clover avatars
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, 1.5f * d));
            paint.setColor(0x990E1017);
            path.reset();
            AvatarShape.addNamedShape(path, followShape(), cx, cy, r);
            canvas.drawPath(path, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Accent.colour());
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static final class DiscFrameDrawable extends Drawable {
        private final WeakReference<View> host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        DiscFrameDrawable(View host) {
            this.host = new WeakReference<>(host);
        }

        @Override
        public void draw(Canvas canvas) {
            View hView = host.get();
            if (hView == null) return;
            float d = hView.getResources().getDisplayMetrics().density;
            if (!isRightRailView(hView, d, 32f, 64f, 32f, 64f)) return;
            Rect b = getBounds();
            if (b.isEmpty() || b.width() < 32f * d || b.width() > 64f * d
                    || b.height() < 32f * d || b.height() > 64f * d) return;
            float scale = Math.min(b.width(), b.height()) / (48f * d);
            float cx = b.centerX(), cy = b.centerY();
            float r = Math.min(b.width(), b.height()) * 0.48f;
            String ds = discShape();
            paint.setStyle(Paint.Style.STROKE);
            if ("vinyl".equals(ds)) {
                paint.setColor(0xD8161820);
                paint.setStrokeWidth(Math.max(2f, 5f * d * scale));
                canvas.drawCircle(cx, cy, r * 0.86f, paint);
                paint.setColor(0x55FFFFFF);
                paint.setStrokeWidth(Math.max(0.8f, 1.1f * d * scale));
                canvas.drawCircle(cx, cy, r * 0.96f, paint);
                canvas.drawCircle(cx, cy, r * 0.72f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Accent.colour());
                canvas.drawCircle(cx, cy, r * 0.22f, paint);
            } else {
                paint.setColor((Accent.colour() & 0x00FFFFFF) | 0xCC000000);
                paint.setStrokeWidth(Math.max(1.5f, 2.2f * d * scale));
                path.reset();
                AvatarShape.addNamedShape(path, ds, cx, cy, r);
                canvas.drawPath(path, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Expressive M3 / Liquid Glass container drawable for feed rail buttons. */
    static final class ExpressiveContainer extends Drawable {
        private final WeakReference<View> host;
        private WeakReference<ImageView> iconRef;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF box = new RectF();
        private android.graphics.LinearGradient rimGrad;
        private float lastCx = -1, lastCy = -1, lastR = -1;

        ExpressiveContainer(View host, ImageView icon) {
            this.host = new WeakReference<>(host);
            this.iconRef = new WeakReference<>(icon);
            stroke.setStyle(Paint.Style.STROKE);
        }

        void bindIcon(ImageView icon) {
            if (icon != null) this.iconRef = new WeakReference<>(icon);
        }

        @Override
        public void draw(Canvas canvas) {
            View hView = host.get();
            if (hView == null) return;
            String sh = shape();
            if ("none".equals(sh)) return;
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float d = hView.getResources().getDisplayMetrics().density;
            if (!isRightRailView(hView, d, 28f, 76f, 28f, 112f)) return;
            if (b.width() > 76f * d) return;
            float scale = scalePct() / 100f;
            float size = Math.min(46f * d, Math.max(32f * d, Math.min(b.width(), 40f * d)) * scale);
            float cx = b.centerX();
            float cy = b.top + Math.min(b.height() * 0.38f, 21f * d);
            ImageView iv = iconRef == null ? null : iconRef.get();
            if (iv != null && iv.isAttachedToWindow() && iv.getWidth() > 0 && iv.getHeight() > 0) {
                int pL = iv.getPaddingLeft(), pT = iv.getPaddingTop();
                float icx = pL + (iv.getWidth() - pL - iv.getPaddingRight()) / 2f;
                float icy = pT + (iv.getHeight() - pT - iv.getPaddingBottom()) / 2f;
                View cur = iv;
                for (int step = 0; step < 5 && cur != null && cur != hView; step++) {
                    icx += cur.getLeft() + cur.getTranslationX();
                    icy += cur.getTop() + cur.getTranslationY();
                    android.view.ViewParent par = cur.getParent();
                    cur = par instanceof View ? (View) par : null;
                }
                if (cur == hView) {
                    cx = icx;
                    cy = icy;
                }
            }
            float r = size / 2f;

            int mode = bgMode();
            fill.setColor(containerFillColor());

            path.reset();
            if ("pill".equals(sh)) {
                box.set(cx - r * 0.88f, cy - r * 1.00f, cx + r * 0.88f, cy + r * 1.00f);
                path.addRoundRect(box, r * 0.88f, r * 0.88f, Path.Direction.CW);
            } else if ("circle".equals(sh)) {
                path.addCircle(cx, cy, r, Path.Direction.CW);
            } else {
                AvatarShape.addNamedShape(path, sh, cx, cy, r);
            }
            canvas.drawPath(path, fill);

            if (mode == BG_LIQUID_GLASS || mode == BG_MATERIAL_YOU) {
                stroke.setStrokeWidth(Math.max(1f, d * (mode == BG_LIQUID_GLASS ? 1.35f : 0.9f)));
                if (rimGrad == null || Math.abs(cx - lastCx) > 0.5f || Math.abs(cy - lastCy) > 0.5f || Math.abs(r - lastR) > 0.5f) {
                    lastCx = cx; lastCy = cy; lastR = r;
                    rimGrad = new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                            mode == BG_LIQUID_GLASS ? new int[]{0xDCFFFFFF, 0x32FFFFFF, 0x668AB4FF}
                                    : new int[]{0x77FFFFFF, 0x18FFFFFF},
                            null, Shader.TileMode.CLAMP);
                }
                stroke.setShader(rimGrad);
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
        drawLikeGlyph(canvas, style, cx, cy, r, active, activeColor, 0xFFFFFFFF, paint);
    }

    static void drawLikeGlyph(Canvas canvas, String style, float cx, float cy, float r, boolean active, int activeColor, int inactiveColor, Paint paint) {
        paint.setStyle(active ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(Math.max(1.5f, r * 0.16f));
        paint.setColor(active ? activeColor : inactiveColor);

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
            // Optically centered heart (shifted -0.09r vertically so centroid matches cx, cy)
            float k = "instagram".equals(style) ? 0.90f : ("twitter".equals(style) ? 0.82f : 0.96f);
            float oy = cy - r * 0.08f;
            p.moveTo(cx, oy + r * 0.66f * k);
            p.cubicTo(cx - r * 0.95f * k, oy + r * 0.08f, cx - r * 0.95f * k, oy - r * 0.70f * k, cx, oy - r * 0.26f * k);
            p.cubicTo(cx + r * 0.95f * k, oy - r * 0.70f * k, cx + r * 0.95f * k, oy + r * 0.08f, cx, oy + r * 0.66f * k);
            p.close();
            canvas.drawPath(p, paint);
            if ("twitter".equals(style) && active) {
                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setStyle(Paint.Style.STROKE);
                ring.setStrokeWidth(Math.max(1f, r * 0.11f));
                ring.setColor((activeColor & 0x00FFFFFF) | 0x99000000);
                canvas.drawCircle(cx, cy, r * 0.92f, ring);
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
                float r = 19 * d * (scalePct() / 100f);
                // Slot 3 (Follow '+') and Slot 4 (Music disc) are standalone badges/discs without a double rail container
                if (i < 3 && !"none".equals(sh)) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setShader(null);
                    paint.setColor(containerFillColor());
                    path.reset();
                    if ("pill".equals(sh)) {
                        RectF pr = new RectF(cx - r * 0.88f, cy - r * 1.00f, cx + r * 0.88f, cy + r * 1.00f);
                        path.addRoundRect(pr, r * 0.88f, r * 0.88f, Path.Direction.CW);
                    } else if ("circle".equals(sh)) {
                        path.addCircle(cx, cy, r, Path.Direction.CW);
                    } else {
                        AvatarShape.addNamedShape(path, sh, cx, cy, r);
                    }
                    canvas.drawPath(path, paint);
                    if (mode == BG_LIQUID_GLASS || mode == BG_MATERIAL_YOU) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(Math.max(1f, d * (mode == BG_LIQUID_GLASS ? 1.25f : 0.85f)));
                        paint.setColor(mode == BG_LIQUID_GLASS ? 0xAAFFFFFF : 0x55FFFFFF);
                        canvas.drawPath(path, paint);
                    }
                }

                float gr = 10 * d;
                int iconInk = darkInkOnContainer() ? 0xFF14151B : 0xFFFFFFFF;
                int activeLikeInk = darkInkOnContainer() && NavBar.bright(Accent.colour() | 0xFF000000) >= 0.62f
                        ? Expressive.mix(Accent.colour(), 0xFF14151B, 0.38f) : Accent.colour();
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                if (i == 0) {
                    canvas.save();
                    canvas.scale(likePulse, likePulse, cx, cy);
                    drawLikeGlyph(canvas, likeIcon(), cx, cy, gr, liked, activeLikeInk, iconInk, paint);
                    canvas.restore();
                } else if (i == 1) {
                    // Real speech bubble with bottom-left tail & 3 dots
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(iconInk);
                    path.reset();
                    float bw = gr * 0.92f, bh = gr * 0.78f;
                    RectF bubble = new RectF(cx - bw, cy - bh, cx + bw, cy + bh * 0.82f);
                    path.addRoundRect(bubble, bh * 0.65f, bh * 0.65f, Path.Direction.CW);
                    path.moveTo(cx - bw * 0.45f, cy + bh * 0.62f);
                    path.lineTo(cx - bw * 0.76f, cy + bh * 1.08f);
                    path.lineTo(cx - bw * 0.05f, cy + bh * 0.74f);
                    path.close();
                    canvas.drawPath(path, paint);
                    paint.setColor(darkInkOnContainer() ? 0xFFFFFFFF : 0xFF181A24);
                    float dr = gr * 0.12f;
                    canvas.drawCircle(cx - gr * 0.38f, cy - gr * 0.06f, dr, paint);
                    canvas.drawCircle(cx, cy - gr * 0.06f, dr, paint);
                    canvas.drawCircle(cx + gr * 0.38f, cy - gr * 0.06f, dr, paint);
                } else if (i == 2) {
                    // Real ribbon bookmark with crisp bottom V-notch
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(iconInk);
                    path.reset();
                    float rw = gr * 0.66f, rh = gr * 0.88f;
                    path.moveTo(cx - rw, cy - rh * 0.80f);
                    path.quadTo(cx - rw, cy - rh, cx - rw * 0.65f, cy - rh);
                    path.lineTo(cx + rw * 0.65f, cy - rh);
                    path.quadTo(cx + rw, cy - rh, cx + rw, cy - rh * 0.80f);
                    path.lineTo(cx + rw, cy + rh);
                    path.lineTo(cx, cy + rh * 0.48f);
                    path.lineTo(cx - rw, cy + rh);
                    path.close();
                    canvas.drawPath(path, paint);
                } else if (i == 3) {
                    // Follow '+' badge morphing smoothly into a crisp checkmark (not X)
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Accent.colour());
                    path.reset();
                    AvatarShape.addNamedShape(path, followShape(), cx, cy, gr * 1.15f);
                    canvas.drawPath(path, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2f * d);
                    paint.setColor(NavBar.bright(Accent.colour() | 0xFF000000) >= 0.58f ? 0xFF14151B : 0xFFFFFFFF);
                    float m = Math.max(0f, Math.min(1f, followMorph));
                    if (m < 0.5f) {
                        float t = 1f - m * 2f;
                        float arm = gr * 0.52f * t;
                        canvas.drawLine(cx - arm, cy, cx + arm, cy, paint);
                        canvas.drawLine(cx, cy - arm, cx, cy + arm, paint);
                    } else {
                        float t = (m - 0.5f) * 2f;
                        path.reset();
                        path.moveTo(cx - gr * 0.45f, cy + gr * 0.02f);
                        path.lineTo(cx - gr * 0.10f, cy + gr * 0.36f * t);
                        path.lineTo(cx + gr * 0.48f * t, cy - gr * 0.34f * t);
                        canvas.drawPath(path, paint);
                    }
                } else {
                    // Music disc with vinyl grooves and spin
                    String ds = discShape();
                    float dr = gr * 1.35f;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF1C1E28);
                    path.reset();
                    if ("vinyl".equals(ds)) {
                        canvas.drawCircle(cx, cy, dr, paint);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(1.1f * d);
                        paint.setColor(0x55FFFFFF);
                        canvas.drawCircle(cx, cy, dr * 0.78f, paint);
                        canvas.drawCircle(cx, cy, dr * 0.56f, paint);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Accent.colour());
                        canvas.drawCircle(cx, cy, dr * 0.32f, paint);
                        paint.setColor(0xFF14161F);
                        canvas.drawCircle(cx, cy, dr * 0.11f, paint);
                    } else {
                        AvatarShape.addNamedShape(path, ds, cx, cy, dr);
                        canvas.drawPath(path, paint);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(1.8f * d);
                        paint.setColor(Accent.colour());
                        canvas.drawPath(path, paint);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(Accent.colour());
                        canvas.drawCircle(cx, cy, dr * 0.34f, paint);
                    }
                }
            }
        }
    }
}
