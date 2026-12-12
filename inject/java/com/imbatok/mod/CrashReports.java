package com.imbatok.mod;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Local crash capture and GitHub reporting for ImbaTok 3.0 Studio.
 *
 * Captures uncaught exceptions locally (with device specs, UI style, memory, threads,
 * and recent diary lines). Supports optional background auto-upload via user/CI webhook
 * or GitHub Issues API token, and always provides zero-config 1-tap GitHub Issue creation
 * with full Markdown stack trace copied to clipboard.
 */
final class CrashReports {
    static final String KEY = "crash_reports";
    static final String ASKED = "crash_consent_v1";
    static final String KEY_WEBHOOK = "crash_webhook_url";
    static final String KEY_GH_TOKEN = "crash_gh_token";
    static final String GITHUB_REPO = "dragless27-pixel/ImbaTok";

    private static final AtomicBoolean capturing = new AtomicBoolean();
    private static final AtomicBoolean sending = new AtomicBoolean();
    private static final long started = System.currentTimeMillis();
    private static final int PAYLOAD_LIMIT = 32000;
    private static final int FIELD_LIMIT = 140;
    private static final int MAX_FILES = 10;

    private static boolean installed;
    private static boolean promptedThisLaunch;
    private static Context app;

    private CrashReports() {}

    static boolean enabled(Context c) {
        if (c == null) return true;
        return c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true);
    }

    static String getWebhook(Context c) {
        String custom = "";
        if (c != null) {
            custom = c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).getString(KEY_WEBHOOK, "");
        }
        return custom != null && custom.trim().length() > 0 ? custom.trim() : BuildInfo.CRASH_WEBHOOK;
    }

    static void setWebhook(Context c, String url) {
        if (c == null) return;
        c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_WEBHOOK, url == null ? "" : url.trim()).apply();
    }

    static String getToken(Context c) {
        String custom = "";
        if (c != null) {
            custom = c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).getString(KEY_GH_TOKEN, "");
        }
        return custom != null && custom.trim().length() > 0 ? custom.trim() : BuildInfo.CRASH_GH_TOKEN;
    }

    static void setToken(Context c, String token) {
        if (c == null) return;
        c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_GH_TOKEN, token == null ? "" : token.trim()).apply();
    }

    static synchronized void start(Context c) {
        if (c == null) return;
        app = c.getApplicationContext();
        if (installed) return;
        installed = true;
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                if (capturing.compareAndSet(false, true) && enabled(app)) {
                    save(error);
                }
            } catch (Throwable ignored) {
            } finally {
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(10);
                }
            }
        });
        flush();
    }

    private static File directory(Context c) {
        Context base = c != null ? c : app;
        return base == null ? null : new File(base.getFilesDir(), "imbatok-crashes");
    }

    private static String payload(JSONObject body, String trace) throws Exception {
        body.put("stack", trace);
        String encoded = body.toString();
        if (encoded.getBytes("UTF-8").length <= PAYLOAD_LIMIT) return encoded;
        String trimmed = trace;
        while (trimmed.length() > 0) {
            int cut = trimmed.lastIndexOf('\n');
            if (cut < 0) break;
            trimmed = trimmed.substring(0, cut);
            encoded = body.put("stack", trimmed).toString();
            if (encoded.getBytes("UTF-8").length <= PAYLOAD_LIMIT) return encoded;
        }
        return body.put("stack", "stack omitted: report exceeded size cap").toString();
    }

    static File save(Throwable error) throws Exception {
        return saveWithFlag(error, true);
    }

    private static File saveWithFlag(Throwable error, boolean fatal) throws Exception {
        File dir = directory(app != null ? app : ImbaTok.context());
        if (dir == null || (!dir.exists() && !dir.mkdirs())) return null;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".json"));
        if (files != null && files.length >= MAX_FILES) {
            Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (int i = 0; i <= files.length - MAX_FILES; i++) files[i].delete();
        }

        Thread dying = Thread.currentThread();
        Throwable root = error;
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        for (int depth = 0; root != null && root.getCause() != null && depth < 6 && seen.add(root); depth++) {
            root = root.getCause();
        }
        final Throwable thrown = error;
        String excType = truncate(root == null ? "java.lang.Throwable" : root.getClass().getName());
        String excMsg = truncate(root != null && root.getMessage() != null ? root.getMessage() : "").replace('\n', ' ');
        String excSite = truncate(site(root != null ? root : thrown)).replace('\n', ' ');

        JSONObject body = new JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("modVersion", Version.MOD)
                .put("tiktokVersion", Version.TIKTOK)
                .put("uiStyle", Design.key())
                .put("sdk", android.os.Build.VERSION.SDK_INT)
                .put("androidRelease", truncate(android.os.Build.VERSION.RELEASE))
                .put("device", truncate(android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL))
                .put("time", System.currentTimeMillis())
                .put("fatal", fatal)
                .put("exceptionType", excType)
                .put("message", excMsg)
                .put("site", excSite)
                .put("prompted", !fatal)
                .put("sent", false);

        StringBuilder trace = new StringBuilder();
        Set<Throwable> walked = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        for (int depth = 0; error != null && depth < 6 && walked.add(error); depth++, error = error.getCause()) {
            trace.append(error.getClass().getName());
            String detail = error.getMessage();
            if (detail != null) trace.append(": ").append(detail.replace('\n', ' '));
            trace.append('\n');
            StackTraceElement[] frames = error.getStackTrace();
            for (int i = 0; i < Math.min(54, frames.length); i++) {
                trace.append("  at ").append(frames[i]).append('\n');
            }
        }

        JSONObject meta = new JSONObject();
        JSONObject crash = new JSONObject()
                .put("type", excType)
                .put("message", excMsg)
                .put("thread", truncate(dying.getName()))
                .put("threadId", dying.getId())
                .put("threadState", String.valueOf(dying.getState()))
                .put("androidRelease", truncate(android.os.Build.VERSION.RELEASE))
                .put("fatal", fatal)
                .put("site", excSite);
        JSONObject device = new JSONObject()
                .put("manufacturer", truncate(android.os.Build.MANUFACTURER))
                .put("brand", truncate(android.os.Build.BRAND))
                .put("model", truncate(android.os.Build.MODEL))
                .put("device", truncate(android.os.Build.DEVICE))
                .put("hardware", truncate(android.os.Build.HARDWARE))
                .put("abis", joins(android.os.Build.SUPPORTED_ABIS));
        long[] ramInfo = ram();
        JSONObject memory = new JSONObject()
                .put("javaHeapMb", megabytes(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()))
                .put("javaHeapMaxMb", megabytes(Runtime.getRuntime().maxMemory()))
                .put("nativeHeapMb", megabytes(nativeHeap()))
                .put("freeMb", megabytes(ramInfo[0]))
                .put("totalMb", megabytes(ramInfo[1]))
                .put("lowMemory", lowMemory())
                .put("storageFreeMb", megabytes(freeStorage()))
                .put("uptimeSeconds", (System.currentTimeMillis() - started) / 1000L);
        meta.put("crash", crash);
        meta.put("device", device);
        meta.put("memory", memory);
        meta.put("mod", new JSONObject().put("version", Version.MOD).put("tiktok", Version.TIKTOK).put("uiStyle", Design.key()));
        meta.put("threads", threads());

        JSONArray diaryTail = new JSONArray();
        try {
            List<String> lines = Diary.lines();
            int start = Math.max(0, lines.size() - 25);
            for (int i = start; i < lines.size(); i++) {
                diaryTail.put(truncate(lines.get(i)));
            }
        } catch (Throwable ignored) {}
        body.put("diaryTail", diaryTail);
        body.put("meta", meta);

        String encoded = payload(body, trace.toString());
        File outFile = new File(dir, body.getString("id") + ".json");
        try (FileOutputStream out = new FileOutputStream(outFile)) {
            out.write(encoded.getBytes("UTF-8"));
            out.getFD().sync();
        }
        return outFile;
    }

    static File createTestReport(Context c) {
        if (c != null) app = c.getApplicationContext();
        try {
            RuntimeException synthetic = new RuntimeException("ImbaTok 3.0 Studio synthetic crash verification report");
            return saveWithFlag(synthetic, false);
        } catch (Throwable error) {
            Diary.note("crash test: " + error);
            return null;
        }
    }

    private static String site(Throwable error) {
        try {
            StackTraceElement[] frames = error == null ? null : error.getStackTrace();
            if (frames == null || frames.length == 0) return "";
            for (StackTraceElement frame : frames) {
                String type = frame.getClassName();
                if (!type.startsWith("android.") && !type.startsWith("java.")
                        && !type.startsWith("com.android.") && !type.startsWith("dalvik.")
                        && !type.startsWith("libcore.")) {
                    return frame.toString();
                }
            }
            return frames[0].toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static JSONArray threads() {
        JSONArray out = new JSONArray();
        try {
            Map<Thread, StackTraceElement[]> all = Thread.getAllStackTraces();
            int taken = 0;
            for (Map.Entry<Thread, StackTraceElement[]> entry : all.entrySet()) {
                if (taken >= 10) break;
                taken++;
                Thread thread = entry.getKey();
                JSONObject row = new JSONObject()
                        .put("name", truncate(thread.getName()))
                        .put("state", String.valueOf(thread.getState()))
                        .put("daemon", thread.isDaemon());
                StringBuilder stack = new StringBuilder();
                StackTraceElement[] frames = entry.getValue();
                for (int i = 0; i < Math.min(20, frames.length); i++) {
                    if (i > 0) stack.append('\n');
                    stack.append(frames[i]);
                }
                row.put("stack", truncate(stack.toString()));
                out.put(row);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static String truncate(String value) {
        if (value == null || value.isEmpty()) return "";
        return value.length() > FIELD_LIMIT ? value.substring(0, FIELD_LIMIT) : value;
    }

    private static String joins(String[] values) {
        if (values == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) out.append(',');
            out.append(values[i]);
        }
        return truncate(out.toString());
    }

    private static long megabytes(long bytes) { return bytes / 1048576L; }

    private static long[] ram() {
        try {
            android.app.ActivityManager manager = manager();
            if (manager == null) return new long[3];
            android.app.ActivityManager.MemoryInfo info = new android.app.ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            return new long[]{info.availMem, info.totalMem, info.threshold};
        } catch (Throwable ignored) {
            return new long[3];
        }
    }

    private static long nativeHeap() {
        try { return android.os.Debug.getNativeHeapAllocatedSize(); } catch (Throwable ignored) { return 0; }
    }

    private static android.app.ActivityManager manager() {
        try { return (android.app.ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE); } catch (Throwable ignored) { return null; }
    }

    private static boolean lowMemory() {
        try {
            android.app.ActivityManager manager = manager();
            return manager != null && manager.isLowRamDevice();
        } catch (Throwable ignored) { return false; }
    }

    private static long freeStorage() {
        try { return app.getFilesDir().getUsableSpace(); } catch (Throwable ignored) { return 0; }
    }

    static List<File> listReports(Context c) {
        File dir = directory(c);
        List<File> list = new ArrayList<File>();
        if (dir == null || !dir.isDirectory()) return list;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".json"));
        if (files == null) return list;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : files) list.add(f);
        return list;
    }

    static int pendingCount(Context c) {
        int count = 0;
        for (File f : listReports(c)) {
            JSONObject obj = readJson(f);
            if (obj != null && !obj.optBoolean("sent", false)) count++;
        }
        return count;
    }

    static JSONObject readJson(File f) {
        if (f == null || !f.isFile() || f.length() > PAYLOAD_LIMIT * 2) return null;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            byte[] bytes = new byte[(int) f.length()];
            in.readFully(bytes);
            return new JSONObject(new String(bytes, "UTF-8"));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void writeJson(File f, JSONObject obj) {
        if (f == null || obj == null) return;
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(obj.toString().getBytes("UTF-8"));
        } catch (Throwable ignored) {}
    }

    static String readSummary(File f) {
        JSONObject obj = readJson(f);
        if (obj == null) return f == null ? "" : f.getName();
        String type = obj.optString("exceptionType", "");
        if (type.isEmpty()) {
            JSONObject meta = obj.optJSONObject("meta");
            JSONObject crash = meta == null ? null : meta.optJSONObject("crash");
            if (crash != null) type = crash.optString("type", "Throwable");
        }
        int dot = type.lastIndexOf('.');
        String shortType = dot >= 0 ? type.substring(dot + 1) : type;
        String site = obj.optString("site", "");
        String timeStr = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
                .format(new Date(obj.optLong("time", f.lastModified())));
        boolean sent = obj.optBoolean("sent", false);
        return timeStr + " · " + shortType + (site.isEmpty() ? "" : " · " + site) + (sent ? " ✓" : "");
    }

    static String formatMarkdown(File f) {
        JSONObject obj = readJson(f);
        if (obj == null) return "";
        String modVer = obj.optString("modVersion", Version.MOD);
        String ttVer = obj.optString("tiktokVersion", Version.TIKTOK);
        String style = obj.optString("uiStyle", Design.key());
        String device = obj.optString("device", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
        String rel = obj.optString("androidRelease", android.os.Build.VERSION.RELEASE);
        int sdk = obj.optInt("sdk", android.os.Build.VERSION.SDK_INT);
        String type = obj.optString("exceptionType", "Throwable");
        String msg = obj.optString("message", "");
        String site = obj.optString("site", "");
        String stack = obj.optString("stack", "");

        StringBuilder md = new StringBuilder();
        md.append("## Информация о среде\n");
        md.append("- **ImbaTok:** ").append(modVer).append("\n");
        md.append("- **TikTok:** ").append(ttVer).append("\n");
        md.append("- **Стиль UI:** ").append(style).append("\n");
        md.append("- **Устройство:** ").append(device).append(" (Android ").append(rel).append(", SDK ").append(sdk).append(")\n");

        JSONObject meta = obj.optJSONObject("meta");
        JSONObject mem = meta == null ? null : meta.optJSONObject("memory");
        if (mem != null) {
            md.append("- **Память:** Heap ").append(mem.optLong("javaHeapMb")).append("/")
                    .append(mem.optLong("javaHeapMaxMb")).append(" MB, RAM free ")
                    .append(mem.optLong("freeMb")).append("/").append(mem.optLong("totalMb"))
                    .append(" MB, uptime ").append(mem.optLong("uptimeSeconds")).append("s\n");
        }
        md.append("\n## Причина сбоя\n");
        md.append("- **Исключение:** `").append(type).append("`\n");
        if (!msg.isEmpty()) md.append("- **Сообщение:** ").append(msg).append("\n");
        if (!site.isEmpty()) md.append("- **Место:** `").append(site).append("`\n");
        md.append("\n## Стек вызовов\n```text\n").append(stack).append("\n```\n");

        JSONArray diary = obj.optJSONArray("diaryTail");
        if (diary != null && diary.length() > 0) {
            md.append("\n## Журнал работы (последние события)\n```text\n");
            for (int i = 0; i < diary.length(); i++) {
                md.append(diary.optString(i)).append('\n');
            }
            md.append("```\n");
        }
        return md.toString();
    }

    static void copyToClipboard(Context c, String text) {
        if (c == null || text == null) return;
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ImbaTok Crash Report", text));
            }
        } catch (Throwable ignored) {}
    }

    static void openGitHubIssue(Context c, File f) {
        if (c == null || f == null) return;
        JSONObject obj = readJson(f);
        String fullMd = formatMarkdown(f);
        copyToClipboard(c, fullMd);
        String type = obj == null ? "Crash" : obj.optString("exceptionType", "Crash");
        int dot = type.lastIndexOf('.');
        String shortType = dot >= 0 ? type.substring(dot + 1) : type;
        String site = obj == null ? "" : obj.optString("site", "");
        String title = "[Crash] " + shortType + (site.isEmpty() ? "" : " at " + site);
        if (title.length() > 110) title = title.substring(0, 110);

        String urlBody = fullMd;
        if (urlBody.length() > 4200) {
            urlBody = urlBody.substring(0, 4200) + "\n\n... (полный стек скопирован в буфер обмена — вставьте при необходимости)";
        }
        try {
            String url = "https://github.com/" + GITHUB_REPO + "/issues/new?labels=crash&title="
                    + URLEncoder.encode(title, "UTF-8")
                    + "&body=" + URLEncoder.encode(urlBody, "UTF-8");
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            if (!(c instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(intent);
            Toast.makeText(c, Local.of("Полный краш-лог скопирован — откроется форма GitHub Issue"), Toast.LENGTH_LONG).show();
        } catch (Throwable error) {
            Toast.makeText(c, Local.of("Лог скопирован в буфер обмена"), Toast.LENGTH_SHORT).show();
            Diary.note("github issue open: " + error);
        }
    }

    static void sendNow(final Context c, final File f, final Runnable onDone) {
        if (c == null || f == null) return;
        String webhook = getWebhook(c);
        String token = getToken(c);
        boolean hasAuto = (webhook != null && webhook.startsWith("https://")) || (token != null && !token.isEmpty());
        if (!hasAuto) {
            openGitHubIssue(c, f);
            if (onDone != null) onDone.run();
            return;
        }
        Net.away("crash-send-one", () -> {
            boolean ok = uploadSingle(c, f, webhook, token);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (!ok) {
                    openGitHubIssue(c, f);
                } else {
                    Toast.makeText(c, Local.of("Отчёт отправлен в GitHub"), Toast.LENGTH_SHORT).show();
                }
                if (onDone != null) onDone.run();
            });
        });
    }

    private static boolean uploadSingle(Context c, File f, String webhook, String token) {
        JSONObject obj = readJson(f);
        if (obj == null) return false;
        if (webhook != null && webhook.startsWith("https://")) {
            String answer = Net.post(webhook, obj.toString());
            if (answer != null) {
                try { obj.put("sent", true); obj.put("prompted", true); } catch (Throwable ignored) {}
                writeJson(f, obj);
                return true;
            }
        }
        if (token != null && !token.isEmpty()) {
            if (postGitHubIssue(token, obj, formatMarkdown(f))) {
                try { obj.put("sent", true); obj.put("prompted", true); } catch (Throwable ignored) {}
                writeJson(f, obj);
                return true;
            }
        }
        return false;
    }

    private static boolean postGitHubIssue(String token, JSONObject obj, String bodyText) {
        HttpURLConnection conn = null;
        try {
            String type = obj.optString("exceptionType", "Crash");
            int dot = type.lastIndexOf('.');
            String shortType = dot >= 0 ? type.substring(dot + 1) : type;
            String site = obj.optString("site", "");
            String title = "[Auto-Crash] " + shortType + (site.isEmpty() ? "" : " at " + site);
            if (title.length() > 110) title = title.substring(0, 110);

            JSONObject issue = new JSONObject();
            issue.put("title", title);
            issue.put("body", bodyText);
            issue.put("labels", new JSONArray().put("crash").put("auto-report"));

            URL url = new URL("https://api.github.com/repos/" + GITHUB_REPO + "/issues");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Authorization", "Bearer " + token);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("User-Agent", "ImbaTok");

            byte[] payload = issue.toString().getBytes("UTF-8");
            conn.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(payload);
            }
            int code = conn.getResponseCode();
            if (code == 200 || code == 201) return true;
            InputStream err = conn.getErrorStream();
            if (err != null) {
                ByteArrayOutputStream sink = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                int n;
                while ((n = err.read(buf)) > 0) sink.write(buf, 0, n);
                err.close();
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    static void flush() {
        if (app == null || !enabled(app) || !sending.compareAndSet(false, true)) return;
        final String webhook = getWebhook(app);
        final String token = getToken(app);
        if ((webhook == null || !webhook.startsWith("https://")) && (token == null || token.isEmpty())) {
            sending.set(false);
            return;
        }
        Net.away("crash-reports", () -> {
            try {
                for (File file : listReports(app)) {
                    if (!enabled(app)) return;
                    JSONObject obj = readJson(file);
                    if (obj == null) { file.delete(); continue; }
                    if (obj.optBoolean("sent", false)) continue;
                    if (!uploadSingle(app, file, webhook, token)) break;
                }
            } catch (Throwable ignored) {
            } finally {
                sending.set(false);
            }
        });
    }

    static void maybePromptPending(final Activity activity) {
        if (activity == null || promptedThisLaunch || activity.isFinishing() || activity.isDestroyed()) return;
        File newest = null;
        for (File f : listReports(activity)) {
            JSONObject obj = readJson(f);
            if (obj != null && !obj.optBoolean("sent", false) && !obj.optBoolean("prompted", false)) {
                newest = f;
                try {
                    obj.put("prompted", true);
                    writeJson(f, obj);
                } catch (Throwable ignored) {}
                break;
            }
        }
        if (newest == null) return;
        promptedThisLaunch = true;
        final File target = newest;
        Skin skin = Skin.remembered(activity);
        String summary = readSummary(target);
        Panel.with(activity, skin, Local.of("Произошёл сбой ImbaTok"))
                .subtitle(summary)
                .text(Local.of("Сохранён подробный стек вызовов, информация об устройстве и журнал работы. Вы можете отправить отчёт напрямую в GitHub проекта."))
                .primary(Local.of("Отправить в GitHub"), () -> openGitHubIssue(activity, target))
                .keepOpen(Local.of("Скопировать лог"), () -> {
                    copyToClipboard(activity, formatMarkdown(target));
                    Toast.makeText(activity, Local.of("Краш-лог скопирован"), Toast.LENGTH_SHORT).show();
                })
                .quiet(Local.of("Закрыть"), null)
                .show();
    }

    static void clearAll(Context c) {
        File dir = directory(c);
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) f.delete();
    }

    static void set(Context c, boolean on) {
        if (c == null) return;
        c.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY, on).putBoolean(ASKED, true).apply();
        if (on) flush();
        else clearAll(c);
    }
}
