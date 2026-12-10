package com.imbatok.hello;

import android.content.Context;

import com.imbatok.mod.plugin.ImbaTokPlugin;

/**
 * The smallest plugin that does something you can see.
 *
 * It counts the starts of the app in settings of its own and writes the count
 * into the mod's diary, which is where a plugin's output goes: a TikTok
 * repacked from a release has no log anyone is watching.
 *
 * Build it with
 *
 *     python3 -m imbatok.plugin examples/hello
 *
 * and install the .mtp through Settings and privacy -> ImbaTok -> Plugins.
 */
public final class Hello extends ImbaTokPlugin {

    private static final String STARTS = "starts";

    @Override
    public void onStart(Context context) {
        int starts = imbatok().prefs().getInt(STARTS, 0) + 1;
        imbatok().prefs().edit().putInt(STARTS, starts).apply();
        if (imbatok().getBoolean("log_starts", true)) {
            for (int i = 0; i < imbatok().getInt("repeat", 1); i++)
                imbatok().log(imbatok().getInt("style", 0) == 0
                        ? "hello #" + starts
                        : "hello -- this is start number " + starts);
        }

        // Settings of the plugin's own (API 3): they appear in the mod's
        // settings under "Hello" while the plugin is on, and are read back
        // with getBoolean / getInt.
        imbatok().addSettingsSection("Diary");
        imbatok().addSettingsToggle("Log every start", "Writes a line on each launch",
                "log_starts", true);
        imbatok().addSettingsChoice("Style", null, "style",
                new String[] {"Short", "Verbose"}, 0);
        imbatok().addSettingsSlider("Repeat", "Lines per start", "repeat", 1, 5, 1);
    }

    /**
     * Every colour the mod redirects comes through here. This one hands each
     * one straight back, which is what a plugin that does not care about
     * colours should do -- and it is on the drawing path, so it does it
     * without allocating anything.
     */
    @Override
    public int onColour(int colour) {
        return colour;
    }
}
