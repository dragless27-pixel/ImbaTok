package com.imbatok.mod;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Mutually exclusive performance presets:
 * - MODE_NORMAL (0): default balanced behaviour
 * - MODE_ULTRA_OPT (1): Ultra Optimization (max FPS, disables heavy blurs/shaders, throttles background work)
 * - MODE_ULTRA_QUALITY (2): Ultra Quality (max video resolution/bitrate, max Liquid Glass & M3 Expressive effects)
 */
public final class PerformanceMode {

    private PerformanceMode() {}

    public static final String KEY_MODE = "perf_mode";
    public static final String KEY_SKIP_WARN_OPT = "perf_skip_warn_opt";
    public static final String KEY_SKIP_WARN_QUAL = "perf_skip_warn_qual";

    public static final int MODE_NORMAL = 0;
    public static final int MODE_ULTRA_OPT = 1;
    public static final int MODE_ULTRA_QUALITY = 2;

    private static volatile int cachedMode = -1;

    public static int mode() {
        int known = cachedMode;
        if (known >= 0) return known;
        Context context = ImbaTok.context();
        if (context == null) return MODE_NORMAL;
        try {
            int val = context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE)
                    .getInt(KEY_MODE, MODE_NORMAL);
            if (val < 0 || val > 2) val = MODE_NORMAL;
            cachedMode = val;
            return val;
        } catch (Throwable ignored) {
            return MODE_NORMAL;
        }
    }

    public static boolean isUltraOpt() {
        return mode() == MODE_ULTRA_OPT;
    }

    public static boolean isUltraQuality() {
        return mode() == MODE_ULTRA_QUALITY;
    }

    public static void setMode(Context context, int mode) {
        if (mode < 0 || mode > 2) mode = MODE_NORMAL;
        cachedMode = mode;
        Context ctx = context != null ? context : ImbaTok.context();
        if (ctx != null) {
            ctx.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_MODE, mode).apply();
        }
        Flags.forget();
        MotionBlur.reload();
        GlassBackdrop.changed();
        FeedRail.restyle();
    }

    public static boolean shouldWarn(Context context, int targetMode) {
        if (targetMode == MODE_NORMAL) return false;
        Context ctx = context != null ? context : ImbaTok.context();
        if (ctx == null) return true;
        String key = targetMode == MODE_ULTRA_OPT ? KEY_SKIP_WARN_OPT : KEY_SKIP_WARN_QUAL;
        return !ctx.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).getBoolean(key, false);
    }

    public static void setSkipWarn(Context context, int targetMode, boolean skip) {
        if (targetMode == MODE_NORMAL) return;
        Context ctx = context != null ? context : ImbaTok.context();
        if (ctx == null) return;
        String key = targetMode == MODE_ULTRA_OPT ? KEY_SKIP_WARN_OPT : KEY_SKIP_WARN_QUAL;
        ctx.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).edit().putBoolean(key, skip).apply();
    }

    static void reloadSettings() {
        cachedMode = -1;
    }
}
