package com.imbatok.mod;

import android.app.Activity;
import android.view.View;
import android.widget.EditText;

import com.imbatok.mod.textanim.Main;

/**
 * Typing animation engine built into ImbaTok. The preference key remains typing_anim;
 * detailed animation parameters live in its dedicated settings panel.
 * one (typing_anim); everything else is the animation's own settings screen.
 *
 * Fields are picked up when the focus comes to them, never by walking the screen.
 */
public final class TextAnim {

    private TextAnim() {}

    private static Main main;

    static boolean on() {
        return !Version.LITE && TypingAnim.on(TypingAnim.ON);
    }

    private static Main main() {
        if (main == null) {
            main = new Main();
            main.onStart();
        }
        return main;
    }

    static void resumed(Activity activity) {
        if (!on()) return;
        try {
            Main plugin = main();
            Main.enabled = true;
            plugin.onActivityResumed(activity);
            View focused = activity.getCurrentFocus();
            if (focused instanceof EditText) plugin.onView(focused);
        } catch (Throwable error) {
            Diary.note("text animation: " + error);
        }
    }

    static void destroyed(Activity activity) {
        if (main == null) return;
        try { main.onActivityDestroyed(activity); } catch (Throwable ignored) {}
    }

    /** The switch in the settings: off lets go of every field at once. */
    static void set(boolean on) {
        TypingAnim.set(TypingAnim.ON, on);
        Main.enabled = on;
        if (main == null) return;
        // the same instance throughout: the focus watchers already on screens belong to it
        try { if (on) main.onStart(); else main.onStop(); } catch (Throwable ignored) {}
    }

    public static int pageColor(android.content.Context c) {
        return Design.pageColour(c);
    }

    public static int cardColor(android.content.Context c) {
        return Design.cardColour(c);
    }

    public static int textColor(android.content.Context c) {
        return Skin.forSettings(c).text;
    }

    public static int accentColor() {
        return Accent.colour();
    }

    static boolean openSettings(Activity activity) {
        try {
            return main().onOpenSettings(activity);
        } catch (Throwable error) {
            Diary.note("text animation settings: " + error);
            return false;
        }
    }
}
