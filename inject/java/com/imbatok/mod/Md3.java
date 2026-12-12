package com.imbatok.mod;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;

/**
 * The feed, the profile and the inbox in the shapes of Material 3.
 *
 * Nothing is moved and nothing is replaced: every view TikTok laid out stays
 * where it was and does what it did. What is added is behind them -- a disc
 * under a button, a card under a row, a capsule under a strip of tabs with a
 * pill under the one that is chosen -- and the corners of the pictures in a
 * grid. Each is a background the mod puts on a view that had none, or a clip
 * on its outline, so each can be taken off again and the screen is TikTok's
 * as it was. There is a switch a screen, and they are taken off when it is
 * turned off.
 *
 * The views are found by what TikTok calls them in this release: a class
 * with a real name where there is one, a resource name where there is not.
 * A name that is not there in some other release finds nothing, and that
 * part of that screen is left as it was.
 *
 * Looking is done when a screen is laid out again, and not more than a few
 * times a second. Lists hand out rows while they scroll without laying the
 * screen out, so the lists that were found are looked at before each frame
 * for rows that have nothing on them yet; that is a handful of views.
 */
final class Md3 {

    private Md3() {}

    static final String KEY_FEED = "md3_feed", KEY_PROFILE = "md3_profile", KEY_INBOX = "md3_inbox", KEY_ICONS = "md3_icons";
    private static final String[] KEYS = {KEY_FEED, KEY_PROFILE, KEY_INBOX, KEY_ICONS};
    private static final int FEED = 0, PROFILE = 1, INBOX = 2, ICONS = 3;
    private static final Boolean[] ON = new Boolean[KEYS.length];

    static boolean isOn(String key) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return on(i);
        return false;
    }

    static void set(String key, boolean value) {
        for (int i = 0; i < KEYS.length; i++) {
            if (!KEYS[i].equals(key)) continue;
            ON[i] = value;
            Context context = ImbaTok.context();
            if (context != null) {
                context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, value).apply();
            }
        }
    }

    private static boolean on(int which) {
        if (Version.LITE) return false;
        // the rounded icons are gone from the settings since 2.1.0, and with them
        // the icons themselves, for whoever had switched them on
        if (which == ICONS) return false;
        Boolean known = ON[which];
        if (known != null) return known;
        Context context = ImbaTok.context();
        if (context == null) return which == PROFILE || which == INBOX;
        boolean value = which == PROFILE || which == INBOX;
        try {
            value = context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).getBoolean(KEYS[which], value);
        } catch (Throwable ignored) {
        }
        ON[which] = value;
        return value;
    }

    // ------------------------------------------------------------ the shapes

    private static final int DISC = 0, CARD = 1, PILL = 2;

    /** A disc, a card or a pill behind a view, in a colour of the theme. */
    private static final class Shape extends Drawable {
        final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        /** How far in from each edge of the view it is drawn; less than nothing is further out. */
        float left, top, right, bottom;
        /** The corner of a card, or the radius of a disc. */
        float radius;
        /** How wide a card is, measured from its right edge, when that is not the width of the view. */
        float wide;
        /** The corners at the foot of a card, when they are not those at its head. Less than nothing: the same. */
        float foot = -1f;
        private final android.graphics.Path edge = new android.graphics.Path();
        private final float[] corners = new float[8];
        /** What a disc is centred on, when that is not the view it is behind. */
        WeakReference<View> around;
        WeakReference<View> host;

        Shape(int kind) {
            this.kind = kind;
        }

        /** What it is for, which is what decides its colour. */
        int role = SHELL;

        /** Avoids nesting frosted GlassOptics inside another frosted GlassOptics (e.g. profile tab pill inside frosted holder). */
        boolean avoidNestedGlass;
        void tint(int colour) {
            if (paint.getColor() == colour) return;
            paint.setColor(colour);
            invalidateSelf();
        }

        /** Coloured for what it is and where it is, and kept on the list of what is coloured again. */
        boolean dressed;

        void dress(View view, int as) {
            role = as;
            dressed = true;
            synchronized (WORN) {
                WORN.put(view, new java.lang.ref.WeakReference<Shape>(this));
            }
            tint(colour(view, as));
        }

        /** The corners of a card in a group: large where the group ends, small where it goes on. */
        void ends(float head, float tail) {
            if (radius == head && foot == tail) return;
            radius = head;
            foot = tail;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect whole = getBounds();
            box.set(whole.left + left, whole.top + top, whole.right - right, whole.bottom - bottom);
            if (wide > 0f) box.left = box.right - wide;
            if (kind == DISC) {
                float x = box.centerX(), y = box.centerY();
                View centre = around == null ? null : around.get(), on = host == null ? null : host.get();
                if (centre != null && on != null && centre.getWidth() > 0) {
                    float offX = centre.getWidth() / 2f, offY = centre.getHeight() / 2f;
                    View step = centre;
                    for (int i = 0; i < 6 && step != null && step != on; i++) {
                        offX += step.getLeft();
                        offY += step.getTop();
                        Object parent = step.getParent();
                        step = parent instanceof View ? (View) parent : null;
                    }
                    if (step == on) {
                        x = offX;
                        y = offY;
                    }
                }
                RectF glassBox=new RectF(x-radius,y-radius,x+radius,y+radius);
                if(Design.draw(canvas,this,on!=null?on:Design.owner(this),glassBox,radius,radius,paint.getColor(),0))return;
                canvas.drawCircle(x, y, radius, paint);
            } else if (kind == CARD && foot >= 0f && foot != radius) {
                if(Design.draw(canvas,this,box,radius,foot,paint.getColor(),0))return;
                corners[0] = corners[1] = corners[2] = corners[3] = radius;
                corners[4] = corners[5] = corners[6] = corners[7] = foot;
                edge.rewind();
                edge.addRoundRect(box, corners, android.graphics.Path.Direction.CW);
                canvas.drawPath(edge, paint);
            } else {
                float round = kind == PILL
                        ? (Design.isMaterialYou() && role == CHOSEN ? Math.min(box.height() / 2f, 16f * (host != null && host.get() != null ? host.get().getResources().getDisplayMetrics().density : 3f)) : box.height() / 2f)
                        : radius;
                if(!avoidNestedGlass && Design.draw(canvas,this,box,round,round,paint.getColor(),0))return;
                canvas.drawRoundRect(box, round, round, paint);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final int OURS = 0x4D61724D, WAS = 0x4D61724E, ROUND = 0x4D61724F, FLAT = 0x4D617250, PUT = 0x4D617252;
    private static final Object NONE = new Object();

    /** Puts a shape behind a view, keeping what was there to put back. One a view, made once. */
    private static Shape wear(View view, int kind) {
        return wear(view, kind, false);
    }

    /**
     * The same, and with `under` what the view had stays on it, over the
     * shape: a ripple or a highlight TikTok gave a button goes on working.
     */
    private static Shape wear(View view, int kind, boolean under) {
        Object worn = view.getTag(OURS);
        Shape shape;
        if (worn instanceof Shape) {
            shape = (Shape) worn;
        } else {
            shape = new Shape(kind);
            Drawable before = view.getBackground();
            view.setTag(WAS, before == null ? NONE : before);
            view.setTag(OURS, shape);
            view.setTag(PUT, under && before != null
                    ? new android.graphics.drawable.LayerDrawable(new Drawable[] {shape, before}) : shape);
        }
        Object put = view.getTag(PUT);
        if (put instanceof Drawable && view.getBackground() != put) view.setBackground((Drawable) put);
        return shape;
    }

    /** Takes the mod's shape off a view and gives it back what it had. */
    private static void strip(View view) {
        Object worn = view.getTag(OURS);
        if (!(worn instanceof Shape)) return;
        Object before = view.getTag(WAS);
        if (view.getBackground() == view.getTag(PUT)) view.setBackground(before instanceof Drawable ? (Drawable) before : null);
        view.setTag(OURS, null);
        view.setTag(WAS, null);
        view.setTag(PUT, null);
        synchronized (WORN) {
            WORN.remove(view);
        }
    }

    // ------------------------------------------------------------ the colours

    private static final int SHELL = 0, CHOSEN = 1, OVER_VIDEO = 2, CHOSEN_OVER_VIDEO = 3;
    /**
     * Everything the mod has dressed, to be coloured again when what it lies on changes colour.
     *
     * The shape is held weakly. It is the view's own background, and a
     * background keeps its view as its callback: held strongly here, every
     * view ever dressed kept itself alive through this map, and with it its
     * parents, its screen and everything on it. The feed, the profile and the
     * inbox piled up that way until the heap was full and every frame waited
     * on the collector. The view keeps the shape alive as long as it is
     * worth keeping.
     */
    private static final java.util.WeakHashMap<View, java.lang.ref.WeakReference<Shape>> WORN =
            new java.util.WeakHashMap<View, java.lang.ref.WeakReference<Shape>>();

    /**
     * The colour of the page a view lies on: the nearest thing behind it that
     * is painted one solid colour.
     *
     * Read off the screen and not asked of the theme, because the theme's
     * answer is the answer for the screen on top at the moment it is asked --
     * and with the mod's own settings on top, or nothing, that was the dark
     * one, and a light page came back wearing dark cards. What is painted
     * behind a view is the page it will be seen on, whoever painted it.
     */
    static int behind(View view) {
        Object parent = view.getParent();
        for (int i = 0; i < 28 && parent instanceof View; i++) {
            Drawable back = ((View) parent).getBackground();
            if (back instanceof android.graphics.drawable.ColorDrawable) {
                int colour = ((android.graphics.drawable.ColorDrawable) back).getColor();
                if (android.graphics.Color.alpha(colour) == 255) return colour;
            }
            parent = ((View) parent).getParent();
        }
        if (Themes.isEnabled()) return Themes.backgroundInUse() | 0xFF000000;
        return Themes.isDark() ? 0xFF121212 : 0xFFFFFFFF;
    }

    /**
     * The colour painted under a view that floats over the screen: the
     * bottom bar, which is drawn over whichever page is showing and is no
     * part of it.
     *
     * Found the way the screen is drawn. Whatever was laid down before the
     * view, in its parent and that parent's parent and so on up, is under
     * it; of those, the one drawn last that is a solid colour where the
     * middle of the view is, is the colour it is seen against. Under a video
     * that is TikTok's black strip, on a profile the profile's own page.
     * Only so many views are looked at, and with nothing found the answer is
     * the page the view's own ancestors are painted with.
     */
    static int under(View view) {
        try {
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            int x = at[0] + view.getWidth() / 2, y = at[1] + view.getHeight() / 2;
            // how many views may be looked at, and how wide one has to be to count:
            // a page is as wide as the bar, a picture in a grid passing under it is not
            int[] left = {600, Math.round(view.getWidth() * 0.8f)};
            View child = view;
            Object parent = view.getParent();
            for (int level = 0; level < 28 && parent instanceof ViewGroup; level++) {
                ViewGroup group = (ViewGroup) parent;
                for (int i = group.indexOfChild(child) - 1; i >= 0; i--) {
                    int found = painted(group.getChildAt(i), x, y, 0, left, at);
                    if (found != 0) return found;
                }
                Drawable back = group.getBackground();
                if (back instanceof android.graphics.drawable.ColorDrawable) {
                    int colour = ((android.graphics.drawable.ColorDrawable) back).getColor();
                    if (android.graphics.Color.alpha(colour) == 255) return colour;
                }
                child = group;
                parent = group.getParent();
            }
        } catch (Throwable ignored) {
            // a screen being taken apart: the page will do
        }
        return behind(view);
    }

    /** The solid colour a view or the last-drawn thing inside it paints at a point on the screen, or nought. */
    private static int painted(View view, int x, int y, int depth, int[] left, int[] at) {
        if (view == null || depth > 24 || left[0]-- <= 0) return 0;
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() < 0.9f || view.getWidth() == 0) return 0;
        view.getLocationOnScreen(at);
        if (x < at[0] || y < at[1] || x >= at[0] + view.getWidth() || y >= at[1] + view.getHeight()) return 0;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                int found = painted(group.getChildAt(i), x, y, depth + 1, left, at);
                if (found != 0) return found;
            }
        }
        Drawable back = view.getBackground();
        if (view.getWidth() >= left[1] && back instanceof android.graphics.drawable.ColorDrawable) {
            int colour = ((android.graphics.drawable.ColorDrawable) back).getColor();
            if (android.graphics.Color.alpha(colour) == 255) return colour;
        }
        return 0;
    }

    /** What is written on a page of this colour: the theme's own, where that can be read on it. */
    static int ink(int ground) {
        boolean dark = NavBar.bright(ground) < 0.5f;
        int ink = dark ? 0xFFFFFFFF : 0xFF161823;
        if (Themes.isEnabled()) {
            int chosen = Themes.text() | 0xFF000000;
            if ((NavBar.bright(chosen) < 0.5f) != dark) ink = chosen;
        }
        return ink;
    }

    /** The colour of a shape behind a view, for what the shape is. */
    private static int colour(View view, int role) {
        if (role == OVER_VIDEO) return overVideo();
        if (role == CHOSEN_OVER_VIDEO) return chosenOverVideo();
        int ground = behind(view);
        // a surface one step up from the page: a card, a capsule, a disc
        int shell = NavBar.mix(ground, ink(ground), 0.07f);
        return role == CHOSEN ? NavBar.mix(shell, Accent.colour() | 0xFF000000, 0.30f) : shell;
    }

    /** Whether the page a view lies on is a dark one. */
    private static boolean onDark(View view) {
        return NavBar.bright(behind(view)) < 0.5f;
    }

    private static long coloured;

    /** Now and then, before a frame: a theme that has changed is noticed by what it has painted. */
    private static void recolour() {
        long now = SystemClock.uptimeMillis();
        if (now - coloured < 500L) return;
        coloured = now;
        ProfileMd3.refresh();
        InboxMd3.tick();
        View[] views;
        Shape[] shapes;
        synchronized (WORN) {
            views = WORN.keySet().toArray(new View[0]);
            shapes = new Shape[views.length];
            for (int i = 0; i < views.length; i++) {
                java.lang.ref.WeakReference<Shape> held = WORN.get(views[i]);
                shapes[i] = held == null ? null : held.get();
            }
        }
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            Shape shape = shapes[i];
            if (view == null || shape == null || !view.isAttachedToWindow()) continue;
            shape.tint(colour(view, shape.role));
        }
    }

    /** A disc over a video: dark whatever the theme, and mostly there. */
    private static int overVideo() {
        return (NavBar.mix(0xFF17161B, Accent.colour() | 0xFF000000, 0.10f) & 0x00FFFFFF) | 0x99000000;
    }

    /** The chosen one of a group that lies over a video. */
    private static int chosenOverVideo() {
        return (NavBar.mix(0xFF17161B, Accent.colour() | 0xFF000000, 0.45f) & 0x00FFFFFF) | 0xE6000000;
    }

    // ---------------------------------------------------- the feed's buttons

    /** Keep the optional icon set, without stripping RailStyle containers. */
    static void rail(View slot, int which) {
        try {
            if (slot == null) return;
            forgetIcons(slot, 0);
            icons(slot, which);
            if ("none".equals(RailStyle.shape())) strip(slot);
        } catch (Throwable error) {
            Diary.detail("md3: rail: " + error);
        }
    }

    // ------------------------------------------------- the feed's icons

    // In a square of twenty-four. The heart and the arrow are Google's Material Icons,
    // the rounded set, which is filled and as heavy as TikTok's own; the bubble and the
    // bookmark are drawn to go with them, rounder than Google's, which are nearly square.
    private static final String LIKE = "M13.35 20.13c-.76.69-1.93.69-2.69-.01l-.11-.1C5.3 15.27 1.87 12.16 2 8.28"
            + "c.06-1.7.93-3.33 2.34-4.29 2.64-1.8 5.9-.96 7.66 1.1 1.76-2.06 5.02-2.91 7.66-1.1 1.41.96 2.28 2.59 2.34 4.29"
            + ".14 3.88-3.3 6.99-8.55 11.76l-.1.09z";
    private static final String COMMENT = "M12 3C6.48 3 2 6.8 2 11.5c0 2.6 1.38 4.93 3.55 6.5-.2 1.2-.83 2.4-1.75 3.3"
            + "-.3.3-.08.8.34.76 2.1-.2 3.9-1 5.2-2.03.85.18 1.74.27 2.66.27 5.52 0 10-3.8 10-8.5S17.52 3 12 3z"
            + "M7.4 10.1c.77 0 1.4.63 1.4 1.4s-.63 1.4-1.4 1.4S6 12.27 6 11.5s.63-1.4 1.4-1.4z"
            + "M12 10.1c.77 0 1.4.63 1.4 1.4s-.63 1.4-1.4 1.4-1.4-.63-1.4-1.4.63-1.4 1.4-1.4z"
            + "M16.6 10.1c.77 0 1.4.63 1.4 1.4s-.63 1.4-1.4 1.4-1.4-.63-1.4-1.4.63-1.4 1.4-1.4z";
    private static final String SAVE = "M7.5 3h9q2.5 0 2.5 2.5v14.1q0 1.4-1.3.85L12 18.2l-5.7 2.25Q5 21 5 19.6V5.5Q5 3 7.5 3z";
    private static final String SHARE = "M10 9V7.41c0-.89-1.08-1.34-1.71-.71L3.7 11.29c-.39.39-.39 1.02 0 1.41l4.59 4.59"
            + "c.63.63 1.71.19 1.71-.7V14.9c5 0 8.5 1.6 11 5.1-1-5-4-10-11-11z";
    private static final String[] GLYPHS = {LIKE, COMMENT, SAVE, SHARE};
    private static final android.graphics.Path[] DRAWN = new android.graphics.Path[GLYPHS.length];

    private static android.graphics.Path glyph(int which) {
        android.graphics.Path known = DRAWN[which];
        if (known != null) return known;
        final android.graphics.Path path = new android.graphics.Path();
        // the dots of the bubble are holes in it
        path.setFillType(android.graphics.Path.FillType.EVEN_ODD);
        NavPlan.trace(GLYPHS[which], new NavPlan.Pen() {
            @Override public void move(float x, float y) { path.moveTo(x, y); }
            @Override public void line(float x, float y) { path.lineTo(x, y); }
            @Override public void curve(float x1, float y1, float x2, float y2, float x, float y) {
                path.cubicTo(x1, y1, x2, y2, x, y);
            }
            @Override public void close() { path.close(); }
        });
        DRAWN[which] = path;
        return path;
    }

    /**
     * One of those icons as a picture TikTok's own icon can hold in place of
     * its own. TikTok colours what it holds by handing it a filter and an
     * alpha, so this takes both and is white until told otherwise: a liked
     * heart comes out red the way TikTok's does.
     */
    private static final class Glyph extends Drawable {
        final int which;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Glyph(int which) {
            this.which = which;
            paint.setColor(0xFFFFFFFF);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect box = getBounds();
            if (box.isEmpty()) return;
            int saved = canvas.save();
            // Google leaves more room round an icon than TikTok does
            float grown = 1.14f, side = Math.min(box.width(), box.height()) * grown;
            canvas.translate(box.exactCenterX() - side / 2f, box.exactCenterY() - side / 2f);
            // the share arrow is Google's reply arrow, turned to point the other way
            if (which == 3) canvas.scale(-1f, 1f, side / 2f, 0f);
            canvas.scale(side / 24f, side / 24f);
            canvas.drawPath(glyph(which), paint);
            canvas.restoreToCount(saved);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public void setTint(int colour) { paint.setColor(colour); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final String TUX_ICON = "com.bytedance.tux.drawable.TuxIconDrawable";
    private static java.lang.reflect.Field tuxPicture;
    private static boolean tuxAsked;
    /** What each of TikTok's icons held before it was given one of these, to give back. */
    private static final java.util.WeakHashMap<Drawable, Drawable> HELD = new java.util.WeakHashMap<Drawable, Drawable>();
    private static final int PICTURE = 0x4D617254;

    /**
     * The icon of one of the buttons beside a video, made Google's. TikTok's
     * icon is a holder with the picture inside it, and it is the picture that
     * is changed: the holder goes on sizing it, colouring it and animating it
     * as before. Looked at again before every frame, because a tap on the
     * heart swaps the holder for another.
     */
    private static void icon(View view, int which, int depth) {
        if (view == null || depth > 5 || which < 0 || which >= GLYPHS.length) return;
        if (view instanceof android.widget.ImageView) {
            android.widget.ImageView image = (android.widget.ImageView) view;
            Drawable shown = image.getDrawable();
            if (shown == null || shown == view.getTag(PICTURE)) return;
            view.setTag(PICTURE, shown);
            if (!shown.getClass().getName().equals(TUX_ICON)) return;
            try {
                if (!tuxAsked) {
                    tuxAsked = true;
                    java.lang.reflect.Field first = null;
                    for (java.lang.reflect.Field field : shown.getClass().getDeclaredFields()) {
                        if (field.getType() != Drawable.class || java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                        if (first == null || field.getName().compareTo(first.getName()) < 0) first = field;
                    }
                    if (first != null) first.setAccessible(true);
                    tuxPicture = first;
                }
                if (tuxPicture == null) return;
                Object inside = tuxPicture.get(shown);
                boolean on = on(ICONS);
                if (on && inside instanceof Drawable && !(inside instanceof Glyph)) {
                    synchronized (HELD) {
                        HELD.put(shown, (Drawable) inside);
                    }
                    Glyph ours = new Glyph(which);
                    ours.setBounds(((Drawable) inside).getBounds());
                    tuxPicture.set(shown, ours);
                    shown.invalidateSelf();
                } else if (!on && inside instanceof Glyph) {
                    Drawable before;
                    synchronized (HELD) {
                        before = HELD.remove(shown);
                    }
                    if (before != null) {
                        tuxPicture.set(shown, before);
                        shown.invalidateSelf();
                    }
                }
            } catch (Throwable error) {
                Diary.detail("md3: icon: " + error);
                tuxPicture = null;
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) icon(group.getChildAt(i), which, depth + 1);
        }
    }

    /** The icons of one button looked at again: which button it is, is what the mod was told when handed it. */
    static void icons(View slot, int which) {
        try {
            if (slot != null && slot.getVisibility() == View.VISIBLE) icon(slot, which, 0);
        } catch (Throwable ignored) {
            // a button taken apart in the middle of a frame is looked at again on the next
        }
    }

    /** The switch was turned: every icon is looked at afresh, whatever it was the last time. */
    private static void forgetIcons(View view, int depth) {
        if (view == null || depth > 5) return;
        view.setTag(PICTURE, null);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) forgetIcons(group.getChildAt(i), depth + 1);
        }
    }

    // ------------------------------------------------------- finding things

    private static final String NAV_BAR = "com.bytedance.tux.navigation.TuxNavBar";
    private static final String ICON = "com.bytedance.tux.icon.TuxIconView";
    private static final String ROW = "com.ss.android.ugc.aweme.notice.api.view.MultiSelectConstraintLayout";
    private static final String CELL = "com.ss.android.ugc.aweme.base.widget.FixedRatioFrameLayout";
    private static final String PAGER = "com.ss.android.ugc.aweme.common.widget.VerticalViewPager";
    private static final int K_OTHER = 0, K_NAV = 1, K_ICON = 2, K_ROW = 3, K_CELL = 4, K_PAGER = 5;
    private static final IdentityHashMap<Class<?>, Integer> KINDS = new IdentityHashMap<Class<?>, Integer>();

    private static int kind(View view) {
        Class<?> type = view.getClass();
        Integer known = KINDS.get(type);
        if (known != null) return known;
        String name = type.getName();
        int kind = name.equals(NAV_BAR) ? K_NAV : name.equals(ICON) ? K_ICON : name.equals(ROW) ? K_ROW
                : name.equals(CELL) ? K_CELL : name.equals(PAGER) ? K_PAGER : K_OTHER;
        KINDS.put(type, kind);
        return kind;
    }

    /** What TikTok 47.2 calls the views that have no class of their own to be known by. */
    private static int feedLeft, feedSearch, feedTop, profileRoot, profileTabs, statNumber, profileHead, profileAvatar,
            profileColumn, profileEdit, profileHandle, profileCollege, inboxList, chatRoot;
    private static boolean named;

    private static void names(Context context) {
        if (named) return;
        named = true;
        try {
            android.content.res.Resources resources = context.getResources();
            String pack = context.getPackageName();
            feedLeft = resources.getIdentifier("k_2", "id", pack);
            feedSearch = resources.getIdentifier("k_5", "id", pack);
            feedTop = resources.getIdentifier("uvh", "id", pack);
            profileRoot = resources.getIdentifier("t7i", "id", pack);
            profileTabs = resources.getIdentifier("z2h", "id", pack);
            statNumber = resources.getIdentifier("t7t", "id", pack);
            profileHead = resources.getIdentifier("t58", "id", pack);
            profileAvatar = resources.getIdentifier("t45", "id", pack);
            profileColumn = resources.getIdentifier("t7l", "id", pack);
            profileEdit = resources.getIdentifier("ptp", "id", pack);
            profileHandle = resources.getIdentifier("t3h", "id", pack);
            profileCollege = resources.getIdentifier("t3i", "id", pack);
            inboxList = resources.getIdentifier("l78", "id", pack);
            chatRoot = resources.getIdentifier("dy_", "id", pack);
            Diary.detail("md3: names " + (feedLeft != 0 ? 1 : 0) + (feedSearch != 0 ? 1 : 0) + (profileRoot != 0 ? 1 : 0)
                    + (profileTabs != 0 ? 1 : 0) + (statNumber != 0 ? 1 : 0));
        } catch (Throwable error) {
            Diary.detail("md3: names: " + error);
        }
    }

    // ---------------------------------------------------------- one screen

    private static final int WATCHED = 0x4D617251;
    private static final long QUIET = 350L;

    private static final class Screen implements ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnPreDrawListener {
        final WeakReference<View> root;
        long looked;
        boolean owed;
        /** Lists whose rows come and go without the screen being laid out. */
        WeakReference<ViewGroup> rows = new WeakReference<ViewGroup>(null), cells = new WeakReference<ViewGroup>(null);
        WeakReference<ViewGroup> tabs = new WeakReference<ViewGroup>(null), feedTabs = new WeakReference<ViewGroup>(null);
        int rowsSeen, cellsSeen, tabChosen = -2, feedChosen = -2;
        final Runnable later = () -> {
            owed = false;
            look();
        };

        Screen(View root) {
            this.root = new WeakReference<View>(root);
        }

        @Override
        public void onGlobalLayout() {
            View view = root.get();
            if (view == null) return;
            long now = SystemClock.uptimeMillis();
            if (now - looked < QUIET) {
                if (!owed) {
                    owed = true;
                    view.postDelayed(later, QUIET - (now - looked) + 20);
                }
                return;
            }
            look();
        }

        void look() {
            View view = root.get();
            if (view == null || !view.isAttachedToWindow()) return;
            looked = SystemClock.uptimeMillis();
            try {
                names(view.getContext());
                visit(view, 0, false);
                FeedRail.restyle();
            } catch (Throwable error) {
                Diary.detail("md3: " + error);
            }
        }

        @Override
        public boolean onPreDraw() {
            try {
                InboxMd3.frame();
                FeedRail.icons();
                recolour();
                // Every row there is, every frame: which of them begins a group
                // and which ends one changes as the list is scrolled, and there
                // are a dozen of them.
                ViewGroup list = rows.get();
                if (list != null && list.isAttachedToWindow()) {
                    int many = list.getChildCount();
                    for (int i = 0; i < many; i++) {
                        View child = list.getChildAt(i);
                        if (kind(child) != K_ROW) {
                            row(child, 0, true, true);
                            continue;
                        }
                        if (!shown(child)) continue;
                        // a row a chat folder has taken down to nothing is no neighbour: the run is of the rows that show
                        int above = i - 1, below = i + 1;
                        while (above >= 0 && !shown(list.getChildAt(above))) above--;
                        while (below < many && !shown(list.getChildAt(below))) below++;
                        boolean head = above < 0 ? i > 0 || !list.canScrollVertically(-1) : kind(list.getChildAt(above)) != K_ROW;
                        boolean tail = below >= many ? below > i + 1 || !list.canScrollVertically(1) : kind(list.getChildAt(below)) != K_ROW;
                        row(child, 0, head, tail);
                    }
                }
                ViewGroup grid = cells.get();
                if (grid != null && grid.isAttachedToWindow() && grid.getChildCount() > 0) {
                    if (grid.getChildCount() != cellsSeen) {
                        cellsSeen = grid.getChildCount();
                        for (int i = 0; i < grid.getChildCount(); i++) cell(grid.getChildAt(i));
                    }
                    for (int i = 0; i < 3 && i < grid.getChildCount(); i++) {
                        cell(grid.getChildAt(i));
                        cell(grid.getChildAt(grid.getChildCount() - 1 - i));
                    }
                }
                ViewGroup strip = tabs.get();
                if (strip != null && strip.isAttachedToWindow()) {
                    int chosen = chosenIn(strip);
                    if (chosen != tabChosen) {
                        tabChosen = chosen;
                        pills(strip, on(PROFILE), 3f, 3f, CHOSEN);
                    }
                }
                strip = feedTabs.get();
                if (strip != null && strip.isAttachedToWindow()) {
                    boolean topGlass = on(FEED) || Design.glass() || Design.fluent();
                    int chosen = chosenIn(strip);
                    if (chosen != feedChosen) {
                        feedChosen = chosen;
                        springFeedPill(strip, topGlass, chosen);
                    }
                    // TikTok gives the line its colour back when the feed under it changes
                    underline(strip, !topGlass);
                }
            } catch (Throwable ignored) {
                // a list taken apart in the middle of a frame is looked at again on the next
            }
            return true;
        }

        private void visit(View view, int depth, boolean inProfile) {
            if (view == null || depth > 45 || view.getVisibility() != View.VISIBLE) return;
            int id = view.getId();
            if (id != View.NO_ID && id != 0) {
                if (id == chatRoot && view instanceof ViewGroup) {
                    return;
                }
                if (id == feedLeft || id == feedSearch) {
                    disc(view, on(FEED), OVER_VIDEO, 19f);
                    return;
                }
                if (id == feedTop && view instanceof ViewGroup) feedTop((ViewGroup) view);
                if (id == profileRoot) inProfile = true;
                if (id == profileTabs && view instanceof ViewGroup) {
                    tabStrip((ViewGroup) view);
                    return;
                }
                if (id == statNumber) {
                    stats(view);
                    return;
                }
                if (id == profileHead && view instanceof ViewGroup) head((ViewGroup) view);
                if (id == profileColumn && view instanceof ViewGroup) ProfileMd3.column((ViewGroup) view, on(PROFILE), profileHead,
                        profileEdit, profileHandle, profileCollege, profileTabs);
                if (id == inboxList && view instanceof ViewGroup) InboxMd3.list((ViewGroup) view, on(INBOX));
            }
            if (BurnEye.eye(view)) {
                disc(view, on(FEED), OVER_VIDEO, 19f);
                return;
            }
            int kind = kind(view);
            if (kind == K_PAGER) {
                hookVerticalPager(view);
                return;  // a video and everything on it: the buttons beside it come another way
            }
            if (kind == K_ROW) {
                Object parent = view.getParent();
                if (parent instanceof ViewGroup) {
                    ViewGroup list = (ViewGroup) parent;
                    // the first row is wrapped in a header; the list is what holds the plain ones
                    if (list.getChildCount() > 2 || rows.get() == null) {
                        if (rows.get() != list) rowsSeen = -1;
                        rows = new WeakReference<ViewGroup>(list);
                    }
                }
                row(view, 0, true, true);
                return;
            }
            if (kind == K_CELL) {
                if (!inProfile) return;
                Object parent = view.getParent();
                if (parent instanceof ViewGroup && cells.get() != parent) {
                    cells = new WeakReference<ViewGroup>((ViewGroup) parent);
                    cellsSeen = -1;
                }
                cell(view);
                return;
            }
            if (kind == K_NAV) {
                // Over a profile's picture the buttons are white, and a disc the
                // colour of a light page would hide them; there they go without.
                icons(view, 0, inProfile ? on(PROFILE) && onDark(view) : on(INBOX));
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) visit(group.getChildAt(i), depth + 1, inProfile);
            }
        }

        /**
         * The words across the top of the feed: a capsule behind them, a pill
         * on the one that is chosen, and no line under it.
         */
        private void feedTop(ViewGroup row) {
            ViewGroup window = null;
            for (int i = 0; i < row.getChildCount() && window == null; i++) {
                View child = row.getChildAt(i);
                if (child instanceof ViewGroup && kind(child) != K_ICON && child.getVisibility() == View.VISIBLE) {
                    window = (ViewGroup) child;
                }
            }
            // the window, what scrolls in it, and the strip the words are on
            View inner = window == null || window.getChildCount() == 0 ? null : window.getChildAt(0);
            View words = inner instanceof ViewGroup && ((ViewGroup) inner).getChildCount() > 0
                    ? ((ViewGroup) inner).getChildAt(0) : null;
            if (!(words instanceof ViewGroup) || ((ViewGroup) words).getChildCount() < 2) return;
            ViewGroup strip = (ViewGroup) words;
            boolean topGlass = on(FEED) || Design.glass() || Design.fluent();
            for (int i = 0; i < strip.getChildCount(); i++) {
                View tab = strip.getChildAt(i);
                Md3.strip(tab);
            }
            if (!topGlass) {
                Md3.strip(window);
                Md3.strip(strip);
                underline(strip, true);
                feedTabs = new WeakReference<ViewGroup>(null);
                return;
            }
            if (Design.frosted()) {
                Md3.strip(window);
            } else {
                float unit = row.getResources().getDisplayMetrics().density;
                Shape capsule = wear(window, PILL);
                capsule.top = capsule.bottom = 9f * unit;
                capsule.dress(window, OVER_VIDEO);
            }
            fitFeedTabs(row, window, inner, strip);
            underline(strip, false);
            applyTabTextContrast(strip, isTabTextDark(strip));
            if (feedTabs.get() != strip) {
                feedTabs = new WeakReference<ViewGroup>(strip);
                feedChosen = -2;
            }
            springFeedPill(strip, true, chosenIn(strip));
        }

        private void fitFeedTabs(ViewGroup row, ViewGroup window, View inner, ViewGroup strip) {
            if (window == null || strip == null) return;
            window.setClipChildren(true);
            window.setClipToPadding(true);
            if (inner instanceof ViewGroup) {
                ((ViewGroup) inner).setClipChildren(true);
                ((ViewGroup) inner).setClipToPadding(true);
            }
            float d = strip.getResources().getDisplayMetrics().density;
            int stripPad = Math.round(4f * d);
            if (strip.getPaddingLeft() < stripPad || strip.getPaddingRight() < stripPad) {
                strip.setPadding(Math.max(strip.getPaddingLeft(), stripPad), strip.getPaddingTop(),
                        Math.max(strip.getPaddingRight(), stripPad), strip.getPaddingBottom());
            }
            strip.setClipChildren(false);
            strip.setClipToPadding(false);

            int minSidePad = Math.round(5f * d);
            int[] rowLoc = new int[2], winLoc = new int[2], loc = new int[2];
            row.getLocationInWindow(rowLoc);
            window.getLocationInWindow(winLoc);
            int minLeft = rowLoc[0] + Math.round(48f * d);
            int maxRight = rowLoc[0] + row.getWidth() - Math.round(48f * d);
            View leftIcon = feedLeft != 0 ? row.findViewById(feedLeft) : null;
            View searchIcon = feedSearch != 0 ? row.findViewById(feedSearch) : null;
            if (leftIcon != null && leftIcon.getVisibility() == View.VISIBLE && leftIcon.getWidth() > 0) {
                leftIcon.getLocationInWindow(loc);
                minLeft = Math.max(minLeft, loc[0] + leftIcon.getWidth() + Math.round(6f * d));
            }
            if (searchIcon != null && searchIcon.getVisibility() == View.VISIBLE && searchIcon.getWidth() > 0) {
                searchIcon.getLocationInWindow(loc);
                maxRight = Math.min(maxRight, loc[0] - Math.round(6f * d));
            }
            int avail = Math.max(0, maxRight - minLeft);
            if (avail <= 0) avail = window.getWidth();
            int totalW = measureStripWidth(strip);
            if (avail > 0) {
                if (window.getWidth() > 0) {
                    int extraL = Math.max(0, minLeft - winLoc[0]);
                    int extraR = Math.max(0, (winLoc[0] + window.getWidth()) - maxRight);
                    if (window.getPaddingLeft() != extraL || window.getPaddingRight() != extraR) {
                        window.setPadding(extraL, window.getPaddingTop(), extraR, window.getPaddingBottom());
                    }
                }
                if (inner != null && (inner.getPaddingLeft() > 0 || inner.getPaddingRight() > 0)) {
                    inner.setPadding(0, inner.getPaddingTop(), 0, inner.getPaddingBottom());
                }
                int count = strip.getChildCount();
                float targetSp = 15f;
                while (totalW > avail && (canShrinkPad(strip, minSidePad) || targetSp > 11.5f)) {
                    boolean shrankPad = false;
                    if (canShrinkPad(strip, minSidePad)) {
                        for (int i = 0; i < count; i++) {
                            View tab = strip.getChildAt(i);
                            if (tab.getVisibility() != View.VISIBLE) continue;
                            int pl = Math.max(minSidePad, tab.getPaddingLeft() - Math.round(2f * d));
                            int pr = Math.max(minSidePad, tab.getPaddingRight() - Math.round(2f * d));
                            if (pl != tab.getPaddingLeft() || pr != tab.getPaddingRight()) {
                                tab.setPadding(pl, tab.getPaddingTop(), pr, tab.getPaddingBottom());
                                shrankPad = true;
                            }
                        }
                    }
                    if (!shrankPad && targetSp > 11.5f) {
                        targetSp = Math.max(11.5f, targetSp - 0.5f);
                        for (int i = 0; i < count; i++) shrinkTabText(strip.getChildAt(i), targetSp);
                    }
                    totalW = measureStripWidth(strip);
                }
            }
            if (inner != null && avail > 0) {
                if (totalW <= avail) {
                    if (inner.getScrollX() != 0) inner.scrollTo(0, 0);
                } else {
                    int sel = chosenIn(strip);
                    if (sel >= 0 && sel < strip.getChildCount()) {
                        View chosen = strip.getChildAt(sel);
                        if (chosen.getWidth() > 0) {
                            int pad = Math.round(8f * d);
                            int maxScroll = Math.max(0, strip.getWidth() - avail);
                            int cur = inner.getScrollX();
                            int wanted = cur;
                            if (chosen.getLeft() - pad < cur) wanted = Math.max(0, chosen.getLeft() - pad);
                            else if (chosen.getRight() + pad > cur + avail) wanted = Math.min(maxScroll, chosen.getRight() + pad - avail);
                            if (wanted != cur) inner.scrollTo(wanted, 0);
                        }
                    }
                }
            }
        }

        private static int measureStripWidth(ViewGroup strip) {
            int total = strip.getPaddingLeft() + strip.getPaddingRight();
            for (int i = 0; i < strip.getChildCount(); i++) {
                View tab = strip.getChildAt(i);
                if (tab.getVisibility() != View.VISIBLE) continue;
                tab.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                total += tab.getMeasuredWidth();
                ViewGroup.LayoutParams lp = tab.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    total += mlp.leftMargin + mlp.rightMargin;
                }
            }
            return total;
        }

        private static boolean canShrinkPad(ViewGroup strip, int minSidePad) {
            for (int i = 0; i < strip.getChildCount(); i++) {
                View tab = strip.getChildAt(i);
                if (tab.getVisibility() != View.VISIBLE) continue;
                if (tab.getPaddingLeft() > minSidePad || tab.getPaddingRight() > minSidePad) return true;
            }
            return false;
        }

        private void shrinkTabText(View view, float maxSp) {
            if (view instanceof android.widget.TextView) {
                android.widget.TextView tv = (android.widget.TextView) view;
                float curSp = tv.getTextSize() / Math.max(1f, tv.getResources().getDisplayMetrics().scaledDensity);
                if (curSp > maxSp) tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, maxSp);
                tv.setSingleLine(true);
                tv.setEllipsize(null);
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) view;
                for (int i = 0; i < g.getChildCount(); i++) shrinkTabText(g.getChildAt(i), maxSp);
            }
        }

        /** The strip of tabs under a profile: a capsule, a pill on the chosen tab, and no line under it. */
        private void tabStrip(ViewGroup holder) {
            ViewGroup strip = holder.getChildCount() == 1 && holder.getChildAt(0) instanceof ViewGroup
                    ? (ViewGroup) holder.getChildAt(0) : null;
            if (strip == null) return;
            if (!on(PROFILE)) {
                Md3.strip(holder);
                for (int i = 0; i < strip.getChildCount(); i++) Md3.strip(strip.getChildAt(i));
                tabs = new WeakReference<ViewGroup>(null);
                return;
            }
            wear(holder, PILL).dress(holder, SHELL);
            if (strip.getTag(FLAT) == null) {
                strip.setTag(FLAT, Boolean.TRUE);
                try {
                    strip.getClass().getMethod("setSelectedIndicatorHeight", int.class).invoke(strip, 0);
                } catch (Throwable error) {
                    Diary.detail("md3: the line under the tabs stays: " + error);
                }
                // and the hairline TikTok draws under the whole strip
                Object parent = holder.getParent();
                if (parent instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) parent;
                    int at = group.indexOfChild(holder);
                    View next = at >= 0 && at + 1 < group.getChildCount() ? group.getChildAt(at + 1) : null;
                    if (next != null && !(next instanceof ViewGroup) && next.getHeight() > 0
                            && next.getHeight() <= 3 * next.getResources().getDisplayMetrics().density) {
                        next.setAlpha(0f);
                    }
                }
            }
            tabs = new WeakReference<ViewGroup>(strip);
            tabChosen = -2;
        }
    }

    private static int chosenIn(ViewGroup strip) {
        for (int i = 0; i < strip.getChildCount(); i++) if (strip.getChildAt(i).isSelected()) return i;
        return -1;
    }

    /** A pill on the tab that is chosen, and nothing on the others. */
    private static void pills(ViewGroup strip, boolean on, float sides, float ends, int role) {
        float unit = strip.getResources().getDisplayMetrics().density;
        boolean insideFrostedHolder = Design.frosted() && strip.getParent() instanceof View
                && ((View) strip.getParent()).getTag(OURS) != null;
        for (int i = 0; i < strip.getChildCount(); i++) {
            View tab = strip.getChildAt(i);
            if (tab.isSelected() && on) {
                Shape pill = wear(tab, PILL, true);
                pill.host = new WeakReference<View>(tab);
                pill.avoidNestedGlass = insideFrostedHolder;
                pill.left = pill.right = sides * unit;
                pill.top = pill.bottom = ends * unit;
                pill.dress(tab, role);
                if (insideFrostedHolder) {
                    int accent = Accent.colour();
                    int base = Themes.isDark() ? 0x38FFFFFF : 0x24000000;
                    pill.tint(NavBar.mix(base, (accent & 0x00FFFFFF) | 0x66000000, 0.45f));
                }
            } else {
                strip(tab);
            }
        }
    }

    private static final int SPRING_PAGER_TAG = 0x4D617269;
    private static final int TAB_DRAG_TAG = 0x4D61726B;
    private static final java.util.WeakHashMap<Class<?>, java.lang.reflect.Method> PAGER_LISTENER_METHOD =
            new java.util.WeakHashMap<Class<?>, java.lang.reflect.Method>();

    private static android.widget.TextView firstTabTextView(View view) {
        if (view instanceof android.widget.TextView) return (android.widget.TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.TextView tv = firstTabTextView(g.getChildAt(i));
                if (tv != null) return tv;
            }
        }
        return null;
    }

    private static boolean isTabTextDark(ViewGroup strip) {
        if (strip == null) return !Themes.isDark();
        int chosen = chosenIn(strip);
        View target = chosen >= 0 && chosen < strip.getChildCount() ? strip.getChildAt(chosen)
                : (strip.getChildCount() > 0 ? strip.getChildAt(0) : null);
        android.widget.TextView tv = firstTabTextView(target);
        if (tv != null) {
            int c = tv.getCurrentTextColor();
            float lum = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f;
            return lum < 0.45f;
        }
        return !Themes.isDark();
    }

    /** Ensure top feed tab labels remain crisp & high contrast over video (no muddy shadow on light screen). */
    private static void applyTabTextContrast(View view, boolean darkText) {
        if (view instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) view;
            if (darkText) {
                tv.setShadowLayer(0f, 0f, 0f, 0);
            } else {
                float d = tv.getResources().getDisplayMetrics().density;
                tv.setShadowLayer(2.2f * d, 0f, 0.7f * d, 0x7A000000);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) applyTabTextContrast(g.getChildAt(i), darkText);
        }
    }

    /** Liquid Glass spring-physics morphing pill for the top feed tabs ("Сообщество / Подписки / Рекомендации"). */
    private static void springFeedPill(ViewGroup strip, boolean on, int chosen) {
        if (!on) {
            strip(strip);
            return;
        }
        strip.setWillNotDraw(false);
        Drawable bg = strip.getBackground();
        SpringTabPill pill = bg instanceof SpringTabPill ? (SpringTabPill) bg : null;
        if (pill == null) {
            pill = new SpringTabPill(strip);
            strip.setBackground(pill);
            final SpringTabPill boundPill = pill;
            strip.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int sel = chosenIn(strip);
                if (sel >= 0 && !boundPill.isDragging()) boundPill.moveTo(sel);
            });
        }
        attachFeedPager(strip, pill);
        attachTabDrag(strip, pill);
        if (chosen >= 0 && !pill.isDragging()) pill.moveTo(chosen);
    }

    private static void attachTabDrag(final ViewGroup strip, final SpringTabPill pill) {
        if (strip == null || pill == null) return;
        final int slop = android.view.ViewConfiguration.get(strip.getContext()).getScaledTouchSlop();
        for (int i = 0; i < strip.getChildCount(); i++) {
            final View tab = strip.getChildAt(i);
            if (Boolean.TRUE.equals(tab.getTag(TAB_DRAG_TAG))) continue;
            tab.setTag(TAB_DRAG_TAG, Boolean.TRUE);
            final float[] state = new float[3]; // 0:downX, 1:dragX, 2:moved(0/1)
            final boolean[] active = new boolean[1];
            tab.setOnTouchListener((v, ev) -> {
                int[] loc = new int[2];
                strip.getLocationInWindow(loc);
                float x = ev.getRawX() - loc[0];
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        if (!tab.isSelected()) { active[0] = false; return false; }
                        active[0] = true;
                        state[0] = state[1] = x;
                        state[2] = 0f;
                        if (strip.getParent() != null) strip.getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!active[0]) return false;
                        if (Math.abs(x - state[0]) > slop) state[2] = 1f;
                        state[1] = Math.max(0f, Math.min(strip.getWidth(), x));
                        if (state[2] > 0.5f) pill.onDrag(state[1]);
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        if (!active[0]) return false;
                        active[0] = false;
                        if (state[2] < 0.5f) {
                            pill.endDrag(-1);
                            tab.performClick();
                            return true;
                        }
                        int targetIdx = closestTab(strip, state[1]);
                        pill.endDrag(targetIdx);
                        if (targetIdx >= 0 && targetIdx < strip.getChildCount()) {
                            View target = strip.getChildAt(targetIdx);
                            if (target != tab) target.performClick();
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (!active[0]) return false;
                        active[0] = false;
                        pill.endDrag(-1);
                        return true;
                }
                return active[0];
            });
        }
    }

    private static int closestTab(ViewGroup strip, float x) {
        int best = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() <= 0) continue;
            float cx = (child.getLeft() + child.getRight()) * 0.5f;
            float dist = Math.abs(cx - x);
            if (dist < bestDist) {
                bestDist = dist;
                best = i;
            }
        }
        return best;
    }

    private static final int VERTICAL_PAGER_TAG = 0x4D61726A;

    private static void hookVerticalPager(View pager) {
        if (pager == null || Boolean.TRUE.equals(pager.getTag(VERTICAL_PAGER_TAG))) return;
        pager.setTag(VERTICAL_PAGER_TAG, Boolean.TRUE);
        try {
            Class<?> type = pager.getClass();
            java.lang.reflect.Method addMethod = findPagerListenerMethod(type);
            if (addMethod == null) return;
            Class<?> listenerIface = addMethod.getParameterTypes()[0];
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(
                    listenerIface.getClassLoader(),
                    new Class<?>[]{listenerIface},
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object obj, java.lang.reflect.Method method, Object[] args) {
                            if ("onPageSelected".equals(method.getName())) Heart.onPageSelected();
                            return null;
                        }
                    });
            addMethod.invoke(pager, proxy);
        } catch (Throwable ignored) {}
    }

    private static java.lang.reflect.Method findPagerListenerMethod(Class<?> type) {
        java.lang.reflect.Method addMethod;
        synchronized (PAGER_LISTENER_METHOD) {
            addMethod = PAGER_LISTENER_METHOD.get(type);
            if (addMethod == null && !PAGER_LISTENER_METHOD.containsKey(type)) {
                for (java.lang.reflect.Method m : type.getMethods()) {
                    String n = m.getName();
                    if (("addOnPageChangeListener".equals(n) || "setOnPageChangeListener".equals(n))
                            && m.getParameterTypes().length == 1
                            && m.getParameterTypes()[0].isInterface()) {
                        addMethod = m;
                        break;
                    }
                }
                PAGER_LISTENER_METHOD.put(type, addMethod);
            }
        }
        return addMethod;
    }

    /** Locate the horizontal ViewPager paired with `strip` and mirror live scroll offsets onto `pill`. */
    private static void attachFeedPager(ViewGroup strip, final SpringTabPill pill) {
        try {
            Object existing = strip.getTag(SPRING_PAGER_TAG);
            if (existing instanceof WeakReference) {
                Object ref = ((WeakReference<?>) existing).get();
                if (ref instanceof View && ((View) ref).isAttachedToWindow()) return;
            }
            View pager = findHorizontalPager(strip);
            if (pager == null) return;
            java.lang.reflect.Method addMethod = findPagerListenerMethod(pager.getClass());
            if (addMethod == null) return;
            Class<?> listenerIface = addMethod.getParameterTypes()[0];
            final WeakReference<SpringTabPill> pillRef = new WeakReference<SpringTabPill>(pill);
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(
                    listenerIface.getClassLoader(),
                    new Class<?>[]{listenerIface},
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object obj, java.lang.reflect.Method method, Object[] args) {
                            SpringTabPill p = pillRef.get();
                            if (p == null) return null;
                            String name = method.getName();
                            if ("onPageScrolled".equals(name) && args != null && args.length >= 2) {
                                int pos = ((Number) args[0]).intValue();
                                float offset = ((Number) args[1]).floatValue();
                                p.onScrolled(pos, offset);
                            } else if ("onPageSelected".equals(name) && args != null && args.length >= 1) {
                                int pos = ((Number) args[0]).intValue();
                                p.moveTo(pos);
                            }
                            return null;
                        }
                    });
            addMethod.invoke(pager, proxy);
            strip.setTag(SPRING_PAGER_TAG, new WeakReference<View>(pager));
        } catch (Throwable ignored) {
        }
    }

    private static View findHorizontalPager(ViewGroup strip) {
        android.view.ViewParent p = strip.getParent();
        for (int up = 0; up < 8 && p instanceof ViewGroup; up++) {
            ViewGroup parent = (ViewGroup) p;
            View found = scanHorizontalPager(parent, 0, strip);
            if (found != null) return found;
            p = parent.getParent();
        }
        return null;
    }

    private static View scanHorizontalPager(View view, int depth, View skip) {
        if (view == null || view == skip || depth > 7) return null;
        String name = view.getClass().getName();
        if ((name.contains("ViewPager") || name.contains("Pager")) && !name.contains("Vertical")) return view;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = scanHorizontalPager(g.getChildAt(i), depth + 1, skip);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static final class SpringTabPill extends Drawable implements android.view.Choreographer.FrameCallback {
        private final WeakReference<ViewGroup> host;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private LiveGlass liveGlass;
        private boolean liveFailed;
        private android.graphics.LinearGradient rimShader;
        private float shaderL = -1f, shaderT = -1f, shaderR = -1f, shaderB = -1f;
        private boolean shaderDark;
        private float curX, curW, velX, velW, targetX, targetW;
        private long lastNs;
        private boolean initialized, running, scrolling;

        SpringTabPill(ViewGroup strip) {
            this.host = new WeakReference<ViewGroup>(strip);
            rim.setStyle(Paint.Style.STROKE);
        }

        private float swipeProgress;
        private boolean dragging;

        boolean isDragging() { return dragging; }

        void onDrag(float centerX) {
            ViewGroup strip = host.get();
            if (strip == null) return;
            dragging = true;
            float halfW = Math.max(24f, curW * 0.5f);
            float maxX = Math.max(0f, strip.getWidth() - curW);
            targetX = Math.max(0f, Math.min(maxX, centerX - halfW));
            curX += (targetX - curX) * 0.48f;
            velX = 0f;
            swipeProgress = 0.65f;
            running = false;
            invalidateSelf();
        }

        void endDrag(int targetIdx) {
            dragging = false;
            swipeProgress = 0f;
            if (targetIdx >= 0) moveTo(targetIdx);
            else {
                ViewGroup strip = host.get();
                int sel = chosenIn(strip);
                if (sel >= 0) moveTo(sel);
            }
        }

        private float clampX(ViewGroup strip, float x, float w) {
            int sw = strip.getWidth();
            if (sw <= 0) return Math.max(0f, x);
            return Math.max(1f, Math.min(x, Math.max(1f, sw - w - 1f)));
        }

        void onScrolled(int position, float offset) {
            if (dragging) return;
            ViewGroup strip = host.get();
            if (strip == null) return;
            int count = strip.getChildCount();
            if (position < 0 || position >= count) return;
            View a = strip.getChildAt(position);
            if (a.getWidth() <= 0) return;
            View b = position + 1 < count ? strip.getChildAt(position + 1) : a;
            float d = strip.getResources().getDisplayMetrics().density;
            float padX = 2f * d;
            float t = Math.max(0f, Math.min(1f, offset));
            float aw = Math.max(24f * d, a.getWidth() + padX * 2f);
            float ax = clampX(strip, a.getLeft() - padX, aw);
            float bw = b.getWidth() > 0 ? Math.max(24f * d, b.getWidth() + padX * 2f) : aw;
            float bx = b.getWidth() > 0 ? clampX(strip, b.getLeft() - padX, bw) : ax;
            targetX = ax + (bx - ax) * t;
            targetW = aw + (bw - aw) * t;
            scrolling = t > 0.001f && t < 0.999f;
            swipeProgress = scrolling ? (float) Math.sin(Math.PI * t) : 0f;
            if (!initialized || scrolling) {
                curX = targetX;
                curW = targetW;
                velX = velW = 0f;
                initialized = true;
                running = false;
                invalidateSelf();
                return;
            }
            startSpring();
        }

        void moveTo(int index) {
            ViewGroup strip = host.get();
            if (strip == null || index < 0 || index >= strip.getChildCount()) return;
            View tab = strip.getChildAt(index);
            float d = strip.getResources().getDisplayMetrics().density;
            float padX = 2f * d;
            targetW = Math.max(24f * d, tab.getWidth() + padX * 2f);
            targetX = clampX(strip, tab.getLeft() - padX, targetW);
            scrolling = false;
            swipeProgress = 0f;
            if (!initialized || tab.getWidth() <= 0) {
                curX = targetX;
                curW = targetW;
                velX = 0f;
                velW = 0f;
                initialized = tab.getWidth() > 0;
                invalidateSelf();
                return;
            }
            startSpring();
        }

        private void startSpring() {
            if (!running) {
                running = true;
                lastNs = System.nanoTime();
                android.view.Choreographer.getInstance().postFrameCallback(this);
            }
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            ViewGroup strip = host.get();
            if (strip == null || !strip.isAttachedToWindow()) {
                running = false;
                return;
            }
            float dt = Math.min(0.032f, Math.max(0.004f, (frameTimeNanos - lastNs) / 1e9f));
            lastNs = frameTimeNanos;
            float stiffness = 310f;
            float damping = 25f;
            float ax = stiffness * (targetX - curX) - damping * velX;
            float aw = stiffness * (targetW - curW) - damping * velW;
            velX += ax * dt;
            velW += aw * dt;
            curX += velX * dt;
            curW += velW * dt;
            invalidateSelf();
            if (Math.abs(targetX - curX) < 0.4f && Math.abs(targetW - curW) < 0.4f
                    && Math.abs(velX) < 1f && Math.abs(velW) < 1f) {
                curX = targetX;
                curW = targetW;
                velX = velW = 0f;
                running = false;
                invalidateSelf();
            } else {
                android.view.Choreographer.getInstance().postFrameCallback(this);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            ViewGroup strip = host.get();
            if (strip == null || curW <= 0f) return;
            float d = strip.getResources().getDisplayMetrics().density;
            Rect b = getBounds();
            float squashY = (scrolling || dragging) ? swipeProgress * 1.2f * d : 0f;
            boolean expressive = Design.isExpressive() || Design.glass();
            float stretch = expressive
                    ? (dragging ? 5f * d : (scrolling ? swipeProgress * 8f * d : Math.min(5f * d, Math.abs(velX) * 0.005f)))
                    : 0f;
            // Vertically anchor & cap pill around tab text center so TikTok's "История" sub-pill never overlaps/jitters
            float centerY = b.exactCenterY();
            int sel = chosenIn(strip);
            View chosenTab = sel >= 0 && sel < strip.getChildCount() ? strip.getChildAt(sel) : null;
            android.widget.TextView tv = firstTabTextView(chosenTab);
            if (tv != null && tv.getHeight() > 0 && chosenTab != null) {
                int[] sl = new int[2], tl = new int[2];
                strip.getLocationInWindow(sl);
                tv.getLocationInWindow(tl);
                float relY = (tl[1] - sl[1]) + tv.getHeight() * 0.5f;
                if (relY > b.top + 6f * d && relY < b.bottom - 6f * d) centerY = relY;
            }
            float pillH = Math.min(34f * d, Math.max(26f * d, b.height() - 10f * d)) - squashY * 2f;
            float pTop = Math.max(b.top + 2f * d, centerY - pillH * 0.5f);
            float pBot = Math.min(b.bottom - 2f * d, centerY + pillH * 0.5f);
            if (pBot - pTop < 22f * d) {
                pTop = b.top + 2f * d;
                pBot = Math.max(pTop + 24f * d, b.bottom - 2f * d);
            }
            float leftEdge = Math.max(1f, curX - stretch * 0.5f);
            float rightEdge = Math.min(Math.max(leftEdge + 20f * d, b.right - 1f), curX + curW + stretch * 0.5f);
            box.set(leftEdge, pTop, rightEdge, pBot);
            float r = Design.isMaterialYou() ? Math.min(box.height() / 2f, 14f * d) : box.height() / 2f;
            boolean lightSurface = isTabTextDark(strip);
            boolean fastScroll = LiveGlass.isFastScrolling(strip);
            boolean liveDrawn = false;

            if ((Design.frosted() || !Design.isMaterialYou()) && !liveFailed && !fastScroll && LiveGlass.available() && canvas.isHardwareAccelerated()
                    && LiveGlass.worthIt(strip, box.left, box.top, box.width(), box.height())) {
                try {
                    if (liveGlass == null) liveGlass = new LiveGlass();
                    int tint = lightSurface ? 0x26FFFFFF : 0x24141826;
                    int save = canvas.save();
                    canvas.translate(box.left, box.top);
                    liveDrawn = liveGlass.draw(canvas, strip, box.left, box.top, box.width(), box.height(), r, r, tint, true);
                    canvas.restoreToCount(save);
                } catch (Throwable ignored) {
                    liveFailed = true;
                }
            }
            if (!liveDrawn) {
                fill.setStyle(Paint.Style.FILL);
                if (Design.isMaterialYou()) {
                    int accent = Accent.colour();
                    int base = lightSurface ? 0xE6FFFFFF : 0xCC1E2230;
                    fill.setShader(null);
                    fill.setColor(NavBar.mix(base, (accent & 0x00FFFFFF) | 0xFF000000, lightSurface ? 0.16f : 0.22f));
                } else if (lightSurface) {
                    fill.setShader(new android.graphics.LinearGradient(box.left, box.top, box.right, box.bottom,
                            0xD0FFFFFF, 0xBCF0F4FC, android.graphics.Shader.TileMode.CLAMP));
                } else {
                    fill.setShader(new android.graphics.LinearGradient(box.left, box.top, box.right, box.bottom,
                            0x48262D42, 0x38161A26, android.graphics.Shader.TileMode.CLAMP));
                }
                canvas.drawRoundRect(box, r, r, fill);
                fill.setShader(null);
            }
            // Specular highlight rim + subtle bottom shadow
            rim.setStrokeWidth(Math.max(1.1f, d * 1.25f));
            if (rimShader == null || shaderDark != !lightSurface || Math.abs(box.left - shaderL) > 0.5f
                    || Math.abs(box.right - shaderR) > 0.5f || Math.abs(box.top - shaderT) > 0.5f
                    || Math.abs(box.bottom - shaderB) > 0.5f) {
                shaderL = box.left; shaderT = box.top; shaderR = box.right; shaderB = box.bottom;
                shaderDark = !lightSurface;
                int[] rimColors = lightSurface
                        ? new int[]{0xF4FFFFFF, 0x80FFFFFF, 0x26000000}
                        : new int[]{0xD8FFFFFF, 0x22FFFFFF, 0x62FFFFFF};
                rimShader = new android.graphics.LinearGradient(box.left, box.top, box.right, box.bottom,
                        rimColors, null, android.graphics.Shader.TileMode.CLAMP);
            }
            rim.setShader(rimShader);
            canvas.drawRoundRect(box, r, r, rim);
            rim.setShader(null);
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { fill.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static java.lang.reflect.Method linePaint;
    private static boolean lineAsked;

    /** The line TikTok draws under the chosen word of the feed: out of sight, or back. */
    private static void underline(ViewGroup strip, boolean shown) {
        try {
            if (!lineAsked) {
                lineAsked = true;
                linePaint = strip.getClass().getMethod("getMSelectedIndicatorPaint");
            }
            if (linePaint == null) return;
            Object paint = linePaint.invoke(strip);
            if (!(paint instanceof Paint)) return;
            int wanted = shown ? 255 : 0;
            if (((Paint) paint).getAlpha() != wanted) {
                ((Paint) paint).setAlpha(wanted);
                // the line has a shadow, and a shadow is drawn however faint the line
                if (!shown) ((Paint) paint).clearShadowLayer();
                strip.invalidate();
            }
        } catch (Throwable error) {
            if (linePaint != null) Diary.detail("md3: the line under the feed's tabs stays: " + error);
            linePaint = null;
        }
    }

    /** A disc behind a button that is only an icon. */
    private static void disc(View view, boolean on, int role, float radius) {
        if (!on) {
            strip(view);
            return;
        }
        if (view.getBackground() != null && !(view.getTag(OURS) instanceof Shape)) return;
        Shape disc = wear(view, DISC);
        disc.radius = radius * view.getResources().getDisplayMetrics().density;
        disc.dress(view, role);
    }

    /** The buttons of a bar across the top of a screen. */
    private static void icons(View view, int depth, boolean on) {
        if (depth > 6 || view.getVisibility() != View.VISIBLE) return;
        if (kind(view) == K_ICON) {
            float unit = view.getResources().getDisplayMetrics().density;
            if (view.isFocusable() && view.getWidth() >= 32 * unit) disc(view, on, SHELL, 19f);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) icons(group.getChildAt(i), depth + 1, on);
        }
    }

    /**
     * A row of the inbox, on a card. The cards of rows that follow one
     * another lie close and are square where they meet, so a run of rows
     * reads as one container; `head` and `tail` say whether this one begins
     * the run or ends it.
     */
    private static void row(View view, int depth, boolean head, boolean tail) {
        if (view == null) return;
        if (kind(view) != K_ROW) {
            // the header at the top of the list wraps a row, which stands by itself
            if (depth == 0 && view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount() && i < 4; i++) row(group.getChildAt(i), 1, true, true);
            }
            return;
        }
        // The approved inbox uses plain conversation rows; notification tiles
        // and the shared header are handled together by InboxMd3.
        strip(view);
    }

    /** Whether a row of the list is there to be seen: a chat folder takes the others down to nothing. */
    private static boolean shown(View row) {
        return row.getVisibility() == View.VISIBLE && row.getHeight() > 0;
    }

    private static final ViewOutlineProvider ROUNDED = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            float unit = view.getResources().getDisplayMetrics().density;
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 12f * unit);
        }
    };

    /** A picture in a profile's grid, with its corners taken off. */
    private static void cell(View view) {
        if (view == null || kind(view) != K_CELL) return;
        boolean on = on(PROFILE);
        if (on == (view.getTag(ROUND) != null)) return;
        if (on) {
            view.setTag(ROUND, Boolean.TRUE);
            view.setOutlineProvider(ROUNDED);
            view.setClipToOutline(true);
        } else {
            view.setTag(ROUND, null);
            view.setClipToOutline(false);
            view.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        }
    }

    /** The three numbers of a profile, on one card. Given one of the numbers. */
    /** The numbers of a profile: in the head beside the avatar, on nothing, so any card once put behind them comes off. */
    private static void stats(View number) {
        Object stat = number.getParent();
        Object line = stat instanceof View ? ((View) stat).getParent() : null;
        if (line instanceof ViewGroup) strip((ViewGroup) line);
    }

    private static final int MOVED = 0x4D617260;

    /**
     * The head of a profile: the avatar first, on the left, and the name, the
     * handle and the numbers beside it. TikTok has them the other way round.
     * Turned off, the avatar goes back where it was.
     */
    private static void head(ViewGroup head) {
        View avatar = head.findViewById(profileAvatar);
        if (avatar == null || avatar.getParent() != head) return;
        int at = head.indexOfChild(avatar);
        ViewGroup.LayoutParams given = avatar.getLayoutParams();
        if (on(PROFILE)) {
            if (at == 0) return;
            if (given instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams place = (ViewGroup.MarginLayoutParams) given;
                avatar.setTag(MOVED, new int[] {place.leftMargin, place.rightMargin, at});
                place.leftMargin = Math.round(-8 * avatar.getResources().getDisplayMetrics().density);
                place.rightMargin = Math.round(10 * avatar.getResources().getDisplayMetrics().density);
            }
            head.removeView(avatar);
            head.addView(avatar, 0, given);
        } else if (at == 0 && avatar.getTag(MOVED) instanceof int[]) {
            int[] was = (int[]) avatar.getTag(MOVED);
            avatar.setTag(MOVED, null);
            if (given instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) given).leftMargin = was[0];
                ((ViewGroup.MarginLayoutParams) given).rightMargin = was[1];
            }
            head.removeView(avatar);
            head.addView(avatar, Math.min(was[2], head.getChildCount()), given);
        }
    }

    // ------------------------------------------------------------ attaching

    /** A screen came up. Only the one the feed, the profile and the inbox are on is watched. */
    static void attach(Activity activity) {
        try {
            String name = activity.getClass().getName();
            // someone else's profile opens in a screen of its own
            if (!name.endsWith(".SplashActivity") && !name.endsWith(".MainActivity")
                    && !name.endsWith(".UserProfileHostActivity")) return;
            View root = activity.getWindow().getDecorView();
            Object known = root.getTag(WATCHED);
            Screen screen;
            if (known instanceof Screen) {
                screen = (Screen) known;
            } else {
                screen = new Screen(root);
                root.setTag(WATCHED, screen);
                root.getViewTreeObserver().addOnGlobalLayoutListener(screen);
                root.getViewTreeObserver().addOnPreDrawListener(screen);
            }
            // a switch may have been turned while another screen was up
            screen.rowsSeen = screen.cellsSeen = -1;
            screen.tabChosen = screen.feedChosen = -2;
            root.post(screen.later);
        } catch (Throwable error) {
            Diary.detail("md3: " + error);
        }
    }
}
