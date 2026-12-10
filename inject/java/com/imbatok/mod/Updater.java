package com.imbatok.mod;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.File;
import java.util.Locale;

/**
 * Telling you there is a newer ImbaTok, and putting it on if you say so.
 *
 * `version.json` in the repository says what the latest is and where its apk
 * lives. It is read at startup and every five minutes, exactly as the badges
 * are, so an update announces itself without anybody being told to look.
 *
 * Refusing is remembered for as long as the app is running and no longer: the
 * offer comes back the next time TikTok starts, because a version worth
 * shipping is worth mentioning twice, and it does not come back five minutes
 * later, because that is nagging. Switching the reminders off in the settings
 * silences it for good; the check by hand still works.
 *
 * Nothing installs itself. The apk is fetched only after the button is
 * pressed, and Android asks its own question before anything is installed --
 * the mod cannot and does not answer that one.
 */
public final class Updater {

    private Updater() {}

    private static final String SOURCE =
            "https://api.github.com/repos/dragless27-pixel/ImbaTok/releases/latest";
    private static final String RELEASES_URL =
            "https://github.com/dragless27-pixel/ImbaTok/releases";

    public static final String KEY_REMIND = "update_remind";

    /** Which version the apk sitting in files/ is, so it can be thrown away. */
    private static final String KEY_GOT = "update_got";

    private static final long EVERY = 5 * 60 * 1000L;

    private static volatile String latest;
    private static volatile String where;
    private static volatile String releasePage;
    private static volatile String notes;
    /** Updates have names now: what this one is called, if it is called anything. */
    private static volatile String title;

    /** Refused in this run of the app, so it is not asked again until a restart. */
    private static volatile boolean refused;
    private static volatile boolean started;

    // -------------------------------------------------------------- knowing

    public static synchronized void start(final Context context) {
        if (SOURCE.length() == 0) return;
        if (started) return;
        started = true;
        tidy(context);

        final Handler handler = new Handler(Looper.getMainLooper());
        final Context application = context.getApplicationContext();
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (Watch.here() != null) check(application, false);
                handler.postDelayed(this, EVERY);
            }
        });
    }

    /** Show loading dialog on manual check, query GitHub Releases API, and present result cleanly. */
    public static void check(final Context context, final boolean byHand) {
        final Panel[] loader = new Panel[1];
        if (byHand) {
            new Handler(Looper.getMainLooper()).post(() -> {
                android.app.Activity activity = context instanceof android.app.Activity
                        ? (android.app.Activity) context : Screen.now();
                if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
                Skin skin = Skin.remembered(activity);
                Panel p = Panel.with(activity, skin, Text.UPDATE).compact();
                android.widget.LinearLayout row = new android.widget.LinearLayout(activity);
                row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                int pad = Math.round(8 * activity.getResources().getDisplayMetrics().density);
                row.setPadding(pad, pad, pad, pad);
                android.widget.ProgressBar spinner = new android.widget.ProgressBar(activity);
                int sz = Math.round(28 * activity.getResources().getDisplayMetrics().density);
                android.widget.LinearLayout.LayoutParams sp = new android.widget.LinearLayout.LayoutParams(sz, sz);
                sp.rightMargin = Math.round(14 * activity.getResources().getDisplayMetrics().density);
                row.addView(spinner, sp);
                android.widget.TextView label = new android.widget.TextView(activity);
                label.setText(Local.of("Проверка обновлений на GitHub…"));
                label.setTextColor(skin.text);
                label.setTextSize(15);
                row.addView(label);
                p.view(row);
                p.quiet(Text.CANCEL, null);
                loader[0] = p;
                p.show();
            });
        }
        Net.away("update", new Runnable() {
            @Override
            public void run() {
                int code = -1;
                String json = null;
                java.net.HttpURLConnection conn = null;
                try {
                    java.net.URL url = new java.net.URL(SOURCE);
                    conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(12000);
                    conn.setRequestProperty("Accept", "application/vnd.github+json");
                    conn.setRequestProperty("User-Agent", "ImbaTok-Updater/" + Version.MOD);
                    code = conn.getResponseCode();
                    if (code >= 200 && code < 300) {
                        java.io.InputStream in = conn.getInputStream();
                        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        json = new String(out.toByteArray(), "UTF-8");
                        in.close();
                    }
                } catch (Throwable error) {
                    Diary.note("update fetch: " + error);
                } finally {
                    if (conn != null) try { conn.disconnect(); } catch (Throwable ignored) {}
                }

                final int httpCode = code;
                final String rawJson = json;
                if (byHand) {
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (loader[0] != null) try { loader[0].close(); } catch (Throwable ignored) {}
                    });
                }

                if (httpCode == 404) {
                    if (byHand) {
                        showUpToDate(context);
                    }
                    return;
                }
                if (rawJson == null) {
                    if (byHand) Screen.say(Text.UPDATE_NO_ANSWER);
                    return;
                }
                try {
                    JSONObject root = new JSONObject(rawJson);
                    String tag = root.optString("tag_name", "").trim();
                    if (tag.startsWith("v") || tag.startsWith("V")) tag = tag.substring(1).trim();
                    latest = tag;
                    title = root.optString("name", "").trim();
                    notes = root.optString("body", "").trim();
                    releasePage = root.optString("html_url", RELEASES_URL);
                    where = pickApkAsset(root.optJSONArray("assets"));
                } catch (Throwable error) {
                    Diary.note("update parse: " + error);
                    if (byHand) Screen.say(Text.UPDATE_NO_ANSWER);
                    return;
                }

                if (!newer()) {
                    if (byHand) showUpToDate(context);
                    return;
                }
                if (!byHand && (refused || !remind(context))) return;
                offer(context);
            }
        });
    }

    private static String pickApkAsset(org.json.JSONArray assets) {
        if (assets == null || assets.length() == 0) return "";
        String firstApk = "";
        boolean is64 = Build.SUPPORTED_64_BIT_ABIS != null && Build.SUPPORTED_64_BIT_ABIS.length > 0;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String name = a.optString("name", "").toLowerCase(Locale.ROOT);
            String dl = a.optString("browser_download_url", "");
            if (!name.endsWith(".apk") || dl.length() == 0) continue;
            if (firstApk.length() == 0) firstApk = dl;
            if (!is64 && (name.contains("armeabi-v7a") || name.contains("32"))) return dl;
            if (is64 && (name.contains("arm64") || name.contains("v8a"))) return dl;
        }
        return firstApk;
    }

    private static void showUpToDate(final Context context) {
        new Handler(Looper.getMainLooper()).post(() -> {
            android.app.Activity activity = context instanceof android.app.Activity
                    ? (android.app.Activity) context : Screen.now();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                Screen.say(Text.UPDATE_NONE);
                return;
            }
            Skin skin = Skin.remembered(activity);
            Panel.with(activity, skin, Text.UPDATE)
                    .text(Text.UPDATE_NONE + " (" + Version.MOD + ")")
                    .primary(Local.of("Понятно"), null)
                    .show();
        });
    }

    /** Whether what the repository has is ahead of what is installed. */
    public static boolean newer() {
        return latest != null && latest.length() > 0 && compare(latest, Version.MOD) > 0;
    }

    public static String latest() {
        return latest;
    }

    /**
     * Compare two dotted versions by their numbers.
     *
     * "0.9" is behind "0.15", which a string comparison gets backwards, and
     * getting that backwards means either never offering an update or offering
     * one forever.
     */
    static int compare(String a, String b) {
        if (a == null) return -1;
        if (b == null) return 1;
        String cleanA = a.replaceFirst("^[vV]", "").split("-", 2)[0];
        String cleanB = b.replaceFirst("^[vV]", "").split("-", 2)[0];
        String[] left = cleanA.split("\\."), right = cleanB.split("\\.");
        int most = Math.max(left.length, right.length);
        for (int i = 0; i < most; i++) {
            int one = number(left, i), two = number(right, i);
            if (one != two) return one < two ? -1 : 1;
        }
        return 0;
    }

    private static int number(String[] parts, int at) {
        if (at >= parts.length) return 0;
        try {
            return Integer.parseInt(parts[at].trim());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // --------------------------------------------------------------- asking

    public static boolean remind(Context context) {
        try {
            return prefs(context).getBoolean(KEY_REMIND, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setRemind(Context context, boolean on) {
        try {
            prefs(context).edit().putBoolean(KEY_REMIND, on).apply();
        } catch (Throwable ignored) {
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
    }

    public static void offer(final Context context) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                android.app.Activity activity = context instanceof android.app.Activity
                        ? (android.app.Activity) context : Screen.now();
                if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
                Skin skin = Skin.remembered(activity);
                String heading = "ImbaTok " + latest
                        + (title != null && title.length() > 0 && !title.contains(latest) ? " · " + title : "");
                String changelog = (notes != null && notes.length() > 0)
                        ? notes : Local.of("Новая версия уже доступна на GitHub.");
                Panel p = Panel.with(activity, skin, Text.UPDATE_THERE_IS + " " + heading)
                        .text(changelog);
                if (where != null && where.length() > 0) {
                    p.primary(Local.of("Скачать APK"), () -> fetch(activity));
                    p.quiet(Local.of("Открыть релиз"), () -> openReleasePage(activity));
                } else {
                    p.primary(Local.of("Открыть релиз"), () -> openReleasePage(activity));
                }
                p.quiet(Local.of("Позже"), () -> refused = true);
                p.show();
            }
        });
    }

    static void openReleasePage(Context context) {
        try {
            String target = releasePage != null && releasePage.length() > 0 ? releasePage : RELEASES_URL;
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(target));
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(view);
        } catch (Throwable ignored) {
            Screen.say(Text.NO_BROWSER);
        }
    }

    // ------------------------------------------------------------- fetching

    /** Where the downloaded apk waits. Inside the app's own files, not the card. */
    public static File file(Context context) {
        return new File(context.getFilesDir(), "imbatok/update.apk");
    }

    private static final java.util.concurrent.atomic.AtomicBoolean fetching=new java.util.concurrent.atomic.AtomicBoolean();
    public static void fetch(Context caller) {
        if(!fetching.compareAndSet(false,true))return;
        final Context context=caller.getApplicationContext();
        final String url=where;
        final File apk = file(context);
        final DownloadTasks.Control control=DownloadTasks.begin("update",Local.of("Обновление ImbaTok"),Local.of("Мод"),()->fetch(context));
        Net.away("update apk", new Runnable() {
            @Override
            public void run() {
                boolean downloaded=false;
                try {
                Screen.progress("update",Text.UPDATE_GETTING, 0);
                boolean done = Net.download(url, apk, new Net.Along() {
                    @Override
                    public void at(int percent, long got, long total) {
                        DownloadTasks.progress("update",percent);Screen.progress("update",Text.UPDATE_GETTING, percent);
                    }
                },control);
                if (!done) {
                    if(!control.cancelled())Screen.say(Text.UPDATE_FAILED);
                    apk.delete();
                    return;
                }
                downloaded=true;
                try {
                    context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE)
                            .edit().putString(KEY_GOT, latest()).apply();
                } catch (Throwable ignored) {
                }
                install(context);
                } finally {fetching.set(false);DownloadTasks.finish("update",downloaded);if(downloaded)Screen.progressDone("update");else Screen.progressGone("update");}
            }
        });
    }

    /**
     * Hand the apk to Android, which asks its own questions.
     *
     * Before it will ask them at all, the person has to have allowed this app
     * to install others -- a switch in the system settings that only they can
     * turn. If it is off, that screen is opened instead, and the install is
     * offered again from the mod's settings afterwards.
     */
    public static void install(final Context context) {
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= 26
                            && !context.getPackageManager().canRequestPackageInstalls()) {
                        // Asking for the permission means leaving the app, and
                        // what used to happen is that coming back forgot the
                        // whole thing: the apk sat on disk, downloaded, and
                        // nothing ever offered to put it on again. So this
                        // remembers that an install was underway, and the
                        // first screen that comes up afterwards picks it up.
                        waitingOnPermission = true;
                        Screen.say(Text.UPDATE_ALLOW);
                        Intent allow = new Intent(
                                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + context.getPackageName()));
                        allow.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        context.startActivity(allow);
                        return;
                    }
                    waitingOnPermission = false;

                    Uri apk = ImbaTokProvider.share(context, file(context));
                    if (apk == null) {
                        Screen.say(Text.UPDATE_FAILED);
                        return;
                    }
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(apk, "application/vnd.android.package-archive");
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    context.startActivity(intent);
                } catch (Throwable error) {
                    Diary.note("install: " + error);
                    Screen.say(Text.UPDATE_FAILED);
                }
            }
        });
    }

    /** Set while the person is away granting the permission the install needs. */
    private static volatile boolean waitingOnPermission;

    /**
     * A screen came up. If an install was interrupted to ask for permission
     * and the permission is now there, carry on with it.
     *
     * Called for every screen of the app, so it answers in two comparisons
     * unless something is actually waiting.
     */
    public static void resumed(Context context) {
        if (!waitingOnPermission) return;
        try {
            if (Build.VERSION.SDK_INT >= 26
                    && !context.getPackageManager().canRequestPackageInstalls()) {
                return;  // still not granted; it can stay pending
            }
            if (!waiting(context)) {
                waitingOnPermission = false;
                return;
            }
            waitingOnPermission = false;
            Diary.note("install: the permission is there, carrying on");
            install(context);
        } catch (Throwable error) {
            Diary.note("install: " + error);
        }
    }

    /** Whether an apk is already waiting, so the settings can offer to put it on. */
    public static boolean waiting(Context context) {
        File apk = file(context);
        return apk.isFile() && apk.length() > 0 && ahead(context);
    }

    /** The version of the waiting apk, as it was when it came down. */
    private static String got(Context context) {
        try {
            return context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_GOT, "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean ahead(Context context) {
        String which = got(context);
        return which.length() > 0 && compare(which, Version.MOD) > 0;
    }

    /**
     * Throw away an update that has already been installed.
     *
     * It is a third of a gigabyte inside the app's own files. Nothing ever
     * deleted it, so it sat there for good and the settings went on offering
     * to install the version that was already running.
     */
    static void tidy(Context context) {
        try {
            File apk = file(context);
            if (!apk.isFile()) return;
            if (ahead(context)) return;
            if (apk.delete()) Diary.note("update: the old download is gone");
            context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE)
                    .edit().remove(KEY_GOT).apply();
        } catch (Throwable error) {
            Diary.note("update: " + error);
        }
    }
}
