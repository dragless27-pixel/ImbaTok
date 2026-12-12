package com.imbatok.mod;

import android.app.Activity;
import android.content.Context;

/**
 * Startup crash consent gate removed in ImbaTok 3.0 Studio:
 * local crash capture is enabled quietly by default with zero startup delay,
 * and pending crash reports offer one-tap GitHub reporting only after an actual crash.
 */
final class CrashConsent {
    static final int SECONDS = 0;

    private CrashConsent() {}

    static boolean asked(Context context) {
        return true;
    }

    static void show(final Activity activity, final Runnable then) {
        if (then != null) then.run();
    }

    static void paused(Activity activity) {
    }
}
