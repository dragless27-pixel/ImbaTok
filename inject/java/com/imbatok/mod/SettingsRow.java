package com.imbatok.mod;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Locale;

/**
 * The ImbaTok row, at the top of TikTok's own settings screen.
 *
 * It is put there while the screen is drawn, not written into the code that
 * builds it. That code is Jetpack Compose: the whole screen, title and back
 * arrow included, is one ComposeView, and there is no list in the view tree to
 * find and no way in from outside it. So the row goes above the screen's own
 * view -- the fragment's root, whatever it happens to be made of, which is the
 * one thing that is there in every release.
 *
 * Nothing here holds a reference past the activity on screen, and every step
 * gives up quietly: a settings screen that has changed shape means no row,
 * never a crash in someone else's app.
 */
public final class SettingsRow implements Application.ActivityLifecycleCallbacks {

    /** TikTok's settings screen. A real class name, not an obfuscated one. */
    public static final String SETTINGS_ACTIVITY =
            "com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity";

    // setTag(int, ...) refuses a key that does not look like a resource id:
    // the top byte must be 2 or more.
    private static final int TAG = 0x4D617267;

    // ------------------------------------------------------- the lifecycle

    /** The two screens that show an avatar filling the display. */
    private static final String[] AVATAR_SCREENS = {
            "com.ss.android.ugc.profile.business.ur.enlarge.EnlargeAvatarActivity",
            "com.ss.android.ugc.profile.business.ur.enlarge.EnlargeAvatarOptActivity",
    };

    @Override
    public void onActivityResumed(Activity activity) {
        long probe = Probe.start();
        Plugins.onActivityResumed(activity);
        Plugins.screen(activity);
        FlagGuard.shown();
        SimpleFeed.attach(activity);
        WavySeek.attach(activity);
        // TikTok's theme is read off its own screen, and only while one is on top. Read here,
        // once the screen has drawn, so the mod's settings opened next already know it: they
        // used to come up in the old theme after a switch until a TikTok screen was looked at.
        if (!activity.getClass().getName().startsWith("com.imbatok.mod.")) {
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (decor != null) decor.post(() -> { try { Themes.relook(); } catch (Throwable ignored) {} });
        }
        Screen.at(activity);
        if(activity.getClass().getName().startsWith("com.imbatok.mod.")){
            View owned=activity.findViewById(android.R.id.content);
            if(owned instanceof ViewGroup && ((ViewGroup)owned).getChildCount()>0)
                Design.page(activity,((ViewGroup)owned).getChildAt(0),Skin.remembered(activity).page);
        }
        Themes.watch(activity);
        PinkButtons.watch(activity);
        if (!Version.LITE) {
            SocialLibrary.refresh(null);
            Updater.resumed(activity);
            Tutorial.maybeShow(activity);
        }
        Probe.stop(Probe.SHOWN, probe);

        String name = activity.getClass().getName();

        for (String screen : AVATAR_SCREENS) {
            if (screen.equals(name)) {
                addSaveAvatar(activity);
                return;
            }
        }
        if (!SETTINGS_ACTIVITY.equals(name)) {
            if (name.toLowerCase(Locale.US).contains("setting") && !name.startsWith("com.imbatok.mod.")) {
                Diary.note("saw " + name);
                final View d = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
                if (d != null && d.getTag(NATIVE_STYLE_TAG) == null) {
                    d.setTag(NATIVE_STYLE_TAG, Boolean.TRUE);
                    d.getViewTreeObserver().addOnGlobalLayoutListener(() -> styleNativeSettings(d, activity));
                }
            }
            return;
        }
        Diary.note("settings screen is up");
        final View decor = activity.getWindow().getDecorView();
        if (decor.getTag(TAG) != null) return;
        SettingsCell.newScreen();
        decor.setTag(TAG, Boolean.TRUE);

        decor.getViewTreeObserver().addOnGlobalLayoutListener(new Injector(activity));
    }

    /**
     * A button over the enlarged avatar, because TikTok offers none.
     *
     * Put on the window rather than inside the screen's own layout: whatever
     * that layout is called this month, a window has a content view, and a
     * child added to it sits on top of everything already there.
     */
    private static void addSaveAvatar(final Activity activity) {
        try {
            ViewGroup content = (ViewGroup) activity.getWindow()
                    .getDecorView().findViewById(android.R.id.content);
            if (!Avatars.isEnabled()) return;
            if (content == null || content.getTag(SAVE_TAG) != null) return;
            content.setTag(SAVE_TAG, Boolean.TRUE);

            TextView save = new TextView(activity);
            save.setText(Text.SAVE_AVATAR);
            save.setTextColor(0xFFFFFFFF);
            save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            save.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            save.setGravity(Gravity.CENTER);
            save.setPadding(dp(activity, 22), dp(activity, 11), dp(activity, 22), dp(activity, 11));

            GradientDrawable pill = new GradientDrawable();
            pill.setColor(Accent.colour());
            pill.setCornerRadius(dp(activity, 22));
            save.setBackground(pill);
            save.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Avatars.save(activity);
                }
            });

            android.widget.FrameLayout.LayoutParams params =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            // a little below the middle: at the foot of the screen it sat
            // under the picture's own controls and read as part of them
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.topMargin = (int) (activity.getResources()
                    .getDisplayMetrics().heightPixels * 0.74f);
            content.addView(save, params);
            Diary.note("save-avatar button added");
        } catch (Throwable error) {
            Diary.note("save-avatar button failed: " + error);
        }
    }

    private static final int SAVE_TAG = 0x4D617269;

    @Override
    public void onActivityCreated(Activity activity, Bundle state) {
        Plugins.onActivityCreated(activity);
    }

    @Override
    public void onActivityStarted(Activity activity) {}

    @Override
    public void onActivityPaused(Activity activity) {
        Plugins.onActivityPaused(activity);
        MotionCues.paused(activity);
        Tutorial.paused(activity);
        ProfileMd3.onActivityPaused(activity);
        Screen.gone(activity);
    }

    @Override
    public void onActivityStopped(Activity activity) {}

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle state) {}

    @Override
    public void onActivityDestroyed(Activity activity) {}

    /**
     * Puts the row in when the screen settles, and takes it off screen again
     * while a page of that screen is open on top of it.
     *
     * The pages are more fragments in the same container, so a container with
     * more than one child is a page rather than the settings list -- and the
     * row belongs to the list.
     */
    private final class Injector implements ViewTreeObserver.OnGlobalLayoutListener {

        private final Activity activity;
        private View box;
        private ViewGroup container;
        private int topInset;

        Injector(Activity activity) {
            this.activity = activity;
            this.topInset = statusBar(activity);
        }

        @Override
        public void onGlobalLayout() {
            try {
                if (box == null) inject(this);
                styleNativeSettings(activity.getWindow().getDecorView(), activity);
                if (box == null || container == null) return;
                int pages = 0;
                for (int i = 0; i < container.getChildCount(); i++) {
                    if (container.getChildAt(i).getVisibility() == View.VISIBLE) pages++;
                }
                int wanted = pages > 1 ? View.GONE : View.VISIBLE;
                if (box.getVisibility() != wanted) {
                    box.setVisibility(wanted);
                    int padTop = wanted == View.GONE ? topInset : 0;
                    if (container.getPaddingTop() != padTop) {
                        container.setPadding(container.getPaddingLeft(), padTop,
                                container.getPaddingRight(), container.getPaddingBottom());
                    }
                    Diary.note(wanted == View.GONE
                            ? "row stood aside for a page of the screen" : "row back");
                }
            } catch (Throwable error) {
                Diary.note("row failed: " + error);
            }
        }
    }

    /** On what holds the row above the screen, once that row has been put away. */
    private static final int FOLDED = 0x4D617253;

    /**
     * The row is in TikTok's list, so the one above the screen goes. What
     * held it stays, as tall as the status bar and no taller, because it is
     * also what keeps the screen clear of that.
     */
    private static void fold(View box, boolean away) {
        try {
            if ((box.getTag(FOLDED) != null) == away) return;
            box.setTag(FOLDED, away ? Boolean.TRUE : null);
            if (box instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) box;
                for (int i = 0; i < group.getChildCount(); i++) {
                    group.getChildAt(i).setVisibility(away ? View.GONE : View.VISIBLE);
                }
            }
            int gap = dp(box.getContext(), 8);
            box.setPadding(box.getPaddingLeft(), Math.max(0, box.getPaddingTop() + (away ? -gap : gap)),
                    box.getPaddingRight(), away ? 0 : gap);
        } catch (Throwable error) {
            Diary.note("row could not be put away: " + error);
        }
    }

    // ------------------------------------------------------------ the work

    private void inject(Injector injector) {
        Activity activity = injector.activity;
        ViewGroup container = fragmentContainer(activity);
        if (container == null) return;
        ViewGroup parent = container.getParent() instanceof ViewGroup
                ? (ViewGroup) container.getParent() : null;
        if (parent == null || parent.getTag(TAG) != null) return;
        if (container.getWidth() == 0) return;  // not laid out yet

        Skin skin = Skin.of(container);

        int index = parent.indexOfChild(container);
        ViewGroup.LayoutParams params = container.getLayoutParams();

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(skin.page);
        column.setTag(TAG, Boolean.TRUE);
        try {
            Design.window(activity.getWindow(), skin.page);
            Themes.repaint(activity.getWindow().getDecorView());
        } catch (Throwable ignored) {}

        // The container is what the fragment manager adds pages to and takes
        // them out of, so it is left exactly where it is -- the row goes above
        // it, wrapped around the outside, and nothing the app does has to know.
        parent.removeViewAt(index);
        final View box = row(activity, skin);
        column.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(container, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        parent.addView(column, index, params);
        injector.box = box;
        injector.container = container;
        keepClearOfTheStatusBar(column, box, container, skin, injector);
        // The row TikTok's own list will draw is a moment away. This one waits
        // out of sight for it, and comes out if it has not been drawn.
        if (SettingsCell.likely()) {
            fold(box, true);
            box.postDelayed(() -> {
                if (!SettingsCell.drawn()) fold(box, false);
            }, 600L);
        }
        Diary.note("row added above " + container.getClass().getName());
    }

    /**
     * The view TikTok puts the settings pages into.
     *
     * Through its own method rather than the fragment manager: androidx is in
     * this apk with its method names obfuscated -- getFragments() and the rest
     * are gone -- while TikTok's own getFragmentContainer() keeps its name,
     * because TikTok's own code calls it.
     */
    private ViewGroup fragmentContainer(Activity activity) {
        try {
            Object id = activity.getClass().getMethod("getFragmentContainer").invoke(activity);
            View view = activity.findViewById(((Integer) id).intValue());
            if (view instanceof ViewGroup) return (ViewGroup) view;
            Diary.note("container 0x" + Integer.toHexString(((Integer) id).intValue())
                    + " is " + view);
        } catch (Throwable error) {
            Diary.note("no container: " + error);
        }
        // whatever the activity put on screen, then
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup && ((ViewGroup) content).getChildCount() > 0) {
            View first = ((ViewGroup) content).getChildAt(0);
            if (first instanceof ViewGroup) {
                Diary.note("falling back to " + first.getClass().getName());
                return (ViewGroup) first;
            }
        }
        return null;
    }

    // ------------------------------------------------------------- the row

    private static final int NATIVE_STYLE_TAG = 0x4D61727A;
    private static final int CARD_STYLED_TAG = 0x4D61727B;
    private static final int RV_HOOKED_TAG = 0x4D61727C;

    private static void styleNativeSettings(View root, Activity activity) {
        if (root == null) return;
        Skin skin = Skin.of(root);
        styleTree(root, skin, activity, 0);
    }

    private static void styleTree(View view, Skin skin, Activity activity, int depth) {
        if (view == null || depth > 16 || view.getVisibility() != View.VISIBLE) return;
        String cname = view.getClass().getName();
        if (cname.contains("ComposeView")) return;
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            CharSequence cs = tv.getText();
            if (cs != null && cs.length() >= 10) {
                String txt = cs.toString();
                if (txt.contains("конфид") || txt.contains("Privacy") || inTopNavBar(tv)) {
                    if (txt.indexOf('\n') >= 0) {
                        txt = txt.replace("\n", "").replace("  ", " ");
                        tv.setText(txt);
                    }
                    if (tv.getMaxLines() != 1) {
                        tv.setMaxLines(1);
                        tv.setSingleLine(true);
                        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 23) {
                        tv.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                        tv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        try {
                            tv.setAutoSizeTextTypeUniformWithConfiguration(12, 18, 1, TypedValue.COMPLEX_UNIT_SP);
                        } catch (Throwable ignored) {}
                    }
                    fitNavBarTitle(tv, activity);
                }
            }
            return;
        }
        if (cname.contains("RecyclerView") && view instanceof ViewGroup) {
            final ViewGroup rv = (ViewGroup) view;
            if (rv.getTag(RV_HOOKED_TAG) == null) {
                rv.setTag(RV_HOOKED_TAG, Boolean.TRUE);
                rv.setClipToPadding(false);
                rv.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                    @Override public void onChildViewAdded(View parent, View child) {
                        child.post(() -> styleRecyclerRow(child, Skin.of(rv), activity));
                    }
                    @Override public void onChildViewRemoved(View parent, View child) {}
                });
            }
            for (int i = 0; i < rv.getChildCount(); i++) {
                styleRecyclerRow(rv.getChildAt(i), skin, activity);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                styleTree(group.getChildAt(i), skin, activity, depth + 1);
            }
        }
    }

    private static void fitNavBarTitle(TextView tv, Activity activity) {
        int avail = tv.getWidth() - tv.getCompoundPaddingLeft() - tv.getCompoundPaddingRight();
        if (avail <= 0) return;
        float d = activity.getResources().getDisplayMetrics().density;
        float sd = activity.getResources().getDisplayMetrics().scaledDensity;
        float sp = Math.min(18f, tv.getTextSize() / Math.max(1f, sd));
        String s = tv.getText().toString();
        while (sp > 12f && tv.getPaint().measureText(s) > avail - 4f * d) {
            sp -= 0.5f;
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        }
    }

    private static void styleRecyclerRow(View row, Skin skin, Activity activity) {
        if (row == null || activity == null || row.getVisibility() != View.VISIBLE) return;
        if (!(row instanceof ViewGroup)) return;
        if (row.getTag(CARD_STYLED_TAG) != null) return;
        if (row.getHeight() < dp(activity, 44)) return;
        // Skip header-only labels that have no icon and aren't clickable
        ImageView leading = findLeadingIcon((ViewGroup) row, activity);
        if (leading == null && !row.isClickable()) return;
        row.setTag(CARD_STYLED_TAG, Boolean.TRUE);

        int pad = dp(activity, 16);
        row.setPadding(pad, pad, pad, pad);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(skin.card);
        cardBg.setCornerRadius(dp(activity, 20));
        cardBg.setStroke(dp(activity, 1), skin.dark() ? 0x1EFFFFFF : 0x12000000);
        row.setBackground(cardBg);

        ViewGroup.LayoutParams lp = row.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mp = (ViewGroup.MarginLayoutParams) lp;
            int side = dp(activity, 12);
            int vGap = dp(activity, 4); // 4dp top + 4dp bottom = 8dp gap between cards
            if (mp.leftMargin != side || mp.topMargin != vGap || mp.bottomMargin != vGap) {
                mp.leftMargin = side;
                mp.rightMargin = side;
                mp.topMargin = vGap;
                mp.bottomMargin = vGap;
                row.setLayoutParams(mp);
            }
        }

        if (leading != null) {
            int badgeSize = dp(activity, 40);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setShape(GradientDrawable.OVAL);
            badgeBg.setColor((Accent.colour() & 0x00FFFFFF) | 0x24000000);
            leading.setBackground(badgeBg);
            int iconPad = dp(activity, 8);
            leading.setPadding(iconPad, iconPad, iconPad, iconPad);
            leading.setColorFilter(Accent.colour(), android.graphics.PorterDuff.Mode.SRC_IN);
            ViewGroup.LayoutParams ilp = leading.getLayoutParams();
            if (ilp != null && (ilp.width != badgeSize || ilp.height != badgeSize)) {
                ilp.width = badgeSize;
                ilp.height = badgeSize;
                leading.setLayoutParams(ilp);
            }
        }
        styleRowTexts((ViewGroup) row, skin, activity, 0, new boolean[]{false});
    }

    private static ImageView findLeadingIcon(ViewGroup row, Activity activity) {
        int maxW = dp(activity, 44);
        int rowHalf = row.getWidth() > 0 ? row.getWidth() / 2 : dp(activity, 160);
        return scanLeadingIcon(row, rowHalf, maxW, 0);
    }

    private static ImageView scanLeadingIcon(View v, int rowHalf, int maxW, int depth) {
        if (v == null || depth > 5 || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof ImageView) {
            int w = v.getWidth();
            if (w <= maxW && v.getLeft() < rowHalf) return (ImageView) v;
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView found = scanLeadingIcon(g.getChildAt(i), rowHalf, maxW, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void styleRowTexts(View v, Skin skin, Activity activity, int depth, boolean[] primaryDone) {
        if (v == null || depth > 5 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (!primaryDone[0]) {
                primaryDone[0] = true;
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tv.setTextColor(skin.text);
                tv.setSingleLine(false);
                if (android.os.Build.VERSION.SDK_INT >= 23) {
                    tv.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                }
            } else {
                tv.setTextColor(skin.muted());
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                styleRowTexts(g.getChildAt(i), skin, activity, depth + 1, primaryDone);
            }
        }
    }

    private static boolean inTopNavBar(View view) {
        android.view.ViewParent p = view.getParent();
        for (int i = 0; i < 4 && p instanceof View; i++) {
            if (((View) p).getClass().getName().contains("TuxNavBar")) return true;
            p = p.getParent();
        }
        return false;
    }

    private View row(final Activity activity, Skin skin) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 16), dp(activity, 10));

        GradientDrawable background = new GradientDrawable();
        int cardBgColor = skin.card;
        int strokeColor = skin.dark() ? 0x24FFFFFF : 0x14000000;
        if (Design.frosted()) {
            cardBgColor = Design.glass()
                    ? (skin.dark() ? 0xCC161B2A : 0xE6FFFFFF)
                    : (skin.dark() ? 0xCC121622 : 0xEBFFFFFF);
            strokeColor = Design.glass()
                    ? ((Accent.colour() & 0x00FFFFFF) | 0x55000000)
                    : ((skin.text & 0x00FFFFFF) | 0x26000000);
        }
        background.setColor(cardBgColor);
        background.setCornerRadius(dp(activity, 24));
        background.setStroke(Math.max(1, dp(activity, 1)), strokeColor);
        row.setBackground(background);

        android.widget.FrameLayout badge = new android.widget.FrameLayout(activity);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor((Accent.colour() & 0x00FFFFFF) | 0x22000000);
        badgeBg.setCornerRadius(dp(activity, 14));
        badge.setBackground(badgeBg);
        badge.setClipToOutline(true);

        ImageView glyph = new ImageView(activity);
        Bitmap brandLogo = null;
        try {
            brandLogo = Launcher.preview(Launcher.chosen());
            if (brandLogo == null) brandLogo = Launcher.preview(Launcher.DEFAULT);
        } catch (Throwable ignored) {}
        if (brandLogo != null) {
            glyph.setImageBitmap(brandLogo);
            glyph.setScaleType(ImageView.ScaleType.CENTER_CROP);
            badge.addView(glyph, new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        } else {
            glyph.setImageDrawable(new ImbaMiniLogo(Accent.colour(), false));
            glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
            badge.addView(glyph, new android.widget.FrameLayout.LayoutParams(
                    dp(activity, 30), dp(activity, 30), Gravity.CENTER));
        }
        glyph.setContentDescription("ImbaTok");
        row.addView(badge, new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44)));

        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText("ImbaTok");
        title.setTextColor(skin.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setMaxLines(1);
        title.setSingleLine(true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        words.addView(title);

        TextView note = new TextView(activity);
        String styleLabel = "Studio 3.0";
        try { styleLabel = "Studio 3.0 \u2022 " + Design.name(); } catch (Throwable ignored) {}
        note.setText(styleLabel);
        note.setTextColor(skin.muted());
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setMaxLines(1);
        note.setSingleLine(true);
        words.addView(note);

        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.leftMargin = dp(activity, 14);
        row.addView(words, titleParams);

        TextView pill = new TextView(activity);
        pill.setText("3.0");
        pill.setTextColor(Accent.colour());
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor((Accent.colour() & 0x00FFFFFF) | 0x24000000);
        pillBg.setCornerRadius(dp(activity, 10));
        pill.setBackground(pillBg);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.rightMargin = dp(activity, 8);
        row.addView(pill, pillLp);

        TextView chevron = new TextView(activity);
        chevron.setText("\u203A");
        chevron.setTextColor(skin.muted());
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        row.addView(chevron);

        Motion.press(row);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    activity.startActivity(new Intent(activity, SettingsActivity.class));
                } catch (Throwable ignored) {
                }
            }
        });

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(skin.margin, statusBar(activity) + dp(activity, 8),
                skin.margin, dp(activity, 8));
        box.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    /**
     * One status bar between the two of us.
     *
     * The screen below already keeps clear of the status bar itself, and with
     * the row above it that gap ends up drawn twice -- so the row takes the
     * inset and passes the screen a set without it.
     */
    private void keepClearOfTheStatusBar(final LinearLayout column, final View box,
                                         final ViewGroup screen, final Skin skin,
                                         final Injector injector) {
        try {
            column.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View view, android.view.WindowInsets insets) {
                    int top = insets.getSystemWindowInsetTop();
                    if (injector != null) injector.topInset = top;
                    boolean hidden = box.getVisibility() == View.GONE;
                    boolean folded = box.getTag(FOLDED) != null;
                    box.setPadding(skin.margin, folded ? top : top + dp(column.getContext(), 8),
                            skin.margin, folded ? 0 : dp(column.getContext(), 8));
                    int screenTop = hidden ? top : 0;
                    if (screen.getPaddingTop() != screenTop) {
                        screen.setPadding(screen.getPaddingLeft(), screenTop,
                                screen.getPaddingRight(), screen.getPaddingBottom());
                    }
                    screen.dispatchApplyWindowInsets(insets.replaceSystemWindowInsets(
                            insets.getSystemWindowInsetLeft(), 0,
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()));
                    return insets.consumeSystemWindowInsets();
                }
            });
            column.requestApplyInsets();
        } catch (Throwable error) {
            Diary.note("insets left alone: " + error);
        }
    }

    private static int statusBar(Activity activity) {
        try {
            android.view.WindowInsets insets =
                    activity.getWindow().getDecorView().getRootWindowInsets();
            if (insets != null && insets.getSystemWindowInsetTop() > 0) {
                return insets.getSystemWindowInsetTop();
            }
        } catch (Throwable ignored) {
        }
        try {
            int id = activity.getResources()
                    .getIdentifier("status_bar_height", "dimen", "android");
            if (id > 0) return activity.getResources().getDimensionPixelSize(id);
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static int dp(android.content.Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
