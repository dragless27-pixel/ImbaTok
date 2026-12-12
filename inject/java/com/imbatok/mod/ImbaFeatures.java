package com.imbatok.mod;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

import java.lang.ref.WeakReference;

/**
 * Additional useful Studio utilities & privacy protections:
 * - Auto-scroll feed timer (synthetic smooth upward swipe)
 * - Active session timer & break reminder
 * - Accidental exit confirmation preference
 * - Screen privacy (FLAG_SECURE screenshot/recents shield)
 * - Optional Studio PIN lock
 */
final class ImbaFeatures {

    private ImbaFeatures() {}

    private static final String KEY_AUTO_SCROLL = "feat_auto_scroll_sec";
    private static final String KEY_BREAK_MIN = "feat_break_min";
    private static final String KEY_DOUBLE_BACK = "feat_double_back";
    private static final String KEY_FLAG_SECURE = "priv_flag_secure";
    private static final String KEY_PIN_CODE = "priv_studio_pin";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<Activity> currentActivity = new WeakReference<>(null);
    private static long sessionStartMs;
    private static long lastBreakNoticeMin;

    private static final Runnable AUTO_SWIPE = new Runnable() {
        @Override
        public void run() {
            int sec = autoScrollSec();
            Activity a = currentActivity.get();
            if (sec <= 0 || a == null || a.isFinishing()) return;
            if (!(a instanceof SettingsActivity) && !ViewEditor.isEditing()) {
                performVerticalSwipe(a);
            }
            MAIN.removeCallbacks(this);
            MAIN.postDelayed(this, sec * 1000L);
        }
    };

    private static SharedPreferences prefs(Context c) {
        Context ctx = c != null ? c : ImbaTok.context();
        return ctx == null ? null : ctx.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
    }

    static int autoScrollSec() {
        SharedPreferences p = prefs(null);
        return p == null ? 0 : Math.max(0, Math.min(120, p.getInt(KEY_AUTO_SCROLL, 0)));
    }

    static void setAutoScrollSec(int sec) {
        SharedPreferences p = prefs(null);
        if (p != null) p.edit().putInt(KEY_AUTO_SCROLL, Math.max(0, Math.min(120, sec))).apply();
        MAIN.removeCallbacks(AUTO_SWIPE);
        if (sec > 0 && currentActivity.get() != null) {
            MAIN.postDelayed(AUTO_SWIPE, sec * 1000L);
        }
    }

    static int breakReminderMin() {
        SharedPreferences p = prefs(null);
        return p == null ? 0 : Math.max(0, Math.min(240, p.getInt(KEY_BREAK_MIN, 0)));
    }

    static void setBreakReminderMin(int min) {
        SharedPreferences p = prefs(null);
        if (p != null) p.edit().putInt(KEY_BREAK_MIN, Math.max(0, Math.min(240, min))).apply();
        lastBreakNoticeMin = 0;
    }

    static boolean doubleBackEnabled() {
        SharedPreferences p = prefs(null);
        return p != null && p.getBoolean(KEY_DOUBLE_BACK, false);
    }

    static void setDoubleBackEnabled(boolean on) {
        SharedPreferences p = prefs(null);
        if (p != null) p.edit().putBoolean(KEY_DOUBLE_BACK, on).apply();
    }

    static boolean flagSecureEnabled() {
        SharedPreferences p = prefs(null);
        return p != null && p.getBoolean(KEY_FLAG_SECURE, false);
    }

    static void setFlagSecure(Activity activity, boolean on) {
        SharedPreferences p = prefs(activity);
        if (p != null) p.edit().putBoolean(KEY_FLAG_SECURE, on).apply();
        if (activity != null) applyFlagSecure(activity, on);
    }

    static String pinCode() {
        SharedPreferences p = prefs(null);
        return p == null ? "" : p.getString(KEY_PIN_CODE, "");
    }

    static void setPinCode(String pin) {
        SharedPreferences p = prefs(null);
        if (p != null) p.edit().putString(KEY_PIN_CODE, pin == null ? "" : pin.trim()).apply();
    }

    static int sessionMinutes() {
        if (sessionStartMs <= 0) return 0;
        return (int) Math.max(0L, (SystemClock.elapsedRealtime() - sessionStartMs) / 60000L);
    }

    static void onActivityResumed(Activity activity) {
        if (activity == null) return;
        currentActivity = new WeakReference<>(activity);
        if (sessionStartMs == 0L) sessionStartMs = SystemClock.elapsedRealtime();

        applyFlagSecure(activity, flagSecureEnabled());

        MAIN.removeCallbacks(AUTO_SWIPE);
        int sec = autoScrollSec();
        if (sec > 0 && !(activity instanceof SettingsActivity)) {
            MAIN.postDelayed(AUTO_SWIPE, sec * 1000L);
        }

        int br = breakReminderMin();
        if (br > 0) {
            int mins = sessionMinutes();
            if (mins >= br && mins - lastBreakNoticeMin >= br) {
                lastBreakNoticeMin = mins;
                Toast.makeText(activity,
                        Local.of("Время в TikTok: ") + mins + Local.of(" мин. Сделай небольшой перерыв."),
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    static void onActivityPaused(Activity activity) {
        if (currentActivity.get() == activity) {
            MAIN.removeCallbacks(AUTO_SWIPE);
        }
    }

    static void applyFlagSecure(Activity activity, boolean enable) {
        try {
            Window w = activity.getWindow();
            if (w == null) return;
            if (enable) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } catch (Throwable ignored) {}
    }

    private static void performVerticalSwipe(Activity activity) {
        try {
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
            float x = decor.getWidth() * 0.5f;
            float yStart = decor.getHeight() * 0.72f;
            float yEnd = decor.getHeight() * 0.24f;
            long downTime = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, yStart, 0);
            decor.dispatchTouchEvent(down);
            down.recycle();

            final int steps = 8;
            for (int i = 1; i <= steps; i++) {
                final int step = i;
                MAIN.postDelayed(() -> {
                    try {
                        float t = step / (float) steps;
                        float y = yStart + (yEnd - yStart) * t;
                        long now = SystemClock.uptimeMillis();
                        MotionEvent mv = MotionEvent.obtain(downTime, now, MotionEvent.ACTION_MOVE, x, y, 0);
                        decor.dispatchTouchEvent(mv);
                        mv.recycle();
                        if (step == steps) {
                            MotionEvent up = MotionEvent.obtain(downTime, now, MotionEvent.ACTION_UP, x, yEnd, 0);
                            decor.dispatchTouchEvent(up);
                            up.recycle();
                        }
                    } catch (Throwable ignored) {}
                }, i * 16L);
            }
        } catch (Throwable ignored) {}
    }
}
