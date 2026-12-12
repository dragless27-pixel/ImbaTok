package com.imbatok.mod;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.util.HashMap;
import java.util.Map;

/**
 * Which adaptive icon the app wears.
 *
 * Enables the chosen activity-alias first and disables all others using DONT_KILL_APP
 * so the launcher updates immediately without crashes or duplicate icons.
 */
public final class Launcher {

    private Launcher() {}

    public static final String KEY = "icon";

    /** Classic adaptive icon is both the default look and key index 0 in Shots. */
    public static final String DEFAULT = "classic";

    static final String CLASSIC = "classic";
    static final String[] LEGACY = {};

    private static volatile String cachedChosen;

    public static String[] all() {
        if (indexOf(DEFAULT) >= 0) return Shots.KEYS.clone();
        String[] out = new String[Shots.KEYS.length + 1];
        out[0] = DEFAULT;
        System.arraycopy(Shots.KEYS, 0, out, 1, Shots.KEYS.length);
        return out;
    }

    static boolean legacy(String which) {
        return false;
    }

    static String[] shown() {
        return all();
    }

    static void settle(Context context) {
        // Migrate removed keys ("classic", legacy keys) cleanly back to DEFAULT
        try {
            SharedPreferences prefs = context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
            String cur = prefs.getString(KEY, DEFAULT);
            if (!DEFAULT.equals(cur) && indexOf(cur) < 0) {
                choose(context, DEFAULT);
            }
        } catch (Throwable ignored) { }
    }

    static boolean legacyOffered() {
        return false;
    }

    public static String nameOf(String which) {
        int at = indexOf(which);
        return at < 0 ? Text.ICON_DEFAULT : Local.of(Shots.LABELS[at]);
    }

    public static String chosen() {
        String known = cachedChosen;
        if (known != null) return known;
        SharedPreferences prefs = prefs();
        if (prefs == null) return DEFAULT;
        String which = prefs.getString(KEY, DEFAULT);
        String valid = indexOf(which) < 0 ? DEFAULT : which;
        cachedChosen = valid;
        return valid;
    }

    public static void route(android.content.Intent intent) {
        try {
            ComponentName wanted = intent == null ? null : intent.getComponent();
            if (wanted == null || !Shots.DEFAULT.equals(wanted.getClassName())) return;
            String cur = chosen();
            if (DEFAULT.equals(cur)) return;
            int at = indexOf(cur);
            if (at < 0 || at >= Shots.COMPONENTS.length) return;
            intent.setComponent(new ComponentName(wanted.getPackageName(), Shots.COMPONENTS[at]));
        } catch (Throwable ignored) { }
    }

    public static void choose(Context context, String which) {
        if (context == null) return;
        if (indexOf(which) < 0) which = DEFAULT;
        try {
            PackageManager packages = context.getPackageManager();
            String self = context.getPackageName();

            // Enable target component FIRST so launcher never sees 0 enabled launcher entries
            if (DEFAULT.equals(which)) {
                set(packages, self, Shots.DEFAULT, true);
                for (int i = 0; i < Shots.COMPONENTS.length; i++) {
                    set(packages, self, Shots.COMPONENTS[i], false);
                }
            } else {
                int targetIdx = indexOf(which);
                if (targetIdx >= 0) set(packages, self, Shots.COMPONENTS[targetIdx], true);
                set(packages, self, Shots.DEFAULT, false);
                for (int i = 0; i < Shots.COMPONENTS.length; i++) {
                    if (!Shots.KEYS[i].equals(which)) {
                        set(packages, self, Shots.COMPONENTS[i], false);
                    }
                }
            }

            cachedChosen = which;
            SharedPreferences prefs = prefs();
            if (prefs != null) prefs.edit().putString(KEY, which).apply();
            Diary.note("icon: " + (DEFAULT.equals(which) ? "default" : which));
        } catch (Throwable error) {
            Diary.note("icon: " + error);
        }
    }

    private static void set(PackageManager packages, String self, String component, boolean on) {
        try {
            ComponentName cn = new ComponentName(self, component);
            int targetState = on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            if (packages.getComponentEnabledSetting(cn) != targetState) {
                packages.setComponentEnabledSetting(cn, targetState, PackageManager.DONT_KILL_APP);
            }
        } catch (Throwable ignored) { }
    }

    public static Bitmap preview(String which) {
        int at = indexOf(which);
        String[] png = at < 0 ? Shots.DEFAULT_PNG : Shots.PNG[at];
        if (which == null) return null;
        synchronized (drawn) {
            Bitmap known = drawn.get(which);
            if (known != null) return known;
            try {
                StringBuilder whole = new StringBuilder();
                for (String piece : png) whole.append(piece);
                byte[] raw = Base64.decode(whole.toString(), Base64.DEFAULT);
                Bitmap bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                if (bitmap != null) drawn.put(which, bitmap);
                return bitmap;
            } catch (Throwable error) {
                Diary.note("icon: " + error);
                return null;
            }
        }
    }

    private static final Map<String, Bitmap> drawn = new HashMap<String, Bitmap>();

    private static int indexOf(String which) {
        if (which == null) return -1;
        for (int i = 0; i < Shots.KEYS.length; i++) {
            if (Shots.KEYS[i].equals(which)) return i;
        }
        return -1;
    }

    private static SharedPreferences prefs() {
        Context context = ImbaTok.context();
        if (context == null) return null;
        return context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
    }
}
