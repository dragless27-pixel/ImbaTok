package com.imbatok.mod;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Free Live UI Editor ("Свободный редактор") for ImbaTok 3.0 Studio.
 *
 * Works live on BOTH TikTok screens AND ImbaTok screens. Every tapped element can be
 * reshaped (rect, rounded, per-corner radii, pill, circle, squircle, cookie, clover, burst),
 * resized (independent scale X/Y, exact dp width/height, padding, rotation, visibility),
 * turned into customizable optical Liquid Glass, recolored with solid/gradient fills,
 * typography-tuned, cloned to siblings, saved into presets, or exported as JSON.
 */
public final class ViewEditor {

    private ViewEditor() {}

    static final String PREF = "ui_editor_rules";
    static final String PREF_PRESETS = "ui_editor_presets";

    private static final int BASE = 0x7e0c03B0;
    private static final int PRIOR = 0x7e0c03B1;
    private static final int ONCE = 0x7e0c03B2;
    private static final int TEXT_WAS = 0x7e0c03B3;
    private static final int FILL_DONE = 0x7e0c03B4;
    private static final int ICON_DONE = 0x7e0c03B5;
    private static final int CLIPPED = 0x7e0c03B6;
    private static final int ORIG_BG = 0x7e0c03B7;
    private static final int ORIG_OUTLINE = 0x7e0c03B8;
    private static final int ORIG_LP = 0x7e0c03B9;
    private static final int ORIG_PAD = 0x7e0c03BA;
    private static final int ORIG_TEXT = 0x7e0c03BB;
    private static final int ORIG_MISC = 0x7e0c03BC;
    static final int EDITOR_TAG = 0x7e0c03BF;

    static final int SHAPE_DEFAULT = 0, SHAPE_RECT = 1, SHAPE_ROUNDED = 2, SHAPE_PILL = 3,
            SHAPE_CIRCLE = 4, SHAPE_SQUIRCLE = 5, SHAPE_COOKIE = 6, SHAPE_CLOVER = 7, SHAPE_BURST = 8;

    static final String[] SHAPE_NAMES = {
            "Авто", "Прямоуг.", "Скругл.", "Капсула", "Круг", "Сквиркл", "Печенье", "Клевер", "Вспышка"
    };

    static final int VIS_VISIBLE = 0, VIS_INVISIBLE = 1, VIS_GONE = 2;

    static final int PICK = 0, MOVE = 1, USE = 2;

    static final class Rule {
        final String key, lead;
        String label = "";

        // Position & Size
        float dx, dy;
        float scaleX = 1f, scaleY = 1f;
        float widthDp = -1f, heightDp = -1f;
        float rotation = 0f;
        float paddingDp = -1f;
        int visibility = VIS_VISIBLE;

        // Shape & Elevation
        int shape = SHAPE_DEFAULT;
        float cornerRadius = -1f;
        float cornerTL = -1f, cornerTR = -1f, cornerBL = -1f, cornerBR = -1f;
        float strokeWidth = 0f;
        Integer strokeColor;
        float elevation = -1f;

        // Liquid Glass
        boolean glassEnabled = false;
        float glassBlur = 1.0f;
        float glassRefract = 1.0f;
        float glassDispersion = 1.0f;
        float glassSpecular = 1.0f;
        float glassTint = 0.28f;

        // Colors & Typography
        Integer fill, fillEnd;
        int gradientAngle = 0;
        Integer text, icon;
        float alpha = 1.0f;
        float textSizeSp = -1f;
        int textBold = 0; // 0=default, 1=bold, 2=normal
        float letterSpacing = Float.NaN;

        Rule(String key, String lead) {
            this.key = key;
            this.lead = lead;
        }

        boolean empty() {
            return dx == 0f && dy == 0f
                    && scaleX == 1f && scaleY == 1f
                    && widthDp < 0f && heightDp < 0f
                    && rotation == 0f && paddingDp < 0f
                    && visibility == VIS_VISIBLE
                    && shape == SHAPE_DEFAULT
                    && cornerRadius < 0f && cornerTL < 0f && cornerTR < 0f && cornerBL < 0f && cornerBR < 0f
                    && strokeWidth <= 0f && strokeColor == null && elevation < 0f
                    && !glassEnabled
                    && fill == null && fillEnd == null
                    && text == null && icon == null
                    && Math.abs(alpha - 1f) < 0.01f
                    && textSizeSp < 0f && textBold == 0 && Float.isNaN(letterSpacing);
        }

        boolean needsCustomDrawable() {
            return shape != SHAPE_DEFAULT
                    || cornerRadius >= 0f || cornerTL >= 0f || cornerTR >= 0f || cornerBL >= 0f || cornerBR >= 0f
                    || glassEnabled
                    || strokeWidth > 0f || strokeColor != null
                    || fillEnd != null;
        }

        void copyStyleFrom(Rule src) {
            if (src == null) return;
            scaleX = src.scaleX;
            scaleY = src.scaleY;
            widthDp = src.widthDp;
            heightDp = src.heightDp;
            rotation = src.rotation;
            paddingDp = src.paddingDp;
            shape = src.shape;
            cornerRadius = src.cornerRadius;
            cornerTL = src.cornerTL;
            cornerTR = src.cornerTR;
            cornerBL = src.cornerBL;
            cornerBR = src.cornerBR;
            strokeWidth = src.strokeWidth;
            strokeColor = src.strokeColor;
            elevation = src.elevation;
            glassEnabled = src.glassEnabled;
            glassBlur = src.glassBlur;
            glassRefract = src.glassRefract;
            glassDispersion = src.glassDispersion;
            glassSpecular = src.glassSpecular;
            glassTint = src.glassTint;
            fill = src.fill;
            fillEnd = src.fillEnd;
            gradientAngle = src.gradientAngle;
            text = src.text;
            icon = src.icon;
            alpha = src.alpha;
            textSizeSp = src.textSizeSp;
            textBold = src.textBold;
            letterSpacing = src.letterSpacing;
        }
    }

    static final Map<String, Rule> rules = new LinkedHashMap<String, Rule>();
    private static final Set<String> leads = new HashSet<String>();
    private static boolean loaded;
    static final Map<View, Rule> tracked = new WeakHashMap<View, Rule>();
    private static volatile boolean editing;
    static Rule clipboardStyle;

    private static final ArrayList<String> past = new ArrayList<String>();
    private static final ArrayList<String> future = new ArrayList<String>();

    static SharedPreferences prefs() {
        Context context = ImbaTok.context();
        return context == null ? null : context.getSharedPreferences(ImbaTok.PREFS, Context.MODE_PRIVATE);
    }

    static synchronized void load() {
        if (loaded) return;
        SharedPreferences prefs = prefs();
        if (prefs == null) return;
        loaded = true;
        String saved = prefs.getString(PREF, null);
        if (saved != null) parse(saved);
    }

    static String serialise() {
        try {
            JSONObject all = new JSONObject();
            for (Rule r : rules.values()) {
                if (r.empty()) continue;
                JSONObject o = new JSONObject();
                o.put("lead", r.lead);
                o.put("l", r.label);
                if (r.dx != 0f) o.put("dx", r.dx);
                if (r.dy != 0f) o.put("dy", r.dy);
                if (r.scaleX != 1f) o.put("sx", r.scaleX);
                if (r.scaleY != 1f) o.put("sy", r.scaleY);
                if (r.widthDp >= 0f) o.put("w", r.widthDp);
                if (r.heightDp >= 0f) o.put("ht", r.heightDp);
                if (r.rotation != 0f) o.put("rot", r.rotation);
                if (r.paddingDp >= 0f) o.put("pad", r.paddingDp);
                if (r.visibility != VIS_VISIBLE) o.put("vis", r.visibility);
                if (r.shape != SHAPE_DEFAULT) o.put("sh", r.shape);
                if (r.cornerRadius >= 0f) o.put("cr", r.cornerRadius);
                if (r.cornerTL >= 0f) o.put("ctl", r.cornerTL);
                if (r.cornerTR >= 0f) o.put("ctr", r.cornerTR);
                if (r.cornerBL >= 0f) o.put("cbl", r.cornerBL);
                if (r.cornerBR >= 0f) o.put("cbr", r.cornerBR);
                if (r.strokeWidth > 0f) o.put("sw", r.strokeWidth);
                if (r.strokeColor != null) o.put("sc", r.strokeColor.intValue());
                if (r.elevation >= 0f) o.put("el", r.elevation);
                if (r.glassEnabled) {
                    o.put("gl", true);
                    o.put("gb", r.glassBlur);
                    o.put("gr", r.glassRefract);
                    o.put("gd", r.glassDispersion);
                    o.put("gs", r.glassSpecular);
                    o.put("gt", r.glassTint);
                }
                if (r.text != null) o.put("t", r.text.intValue());
                if (r.fill != null) o.put("f", r.fill.intValue());
                if (r.fillEnd != null) o.put("fe", r.fillEnd.intValue());
                if (r.gradientAngle != 0) o.put("ga", r.gradientAngle);
                if (r.icon != null) o.put("i", r.icon.intValue());
                if (Math.abs(r.alpha - 1f) >= 0.01f) o.put("a", r.alpha);
                if (r.textSizeSp >= 0f) o.put("ts", r.textSizeSp);
                if (r.textBold != 0) o.put("tb", r.textBold);
                if (!Float.isNaN(r.letterSpacing)) o.put("ls", r.letterSpacing);
                all.put(r.key, o);
            }
            return all.toString();
        } catch (Throwable error) {
            Diary.note("view editor save: " + error);
            return "{}";
        }
    }

    static void parse(String saved) {
        try {
            rules.clear();
            JSONObject all = new JSONObject(saved);
            Iterator<String> keys = all.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject o = all.optJSONObject(key);
                if (o == null) continue;
                Rule r = new Rule(key, o.optString("lead"));
                r.label = o.optString("l");
                r.dx = (float) o.optDouble("dx", 0);
                r.dy = (float) o.optDouble("dy", 0);
                float legacyScale = (float) o.optDouble("s", 1);
                r.scaleX = (float) o.optDouble("sx", legacyScale);
                r.scaleY = (float) o.optDouble("sy", legacyScale);
                r.widthDp = (float) o.optDouble("w", -1);
                r.heightDp = (float) o.optDouble("ht", -1);
                r.rotation = (float) o.optDouble("rot", 0);
                r.paddingDp = (float) o.optDouble("pad", -1);
                r.visibility = o.has("vis") ? o.optInt("vis", VIS_VISIBLE)
                        : (o.optBoolean("h", false) ? VIS_INVISIBLE : VIS_VISIBLE);
                r.shape = o.optInt("sh", SHAPE_DEFAULT);
                r.cornerRadius = (float) o.optDouble("cr", -1);
                r.cornerTL = (float) o.optDouble("ctl", -1);
                r.cornerTR = (float) o.optDouble("ctr", -1);
                r.cornerBL = (float) o.optDouble("cbl", -1);
                r.cornerBR = (float) o.optDouble("cbr", -1);
                r.strokeWidth = (float) o.optDouble("sw", 0);
                if (o.has("sc")) r.strokeColor = o.getInt("sc");
                r.elevation = (float) o.optDouble("el", -1);
                r.glassEnabled = o.optBoolean("gl", false);
                r.glassBlur = (float) o.optDouble("gb", 1.0);
                r.glassRefract = (float) o.optDouble("gr", 1.0);
                r.glassDispersion = (float) o.optDouble("gd", 1.0);
                r.glassSpecular = (float) o.optDouble("gs", 1.0);
                r.glassTint = (float) o.optDouble("gt", 0.28);
                if (o.has("t")) r.text = o.getInt("t");
                if (o.has("f")) r.fill = o.getInt("f");
                if (o.has("fe")) r.fillEnd = o.getInt("fe");
                r.gradientAngle = o.optInt("ga", 0);
                if (o.has("i")) r.icon = o.getInt("i");
                r.alpha = (float) o.optDouble("a", 1.0);
                r.textSizeSp = (float) o.optDouble("ts", -1);
                r.textBold = o.optInt("tb", 0);
                if (o.has("ls")) r.letterSpacing = (float) o.optDouble("ls", 0);
                if (!r.empty()) rules.put(key, r);
            }
            reindex();
        } catch (Throwable error) {
            Diary.note("view editor rules: " + error);
        }
    }

    static synchronized void save() {
        SharedPreferences prefs = prefs();
        if (prefs != null) prefs.edit().putString(PREF, serialise()).apply();
    }

    // ---- Presets & JSON Import/Export

    public static String exportJson() {
        load();
        return serialise();
    }

    public static boolean importJson(String json) {
        if (json == null || json.trim().isEmpty()) return false;
        try {
            new JSONObject(json);
            load();
            remember();
            parse(json);
            reapplyAllTracked();
            save();
            return true;
        } catch (Throwable error) {
            Diary.note("view editor import: " + error);
            return false;
        }
    }

    static List<String> listPresets() {
        SharedPreferences p = prefs();
        List<String> out = new ArrayList<String>();
        if (p == null) return out;
        try {
            JSONObject map = new JSONObject(p.getString(PREF_PRESETS, "{}"));
            Iterator<String> keys = map.keys();
            while (keys.hasNext()) out.add(keys.next());
            Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        } catch (Throwable ignored) {}
        return out;
    }

    static void savePreset(String name) {
        if (name == null || name.trim().isEmpty()) return;
        load();
        SharedPreferences p = prefs();
        if (p == null) return;
        try {
            JSONObject map = new JSONObject(p.getString(PREF_PRESETS, "{}"));
            map.put(name.trim(), serialise());
            p.edit().putString(PREF_PRESETS, map.toString()).apply();
        } catch (Throwable ignored) {}
    }

    static boolean loadPreset(String name) {
        SharedPreferences p = prefs();
        if (p == null || name == null) return false;
        try {
            JSONObject map = new JSONObject(p.getString(PREF_PRESETS, "{}"));
            String raw = map.optString(name, null);
            if (raw == null) return false;
            return importJson(raw);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void deletePreset(String name) {
        SharedPreferences p = prefs();
        if (p == null || name == null) return;
        try {
            JSONObject map = new JSONObject(p.getString(PREF_PRESETS, "{}"));
            map.remove(name);
            p.edit().putString(PREF_PRESETS, map.toString()).apply();
        } catch (Throwable ignored) {}
    }

    // ---- Undo / Redo

    static void remember() {
        past.add(serialise());
        if (past.size() > 80) past.remove(0);
        future.clear();
    }

    static boolean canUndo() { return !past.isEmpty(); }
    static boolean canRedo() { return !future.isEmpty(); }

    static void undo() {
        if (past.isEmpty()) return;
        future.add(serialise());
        restore(past.remove(past.size() - 1));
    }

    static void redo() {
        if (future.isEmpty()) return;
        past.add(serialise());
        restore(future.remove(future.size() - 1));
    }

    private static void restore(String copy) {
        parse(copy);
        reapplyAllTracked();
        save();
    }

    private static void reapplyAllTracked() {
        for (View v : new ArrayList<View>(tracked.keySet())) {
            if (v == null) continue;
            Rule rule = ruleOf(v);
            if (rule == null || rule.empty()) {
                release(v);
                tracked.remove(v);
            } else {
                tracked.put(v, rule);
                enforce(v, rule);
            }
        }
        Activity top = Screen.now();
        if (top == null) top = Watch.here();
        if (top != null && top.getWindow() != null) walk(top.getWindow().getDecorView(), 0);
    }

    static void reindex() {
        leads.clear();
        for (Rule rule : rules.values()) leads.add(rule.lead);
    }

    // ---- View Identification

    private static final SparseArray<String> idNames = new SparseArray<String>();
    private static final Map<Class<?>, String> classNames = new HashMap<Class<?>, String>();

    static String lead(View v) {
        int id = v.getId();
        if (id != View.NO_ID && id != 0) {
            String name = idNames.get(id);
            if (name == null) {
                try {
                    name = "#" + v.getResources().getResourceEntryName(id);
                } catch (Throwable ignored) {
                    name = "";
                }
                idNames.put(id, name);
            }
            if (name.length() > 0) return name;
        }
        Class<?> c = v.getClass();
        String name = classNames.get(c);
        if (name == null) {
            name = "~" + c.getName();
            classNames.put(c, name);
        }
        return name;
    }

    private static String seg(View v) {
        String lead = lead(v);
        if (lead.charAt(0) == '#') return lead;
        Object up = v.getParent();
        return up instanceof ViewGroup ? lead + "[" + ((ViewGroup) up).indexOfChild(v) + "]" : lead;
    }

    private static int sameKind(View v) {
        Object up = v.getParent();
        if (!(up instanceof ViewGroup)) return 0;
        ViewGroup group = (ViewGroup) up;
        int n = 0;
        for (int i = 0; i < group.getChildCount(); i++) {
            View other = group.getChildAt(i);
            if (other == v) return n;
            if (other.getClass() == v.getClass()) n++;
        }
        return n;
    }

    static String keyOf(View v) {
        String lead = lead(v);
        if (lead.charAt(0) == '#') return lead;
        StringBuilder key = new StringBuilder(lead).append('{').append(sameKind(v)).append('}');
        Object up = v.getParent();
        for (int i = 0; i < 5 && up instanceof View; i++) {
            View view = (View) up;
            String name = lead(view);
            key.append('<').append(name);
            if (name.charAt(0) == '#') break;
            key.append('{').append(sameKind(view)).append('}');
            up = view.getParent();
        }
        return key.toString();
    }

    static Rule ruleOf(View v) {
        if (v == null) return null;
        Rule rule = rules.get(keyOf(v));
        return rule != null ? rule : rules.get(legacyKey(v));
    }

    private static String legacyKey(View v) {
        StringBuilder key = new StringBuilder(seg(v));
        Object up = v.getParent();
        for (int i = 0; i < 2 && up instanceof View; i++) {
            key.append('<').append(seg((View) up));
            up = ((View) up).getParent();
        }
        return key.toString();
    }

    static String title(View v) {
        String lead = lead(v);
        if (lead.charAt(0) == '#') return lead;
        String name = lead.substring(1);
        return name.substring(name.lastIndexOf('.') + 1);
    }

    // ---- Rule Enforcement & Restoration

    static void frame() {
        if (tracked.isEmpty()) return;
        try {
            List<View> views = new ArrayList<View>(tracked.keySet());
            for (View v : views) {
                Rule rule = tracked.get(v);
                if (v != null && rule != null) enforce(v, rule);
            }
        } catch (Throwable ignored) {}
    }

    static void enforce(View v, Rule rule) {
        if (v == null || rule == null || isEditorView(v)) return;
        float d = v.getResources().getDisplayMetrics().density;

        float[] base = (float[]) v.getTag(BASE);
        if (base == null) {
            base = new float[]{v.getTranslationX(), v.getTranslationY(), v.getScaleX(), v.getScaleY()};
            v.setTag(BASE, base);
        }
        if (v.getTag(ORIG_MISC) == null) {
            float baseEl = Build.VERSION.SDK_INT >= 21 ? v.getElevation() : 0f;
            v.setTag(ORIG_MISC, new float[]{v.getAlpha(), v.getRotation(), baseEl});
        }
        float[] origMisc = (float[]) v.getTag(ORIG_MISC);

        setVis(v, rule.visibility);

        float tx = base[0] + rule.dx, ty = base[1] + rule.dy;
        float sx = base[2] * rule.scaleX, sy = base[3] * rule.scaleY;
        if (v.getTranslationX() != tx) v.setTranslationX(tx);
        if (v.getTranslationY() != ty) v.setTranslationY(ty);
        if (v.getScaleX() != sx) v.setScaleX(sx);
        if (v.getScaleY() != sy) v.setScaleY(sy);
        if (v.getRotation() != origMisc[1] + rule.rotation) v.setRotation(origMisc[1] + rule.rotation);
        float wantAlpha = Math.max(0.02f, Math.min(1f, origMisc[0] * rule.alpha));
        if (Math.abs(v.getAlpha() - wantAlpha) > 0.005f) v.setAlpha(wantAlpha);
        if (Build.VERSION.SDK_INT >= 21 && rule.elevation >= 0f) {
            float elPx = rule.elevation * d;
            if (Math.abs(v.getElevation() - elPx) > 0.5f) v.setElevation(elPx);
        }

        if (rule.dx != 0f || rule.dy != 0f || rule.scaleX > 1f || rule.scaleY > 1f) unclip(v);

        // Size overrides (widthDp / heightDp)
        if (rule.widthDp >= 0f || rule.heightDp >= 0f) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) {
                if (v.getTag(ORIG_LP) == null) {
                    v.setTag(ORIG_LP, new int[]{lp.width, lp.height});
                }
                int[] origLp = (int[]) v.getTag(ORIG_LP);
                int nw = rule.widthDp >= 0f ? Math.round(rule.widthDp * d) : origLp[0];
                int nh = rule.heightDp >= 0f ? Math.round(rule.heightDp * d) : origLp[1];
                if (lp.width != nw || lp.height != nh) {
                    lp.width = nw;
                    lp.height = nh;
                    v.setLayoutParams(lp);
                }
            }
        } else if (v.getTag(ORIG_LP) != null) {
            int[] origLp = (int[]) v.getTag(ORIG_LP);
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null && (lp.width != origLp[0] || lp.height != origLp[1])) {
                lp.width = origLp[0];
                lp.height = origLp[1];
                v.setLayoutParams(lp);
            }
            v.setTag(ORIG_LP, null);
        }

        // Padding override
        if (rule.paddingDp >= 0f) {
            if (v.getTag(ORIG_PAD) == null) {
                v.setTag(ORIG_PAD, new int[]{v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), v.getPaddingBottom()});
            }
            int p = Math.round(rule.paddingDp * d);
            if (v.getPaddingLeft() != p || v.getPaddingTop() != p || v.getPaddingRight() != p || v.getPaddingBottom() != p) {
                v.setPadding(p, p, p, p);
            }
        } else if (v.getTag(ORIG_PAD) != null) {
            int[] op = (int[]) v.getTag(ORIG_PAD);
            v.setPadding(op[0], op[1], op[2], op[3]);
            v.setTag(ORIG_PAD, null);
        }

        // Text colors & typography
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            if (rule.text != null) {
                if (t.getTag(TEXT_WAS) == null) t.setTag(TEXT_WAS, t.getTextColors());
                if (t.getCurrentTextColor() != rule.text.intValue()) t.setTextColor(rule.text.intValue());
            }
            if (rule.textSizeSp >= 0f || rule.textBold != 0 || !Float.isNaN(rule.letterSpacing)) {
                if (t.getTag(ORIG_TEXT) == null) {
                    float origLs = Build.VERSION.SDK_INT >= 21 ? t.getLetterSpacing() : 0f;
                    t.setTag(ORIG_TEXT, new Object[]{t.getTextSize(), t.getTypeface(), origLs});
                }
                Object[] ot = (Object[]) t.getTag(ORIG_TEXT);
                if (rule.textSizeSp >= 0f) {
                    float px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, rule.textSizeSp, v.getResources().getDisplayMetrics());
                    if (Math.abs(t.getTextSize() - px) > 0.5f) t.setTextSize(TypedValue.COMPLEX_UNIT_SP, rule.textSizeSp);
                }
                if (rule.textBold == 1) {
                    if (t.getTypeface() == null || !t.getTypeface().isBold()) t.setTypeface(t.getTypeface(), Typeface.BOLD);
                } else if (rule.textBold == 2) {
                    if (t.getTypeface() != null && t.getTypeface().isBold()) t.setTypeface(Typeface.create(t.getTypeface(), Typeface.NORMAL));
                }
                if (Build.VERSION.SDK_INT >= 21 && !Float.isNaN(rule.letterSpacing)) {
                    if (Math.abs(t.getLetterSpacing() - rule.letterSpacing) > 0.005f) t.setLetterSpacing(rule.letterSpacing);
                }
            }
        }

        // Background / Shape / Liquid Glass / Gradient / Stroke
        boolean customBg = rule.needsCustomDrawable() || (rule.fill != null && (v.getBackground() == null || v.getBackground() instanceof EditorDrawable));
        if (customBg) {
            if (v.getTag(ORIG_BG) == null) {
                Drawable curBg = v.getBackground();
                v.setTag(ORIG_BG, curBg instanceof EditorDrawable ? Boolean.FALSE : (curBg == null ? Boolean.FALSE : curBg));
            }
            if (Build.VERSION.SDK_INT >= 21 && v.getTag(ORIG_OUTLINE) == null) {
                v.setTag(ORIG_OUTLINE, new Object[]{v.getOutlineProvider(), v.getClipToOutline()});
            }
            Drawable cur = v.getBackground();
            if (!(cur instanceof EditorDrawable) || ((EditorDrawable) cur).rule != rule) {
                v.setBackground(new EditorDrawable(v, rule));
            } else {
                cur.invalidateSelf();
            }
            applyOutline(v, rule);
        } else if (rule.fill != null) {
            Drawable dObj = v.getBackground();
            Object[] done = (Object[]) v.getTag(FILL_DONE);
            if (dObj != null && (done == null || done[0] != dObj || ((Integer) done[1]).intValue() != rule.fill.intValue())) {
                dObj.mutate().setTintList(ColorStateList.valueOf(rule.fill.intValue()));
                v.setTag(FILL_DONE, new Object[]{dObj, rule.fill});
            }
        }

        if (rule.icon != null && v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            Object[] done = (Object[]) iv.getTag(ICON_DONE);
            Drawable dObj = iv.getDrawable();
            if (dObj != null && (done == null || done[0] != dObj || ((Integer) done[1]).intValue() != rule.icon.intValue())) {
                iv.setColorFilter(rule.icon.intValue(), PorterDuff.Mode.SRC_IN);
                iv.setTag(ICON_DONE, new Object[]{dObj, rule.icon});
            }
        }
    }

    private static void applyOutline(View v, final Rule rule) {
        if (Build.VERSION.SDK_INT < 21) return;
        boolean canClip = rule.shape == SHAPE_RECT || rule.shape == SHAPE_ROUNDED
                || rule.shape == SHAPE_PILL || rule.shape == SHAPE_CIRCLE
                || rule.cornerRadius >= 0f || rule.cornerTL >= 0f || rule.cornerTR >= 0f
                || rule.cornerBL >= 0f || rule.cornerBR >= 0f;
        if (!canClip) {
            v.setClipToOutline(false);
            return;
        }
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth(), h = view.getHeight();
                if (w <= 0 || h <= 0) return;
                float d = view.getResources().getDisplayMetrics().density;
                if (rule.shape == SHAPE_RECT) {
                    outline.setRect(0, 0, w, h);
                } else if (rule.shape == SHAPE_CIRCLE) {
                    int s = Math.min(w, h);
                    int ox = (w - s) / 2, oy = (h - s) / 2;
                    outline.setOval(ox, oy, ox + s, oy + s);
                } else if (rule.shape == SHAPE_PILL) {
                    outline.setRoundRect(0, 0, w, h, Math.min(w, h) / 2f);
                } else {
                    float r = rule.cornerRadius >= 0f ? rule.cornerRadius * d : 16f * d;
                    outline.setRoundRect(0, 0, w, h, Math.min(r, Math.min(w, h) / 2f));
                }
            }
        });
        v.setClipToOutline(true);
    }

    private static void unclip(View v) {
        Object up = v.getParent();
        for (int i = 0; i < 40 && up instanceof ViewGroup; i++) {
            ViewGroup group = (ViewGroup) up;
            if (group.getClipChildren() && group.getTag(CLIPPED) == null) {
                group.setTag(CLIPPED, Boolean.TRUE);
                group.setClipChildren(false);
            }
            up = group.getParent();
        }
    }

    private static void reclip(View v) {
        Object up = v.getParent();
        for (int i = 0; i < 40 && up instanceof ViewGroup; i++) {
            ViewGroup group = (ViewGroup) up;
            if (group.getTag(CLIPPED) != null) {
                group.setTag(CLIPPED, null);
                group.setClipChildren(true);
            }
            up = group.getParent();
        }
    }

    private static void setVis(View v, int vis) {
        if (vis != VIS_VISIBLE) {
            int want = vis == VIS_GONE ? View.GONE : View.INVISIBLE;
            if (v.getTag(PRIOR) == null) v.setTag(PRIOR, Integer.valueOf(v.getVisibility()));
            if (v.getVisibility() != want) v.setVisibility(want);
        } else {
            Object before = v.getTag(PRIOR);
            if (before instanceof Integer) {
                v.setTag(PRIOR, null);
                v.setVisibility(((Integer) before).intValue());
            }
        }
    }

    static void release(View v) {
        if (v == null) return;
        setVis(v, VIS_VISIBLE);
        reclip(v);
        float[] base = (float[]) v.getTag(BASE);
        if (base != null) {
            v.setTranslationX(base[0]);
            v.setTranslationY(base[1]);
            v.setScaleX(base[2]);
            v.setScaleY(base[3]);
            v.setTag(BASE, null);
        }
        float[] misc = (float[]) v.getTag(ORIG_MISC);
        if (misc != null) {
            v.setAlpha(misc[0]);
            v.setRotation(misc[1]);
            if (Build.VERSION.SDK_INT >= 21) v.setElevation(misc[2]);
            v.setTag(ORIG_MISC, null);
        }
        int[] lpSaved = (int[]) v.getTag(ORIG_LP);
        if (lpSaved != null) {
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp != null) {
                lp.width = lpSaved[0];
                lp.height = lpSaved[1];
                v.setLayoutParams(lp);
            }
            v.setTag(ORIG_LP, null);
        }
        int[] padSaved = (int[]) v.getTag(ORIG_PAD);
        if (padSaved != null) {
            v.setPadding(padSaved[0], padSaved[1], padSaved[2], padSaved[3]);
            v.setTag(ORIG_PAD, null);
        }
        Object was = v.getTag(TEXT_WAS);
        if (was instanceof ColorStateList && v instanceof TextView) ((TextView) v).setTextColor((ColorStateList) was);
        v.setTag(TEXT_WAS, null);
        Object[] ot = (Object[]) v.getTag(ORIG_TEXT);
        if (ot != null && v instanceof TextView) {
            TextView tv = (TextView) v;
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, (Float) ot[0]);
            tv.setTypeface((Typeface) ot[1]);
            if (Build.VERSION.SDK_INT >= 21) tv.setLetterSpacing((Float) ot[2]);
            v.setTag(ORIG_TEXT, null);
        }
        Object origBg = v.getTag(ORIG_BG);
        if (origBg != null) {
            v.setBackground(origBg == Boolean.FALSE ? null : (Drawable) origBg);
            v.setTag(ORIG_BG, null);
        }
        Object origOutline = v.getTag(ORIG_OUTLINE);
        if (Build.VERSION.SDK_INT >= 21 && origOutline instanceof Object[]) {
            Object[] oo = (Object[]) origOutline;
            v.setOutlineProvider((ViewOutlineProvider) oo[0]);
            v.setClipToOutline((Boolean) oo[1]);
            v.setTag(ORIG_OUTLINE, null);
        }
        Object[] fill = (Object[]) v.getTag(FILL_DONE);
        if (fill != null && fill[0] instanceof Drawable) ((Drawable) fill[0]).setTintList(null);
        v.setTag(FILL_DONE, null);
        if (v.getTag(ICON_DONE) != null && v instanceof ImageView) ((ImageView) v).clearColorFilter();
        v.setTag(ICON_DONE, null);
    }

    static void refresh(Rule rule) {
        if (rule == null) return;
        List<View> views = new ArrayList<View>(tracked.keySet());
        for (View v : views) {
            if (v == null || tracked.get(v) != rule) continue;
            if (rule.empty() || rules.get(rule.key) != rule) {
                release(v);
                tracked.remove(v);
            } else {
                enforce(v, rule);
            }
        }
    }

    static void applyToSiblings(View v, Rule src) {
        if (v == null || src == null || !(v.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) v.getParent();
        remember();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == v || isEditorView(child)) continue;
            if (child.getClass() == v.getClass()) {
                Rule r = ruleForView(child);
                r.copyStyleFrom(src);
                refresh(r);
            }
        }
        save();
    }

    static Rule ruleForView(View v) {
        String key = keyOf(v);
        Rule rule = ruleOf(v);
        if (rule == null) {
            rule = new Rule(key, lead(v));
            rule.label = title(v);
            rules.put(key, rule);
            reindex();
        }
        tracked.put(v, rule);
        return rule;
    }

    static boolean isEditorView(View v) {
        return v != null && (v instanceof Overlay || v.getTag(EDITOR_TAG) != null);
    }

    static void tagEditor(View v) {
        if (v == null) return;
        v.setTag(EDITOR_TAG, Boolean.TRUE);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) tagEditor(g.getChildAt(i));
        }
    }

    private static void walk(View v, int depth) {
        if (v == null || depth > 60 || isEditorView(v)) return;
        if (leads.contains(lead(v)) && !tracked.containsKey(v)) {
            Rule rule = ruleOf(v);
            if (rule != null) {
                tracked.put(v, rule);
                enforce(v, rule);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) walk(group.getChildAt(i), depth + 1);
        }
    }

    // ---- Custom Shape + Optical Glass Drawable

    static final class EditorDrawable extends Drawable {
        final WeakReference<View> owner;
        final Rule rule;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final GlassOptics optics = new GlassOptics();
        private final Path shapePath = new Path();
        private final RectF box = new RectF();
        private final float[] radii = new float[8];

        EditorDrawable(View owner, Rule rule) {
            this.owner = new WeakReference<View>(owner);
            this.rule = rule;
            strokePaint.setStyle(Paint.Style.STROKE);
        }

        private float resolveRadius(float specific, float fallback, float d, float maxR) {
            float dpVal = specific >= 0f ? specific : fallback;
            return dpVal < 0f ? Math.min(16f * d, maxR) : Math.min(dpVal * d, maxR);
        }

        private void buildPath(Rect b, float d) {
            shapePath.reset();
            box.set(b.left, b.top, b.right, b.bottom);
            float w = box.width(), h = box.height();
            float maxR = Math.min(w, h) / 2f;
            float cx = box.centerX(), cy = box.centerY();

            switch (rule.shape) {
                case SHAPE_RECT:
                    shapePath.addRect(box, Path.Direction.CW);
                    break;
                case SHAPE_PILL:
                    shapePath.addRoundRect(box, maxR, maxR, Path.Direction.CW);
                    break;
                case SHAPE_CIRCLE:
                    shapePath.addCircle(cx, cy, maxR, Path.Direction.CW);
                    break;
                case SHAPE_SQUIRCLE:
                    buildSuperellipse(box, 3.6f, shapePath);
                    break;
                case SHAPE_COOKIE:
                    AvatarShape.addNamedShape(shapePath, "cookie", cx, cy, maxR);
                    break;
                case SHAPE_CLOVER:
                    AvatarShape.addNamedShape(shapePath, "clover", cx, cy, maxR);
                    break;
                case SHAPE_BURST:
                    AvatarShape.addNamedShape(shapePath, "burst", cx, cy, maxR);
                    break;
                default:
                    float tl = resolveRadius(rule.cornerTL, rule.cornerRadius, d, maxR);
                    float tr = resolveRadius(rule.cornerTR, rule.cornerRadius, d, maxR);
                    float br = resolveRadius(rule.cornerBR, rule.cornerRadius, d, maxR);
                    float bl = resolveRadius(rule.cornerBL, rule.cornerRadius, d, maxR);
                    radii[0] = radii[1] = tl;
                    radii[2] = radii[3] = tr;
                    radii[4] = radii[5] = br;
                    radii[6] = radii[7] = bl;
                    shapePath.addRoundRect(box, radii, Path.Direction.CW);
                    break;
            }
        }

        private static void buildSuperellipse(RectF r, float exp, Path out) {
            float rx = r.width() / 2f, ry = r.height() / 2f;
            float cx = r.centerX(), cy = r.centerY();
            if (rx <= 0f || ry <= 0f) return;
            int steps = 72;
            for (int i = 0; i <= steps; i++) {
                double t = (2.0 * Math.PI * i) / steps;
                double ct = Math.cos(t), st = Math.sin(t);
                float x = cx + (float) (Math.signum(ct) * Math.pow(Math.abs(ct), 2.0 / exp) * rx);
                float y = cy + (float) (Math.signum(st) * Math.pow(Math.abs(st), 2.0 / exp) * ry);
                if (i == 0) out.moveTo(x, y);
                else out.lineTo(x, y);
            }
            out.close();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            View v = owner.get();
            float d = v != null ? v.getResources().getDisplayMetrics().density : 2.75f;
            buildPath(b, d);

            int save = canvas.save();
            canvas.clipPath(shapePath);

            if (rule.glassEnabled && v != null) {
                int baseTint = rule.fill != null ? rule.fill.intValue()
                        : (Themes.isDark() ? 0xFF131722 : 0xFFF7FAFF);
                int tintAlpha = Math.round(255f * Math.max(0.04f, Math.min(0.88f, rule.glassTint)));
                int tintColour = (baseTint & 0x00FFFFFF) | (tintAlpha << 24);
                float rTop = rule.shape == SHAPE_PILL || rule.shape == SHAPE_CIRCLE ? box.height() / 2f
                        : (rule.shape == SHAPE_RECT ? 0f : resolveRadius(rule.cornerTL, rule.cornerRadius, d, box.height() / 2f));
                float rBot = rule.shape == SHAPE_PILL || rule.shape == SHAPE_CIRCLE ? box.height() / 2f
                        : (rule.shape == SHAPE_RECT ? 0f : resolveRadius(rule.cornerBL, rule.cornerRadius, d, box.height() / 2f));
                optics.drawCustom(canvas, v, box, rTop, rBot, tintColour, v.isPressed() ? 1f : 0f,
                        rule.glassBlur, rule.glassRefract, rule.glassDispersion, rule.glassSpecular);
            } else if (rule.fill != null || rule.fillEnd != null) {
                int c1 = rule.fill != null ? rule.fill.intValue() : (Accent.colour() | 0xFF000000);
                if (rule.fillEnd != null) {
                    int c2 = rule.fillEnd.intValue();
                    double rad = Math.toRadians(rule.gradientAngle);
                    float dx = (float) Math.cos(rad) * box.width() * 0.5f;
                    float dy = (float) Math.sin(rad) * box.height() * 0.5f;
                    fillPaint.setShader(new LinearGradient(
                            box.centerX() - dx, box.centerY() - dy,
                            box.centerX() + dx, box.centerY() + dy,
                            c1, c2, Shader.TileMode.CLAMP));
                } else {
                    fillPaint.setShader(null);
                    fillPaint.setColor(c1);
                }
                canvas.drawPath(shapePath, fillPaint);
            }

            canvas.restoreToCount(save);

            if (rule.strokeWidth > 0f) {
                float sw = rule.strokeWidth * d;
                strokePaint.setStrokeWidth(sw);
                strokePaint.setColor(rule.strokeColor != null ? rule.strokeColor.intValue() : (Accent.colour() | 0xCC000000));
                canvas.drawPath(shapePath, strokePaint);
            }
        }

        @Override public void setAlpha(int alpha) { fillPaint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter colorFilter) { fillPaint.setColorFilter(colorFilter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---- Editor State & Lifecycle

    public static boolean isEditing() { return editing; }

    public static void begin() {
        load();
        editing = true;
        collapsed = true;
        rememberedMode = PICK;
        Activity top = Watch.here();
        if (top != null && !(top instanceof SettingsActivity)) {
            attach(top);
        }
    }

    public static void beginHere(Activity activity) {
        load();
        editing = true;
        collapsed = true;
        rememberedMode = PICK;
        if (activity != null) attach(activity);
    }

    public static void end() {
        editing = false;
        Activity top = Watch.here();
        if (top != null) removeOverlay(top);
        Activity now = Screen.now();
        if (now != null && now != top) removeOverlay(now);
    }

    private static void removeOverlay(Activity activity) {
        try {
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            Overlay shown = overlayOn(decor);
            if (shown != null && decor instanceof ViewGroup) ((ViewGroup) decor).removeView(shown);
        } catch (Throwable ignored) {}
    }

    public static int count() {
        load();
        int n = 0;
        for (Rule rule : rules.values()) if (!rule.empty()) n++;
        return n;
    }

    public static void resetAll() {
        load();
        if (!rules.isEmpty()) remember();
        List<Rule> all = new ArrayList<Rule>(rules.values());
        rules.clear();
        reindex();
        for (Rule rule : all) refresh(rule);
        save();
    }

    private static final class Watching implements ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnPreDrawListener {
        final WeakReference<View> decor;
        long looked;
        boolean owed;
        final Runnable later = new Runnable() {
            @Override public void run() { owed = false; look(); }
        };

        Watching(View decor) { this.decor = new WeakReference<View>(decor); }

        @Override public void onGlobalLayout() {
            View view = decor.get();
            if (view == null || rules.isEmpty()) return;
            long now = SystemClock.uptimeMillis();
            if (now - looked < 90L) {
                if (!owed) { owed = true; view.postDelayed(later, 100L); }
                return;
            }
            look();
        }

        void look() {
            View view = decor.get();
            if (view == null || !view.isAttachedToWindow()) return;
            looked = SystemClock.uptimeMillis();
            try { walk(view, 0); } catch (Throwable error) { Diary.detail("view editor: " + error); }
        }

        @Override public boolean onPreDraw() {
            if (!rules.isEmpty() && SystemClock.uptimeMillis() - looked >= 90L) look();
            frame();
            return true;
        }
    }

    static void attach(Activity activity) {
        try {
            if (activity == null || activity.getWindow() == null) return;
            load();
            View decor = activity.getWindow().getDecorView();
            if (decor.getTag(ONCE) == null) {
                Watching watching = new Watching(decor);
                ViewTreeObserver observer = decor.getViewTreeObserver();
                observer.addOnGlobalLayoutListener(watching);
                observer.addOnPreDrawListener(watching);
                decor.setTag(ONCE, watching);
            }
            Watching watching = (Watching) decor.getTag(ONCE);
            watching.look();
            Overlay shown = overlayOn(decor);
            if (editing && shown == null && decor instanceof ViewGroup) {
                Overlay ov = new Overlay(activity);
                ((ViewGroup) decor).addView(ov, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                decor.post(ViewEditor::frame);
            } else if (!editing && shown != null && decor instanceof ViewGroup) {
                ((ViewGroup) decor).removeView(shown);
            }
        } catch (Throwable error) {
            Diary.note("view editor attach: " + error);
        }
    }

    private static Overlay overlayOn(View decor) {
        if (!(decor instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) decor;
        for (int i = group.getChildCount() - 1; i >= 0; i--) {
            if (group.getChildAt(i) instanceof Overlay) return (Overlay) group.getChildAt(i);
        }
        return null;
    }

    // ---- Editor Grid & Shared Constants

    static final int[] GRIDS = {0, 4, 8, 12, 16, 24};
    static int grid;
    static boolean guides;
    static final int[] STEPS = {1, 5, 20};
    static int stepAt;
    static int rememberedMode = PICK;
    static boolean collapsed;

    static final int INK = 0xFFEAE6F2, MUTED = 0xFFB8B2C8, DANGER = 0xFFF2B8B5;

    // ---- Live Overlay + Top Floating Toolbar + ViewEditorSheet Host

    static final class Overlay extends FrameLayout {
        final Activity activity;
        final float unit;
        private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glassHighlight = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
        final LinearLayout topBar;
        final ViewEditorSheet sheet;
        private final int slop;
        int mode = rememberedMode;
        final List<WeakReference<View>> hits = new ArrayList<WeakReference<View>>();
        int cursor;
        private float lastX, lastY, downX, downY;
        private boolean moved;
        private float dragDx, dragDy, dragLeft, dragTop;
        private final ScaleGestureDetector pinch;
        private final int[] where = new int[2];
        final Rect box = new Rect();

        Overlay(Activity activity) {
            super(activity);
            this.activity = activity;
            setTag(EDITOR_TAG, Boolean.TRUE);
            unit = activity.getResources().getDisplayMetrics().density;
            slop = ViewConfiguration.get(activity).getScaledTouchSlop();
            setWillNotDraw(false);
            frame.setStyle(Paint.Style.STROKE);
            frame.setStrokeWidth(2f * unit);
            glassHighlight.setStyle(Paint.Style.FILL);

            pinch = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScaleBegin(ScaleGestureDetector d) {
                    if (mode != MOVE || selected() == null) return false;
                    remember();
                    return true;
                }
                @Override public boolean onScale(ScaleGestureDetector d) {
                    View v = selected();
                    if (v == null) return false;
                    Rule rule = ruleForView(v);
                    float next = Math.max(0.3f, Math.min(3f, rule.scaleX * d.getScaleFactor()));
                    rule.scaleX = next;
                    rule.scaleY = next;
                    refresh(rule);
                    invalidate();
                    return true;
                }
                @Override public void onScaleEnd(ScaleGestureDetector d) {
                    save();
                    sheet.refresh();
                }
            });

            topBar = new LinearLayout(activity);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);
            topBar.setPadding(dp(8), dp(6), dp(8), dp(6));
            GradientDrawable tbBg = new GradientDrawable();
            tbBg.setColor(0xEB151822);
            tbBg.setCornerRadius(dp(24));
            tbBg.setStroke(Math.max(1, dp(1)), 0x30FFFFFF);
            topBar.setBackground(tbBg);
            if (Build.VERSION.SDK_INT >= 21) topBar.setElevation(dp(8));
            topBar.setClickable(true);

            FrameLayout.LayoutParams tbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            tbLp.topMargin = statusInset() + dp(10);
            tbLp.leftMargin = dp(8);
            tbLp.rightMargin = dp(8);
            addView(topBar, tbLp);

            sheet = new ViewEditorSheet(activity, this);
            FrameLayout.LayoutParams shLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            shLp.bottomMargin = navInset() + dp(8);
            shLp.leftMargin = dp(8);
            shLp.rightMargin = dp(8);
            addView(sheet.root(), shLp);

            rebuildTopBar();
            sheet.refresh();
            tagEditor(this);
        }

        int dp(float v) { return Math.round(v * unit); }
        int accent() { return Accent.colour() | 0xFF000000; }

        View selected() {
            if (cursor < 0 || cursor >= hits.size()) return null;
            return hits.get(cursor).get();
        }

        void selectExact(View v) {
            hits.clear();
            cursor = 0;
            if (v != null && !isEditorView(v)) hits.add(new WeakReference<View>(v));
            rebuildTopBar();
            sheet.refresh();
            invalidate();
        }

        private int statusInset() {
            try {
                int id = activity.getResources().getIdentifier("status_bar_height", "dimen", "android");
                if (id > 0) return activity.getResources().getDimensionPixelSize(id);
            } catch (Throwable ignored) {}
            return dp(28);
        }

        private int navInset() {
            try {
                int id = activity.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
                if (id > 0) return activity.getResources().getDimensionPixelSize(id);
            } catch (Throwable ignored) {}
            return dp(12);
        }

        void rebuildTopBar() {
            topBar.removeAllViews();
            android.widget.HorizontalScrollView toolsScroll = new android.widget.HorizontalScrollView(activity);
            toolsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout tools = new LinearLayout(activity);
            tools.setOrientation(LinearLayout.HORIZONTAL);
            tools.setGravity(Gravity.CENTER_VERTICAL);

            String[] modes = {Local.of("Выбор"), Local.of("Двигать"), Local.of("Листать")};
            for (int i = 0; i < modes.length; i++) {
                final int m = i;
                TextView pill = new TextView(activity);
                pill.setText(modes[i]);
                pill.setTextSize(11.5f);
                pill.setSingleLine(true);
                pill.setTypeface(Typeface.create("sans-serif-medium", mode == m ? Typeface.BOLD : Typeface.NORMAL));
                pill.setTextColor(mode == m ? onColor(accent()) : INK);
                pill.setPadding(dp(10), dp(6), dp(10), dp(6));
                if (mode == m) {
                    GradientDrawable on = new GradientDrawable();
                    on.setColor(accent());
                    on.setCornerRadius(dp(18));
                    pill.setBackground(on);
                }
                pill.setOnClickListener(v -> {
                    mode = m;
                    rememberedMode = m;
                    if (m == USE) collapsed = true;
                    rebuildTopBar();
                    sheet.refresh();
                    invalidate();
                });
                tools.addView(pill);
            }

            tools.addView(topSep());
            tools.addView(topBtn("layers", Local.of("Дерево"), true, () -> {
                collapsed = false;
                sheet.openTreeDialog();
            }));
            tools.addView(topBtn("restart", Local.of("Отмена"), canUndo(), () -> {
                undo();
                sheet.refresh();
                invalidate();
                rebuildTopBar();
            }));
            tools.addView(topBtn("arrow_forward", Local.of("Повтор"), canRedo(), () -> {
                redo();
                sheet.refresh();
                invalidate();
                rebuildTopBar();
            }));
            tools.addView(topBtn("view_compact", Local.of("Сетка"), true, () -> {
                grid = (grid + 1) % GRIDS.length;
                Toast.makeText(activity, GRIDS[grid] == 0 ? Local.of("Сетка выкл") : Local.of("Сетка ") + GRIDS[grid], Toast.LENGTH_SHORT).show();
                invalidate();
            }));
            toolsScroll.addView(tools);
            topBar.addView(toolsScroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView donePill = new TextView(activity);
            donePill.setText(Local.of("Готово"));
            donePill.setTextSize(12f);
            donePill.setSingleLine(true);
            donePill.setTypeface(Typeface.DEFAULT_BOLD);
            donePill.setTextColor(onColor(accent()));
            donePill.setPadding(dp(12), dp(6), dp(12), dp(6));
            GradientDrawable doneBg = new GradientDrawable();
            doneBg.setColor(accent());
            doneBg.setCornerRadius(dp(18));
            donePill.setBackground(doneBg);
            donePill.setOnClickListener(v -> {
                save();
                Toast.makeText(activity, Local.of("Правки сохранены"), Toast.LENGTH_SHORT).show();
                finish();
            });
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.leftMargin = dp(6);
            topBar.addView(donePill, dLp);
            tagEditor(topBar);
        }

        private View topSep() {
            View v = new View(activity);
            v.setBackgroundColor(0x28FFFFFF);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(18));
            lp.setMargins(dp(4), 0, dp(4), 0);
            v.setLayoutParams(lp);
            return v;
        }

        private View topBtn(String glyph, String desc, boolean enabled, final Runnable action) {
            FrameLayout box = new FrameLayout(activity);
            ImageView iv = new ImageView(activity);
            Drawable d = SettingsGlyph.make(glyph, enabled ? INK : MUTED);
            iv.setImageDrawable(d);
            box.addView(iv, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
            box.setAlpha(enabled ? 1f : 0.35f);
            box.setContentDescription(desc);
            if (enabled) box.setOnClickListener(v -> action.run());
            box.setLayoutParams(new LinearLayout.LayoutParams(dp(32), dp(32)));
            return box;
        }

        void finish() {
            end();
            ViewGroup parent = (ViewGroup) getParent();
            if (parent != null) parent.removeView(this);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            drawGrid(canvas);
            View v = mode == USE ? null : selected();
            if (v == null || !v.isAttachedToWindow()) return;
            Rect at = boxOf(v);
            box.set(at);
            glassHighlight.setColor((accent() & 0x00FFFFFF) | 0x26000000);
            frame.setColor(accent());
            canvas.drawRect(box, glassHighlight);
            canvas.drawRect(box, frame);
            if (guides) drawGuides(canvas);
        }

        Rect boxOf(View v) {
            int[] at = new int[2];
            v.getLocationOnScreen(at);
            getLocationOnScreen(where);
            return new Rect(at[0] - where[0], at[1] - where[1],
                    Math.round(at[0] - where[0] + v.getWidth() * v.getScaleX()),
                    Math.round(at[1] - where[1] + v.getHeight() * v.getScaleY()));
        }

        private void drawGrid(Canvas canvas) {
            int across = GRIDS[grid];
            if (across == 0 || getWidth() == 0) return;
            float cell = getWidth() / (float) across;
            thin.setStyle(Paint.Style.STROKE);
            thin.setStrokeWidth(Math.max(1f, unit * 0.6f));
            for (int i = 1; i < across; i++) {
                thin.setColor(across % 2 == 0 && i == across / 2 ? 0x99FFFFFF : 0x40FFFFFF);
                canvas.drawLine(i * cell, 0, i * cell, getHeight(), thin);
            }
            int down = (int) Math.ceil(getHeight() / cell);
            for (int i = 1; i < down; i++) {
                thin.setColor(0x40FFFFFF);
                canvas.drawLine(0, i * cell, getWidth(), i * cell, thin);
            }
            thin.setColor(0x99FFFFFF);
            canvas.drawLine(0, getHeight() / 2f, getWidth(), getHeight() / 2f, thin);
        }

        private void drawGuides(Canvas canvas) {
            int colour = accent();
            thin.setStyle(Paint.Style.STROKE);
            thin.setStrokeWidth(Math.max(1f, unit * 0.8f));
            thin.setColor((colour & 0x00FFFFFF) | 0xAA000000);
            thin.setPathEffect(new DashPathEffect(new float[]{6f * unit, 4f * unit}, 0f));
            canvas.drawLine(box.left, 0, box.left, getHeight(), thin);
            canvas.drawLine(box.right, 0, box.right, getHeight(), thin);
            canvas.drawLine(0, box.top, getWidth(), box.top, thin);
            canvas.drawLine(0, box.bottom, getWidth(), box.bottom, thin);
            thin.setPathEffect(null);
            float cx = box.exactCenterX(), cy = box.exactCenterY();
            thin.setColor(colour);
            canvas.drawLine(cx, box.top, cx, box.bottom, thin);
            canvas.drawLine(box.left, cy, box.right, cy, thin);
            mark.setStyle(Paint.Style.FILL);
            mark.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy, 4.5f * unit, mark);
            mark.setColor(colour);
            canvas.drawCircle(cx, cy, 3f * unit, mark);
            mark.setTextSize(10f * unit);
            mark.setFakeBoldText(true);
            label(canvas, Math.round(box.left / unit) + "", box.left + 3 * unit, 14 * unit);
            label(canvas, Math.round(box.top / unit) + "", 4 * unit, box.top - 3 * unit);
            label(canvas, Math.round(cx / unit) + ", " + Math.round(cy / unit), cx + 7 * unit, cy - 7 * unit);
        }

        private void label(Canvas canvas, String words, float x, float y) {
            float w = mark.measureText(words);
            mark.setColor(0xCC000000);
            canvas.drawRoundRect(x - 2 * unit, y - 10 * unit, x + w + 2 * unit, y + 3 * unit, 3 * unit, 3 * unit, mark);
            mark.setColor(0xFFFFFFFF);
            canvas.drawText(words, x, y, mark);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (mode == USE) return false;
            int act = e.getActionMasked();
            if (mode == MOVE) {
                if (act == MotionEvent.ACTION_DOWN) sheet.root().animate().alpha(0.18f).setDuration(120L).start();
                else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) sheet.root().animate().alpha(1f).setDuration(150L).start();
                pinch.onTouchEvent(e);
                if (pinch.isInProgress()) {
                    moved = true;
                    return true;
                }
                if (act == MotionEvent.ACTION_POINTER_UP) {
                    downX = lastX = e.getRawX();
                    downY = lastY = e.getRawY();
                    return true;
                }
            }
            switch (act) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = e.getRawX();
                    downY = lastY = e.getRawY();
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    boolean was = moved;
                    if (Math.abs(e.getRawX() - downX) > slop || Math.abs(e.getRawY() - downY) > slop) moved = true;
                    if (mode == MOVE && moved) {
                        View v = selected();
                        if (v != null) {
                            Rule rule = ruleForView(v);
                            if (!was) {
                                remember();
                                dragDx = rule.dx;
                                dragDy = rule.dy;
                                Rect start = boxOf(v);
                                dragLeft = start.left;
                                dragTop = start.top;
                            }
                            float wantX = e.getRawX() - downX, wantY = e.getRawY() - downY;
                            float cell = cell();
                            if (cell > 0f) {
                                wantX = nearestLine(dragLeft + wantX, cell) - dragLeft;
                                wantY = nearestLine(dragTop + wantY, cell) - dragTop;
                            }
                            rule.dx = dragDx + wantX;
                            rule.dy = dragDy + wantY;
                            refresh(rule);
                            invalidate();
                        }
                    }
                    lastX = e.getRawX();
                    lastY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (mode == MOVE && moved) {
                        save();
                        sheet.refresh();
                        rebuildTopBar();
                    }
                    if (mode == PICK && !moved) pick(e.getRawX(), e.getRawY());
                    return true;
                default:
                    return true;
            }
        }

        private void pick(float x, float y) {
            hits.clear();
            cursor = 0;
            View root = activity.getWindow().getDecorView();
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                for (int i = group.getChildCount() - 1; i >= 0; i--) {
                    View child = group.getChildAt(i);
                    if (child != this && !isEditorView(child)) collect(child, (int) x, (int) y, 0);
                }
            }
            final Rect size = new Rect();
            final Map<View, Long> area = new HashMap<View, Long>();
            for (WeakReference<View> hit : hits) {
                View v = hit.get();
                area.put(v, v != null && v.getGlobalVisibleRect(size) ? (long) size.width() * size.height() : Long.MAX_VALUE);
            }
            Collections.sort(hits, (m, n) -> Long.compare(area.get(m.get()), area.get(n.get())));
            if (!hits.isEmpty()) collapsed = false;
            sheet.refresh();
            rebuildTopBar();
            invalidate();
        }

        private void collect(View v, int x, int y, int depth) {
            if (depth > 60 || isEditorView(v) || v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.02f) return;
            if (!v.getGlobalVisibleRect(box) || !box.contains(x, y)) return;
            if (v instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) v;
                for (int i = group.getChildCount() - 1; i >= 0; i--) collect(group.getChildAt(i), x, y, depth + 1);
            }
            int w = getWidth(), h = getHeight();
            if (v.getWidth() >= w * 0.98f && v.getHeight() >= h * 0.98f) return;
            hits.add(new WeakReference<View>(v));
        }

        float cell() {
            int across = GRIDS[grid];
            return across == 0 || getWidth() == 0 ? 0f : getWidth() / (float) across;
        }

        private float nearestLine(float from, float cell) { return Math.round(from / cell) * cell; }

        void nudge(int sx, int sy) {
            View v = selected();
            if (v == null) return;
            final float cell = cell();
            final float mx, my;
            if (cell > 0f) {
                Rect at = boxOf(v);
                mx = sx == 0 ? 0f : nextLine(at.left, sx, cell) - at.left;
                my = sy == 0 ? 0f : nextLine(at.top, sy, cell) - at.top;
            } else {
                mx = sx * STEPS[stepAt] * unit;
                my = sy * STEPS[stepAt] * unit;
            }
            edit(r -> { r.dx += mx; r.dy += my; });
        }

        private float nextLine(float from, int way, float cell) {
            double lines = from / cell;
            double next = way > 0 ? Math.floor(lines + 0.01) + 1 : Math.ceil(lines - 0.01) - 1;
            return (float) (next * cell);
        }

        interface Change { void apply(Rule rule); }

        void edit(Change change) {
            View v = selected();
            if (v == null) return;
            remember();
            Rule rule = ruleForView(v);
            change.apply(rule);
            refresh(rule);
            save();
            sheet.refresh();
            rebuildTopBar();
            invalidate();
        }

        void editQuiet(Change change, boolean commit) {
            View v = selected();
            if (v == null) return;
            if (commit) remember();
            Rule rule = ruleForView(v);
            change.apply(rule);
            refresh(rule);
            invalidate();
            if (commit) {
                save();
                rebuildTopBar();
            }
        }

        void step(int by) {
            if (hits.isEmpty()) return;
            cursor = (cursor + by + hits.size()) % hits.size();
            sheet.refresh();
            rebuildTopBar();
            invalidate();
        }

        void resetSelected() {
            View v = selected();
            if (v == null) return;
            remember();
            Rule rule = ruleOf(v);
            if (rule != null) {
                rules.remove(rule.key);
                reindex();
                refresh(rule);
                release(v);
                tracked.remove(v);
                save();
            }
            sheet.refresh();
            rebuildTopBar();
            invalidate();
        }

        private static int onColor(int c) {
            int l = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000;
            return l > 155 ? 0xFF14151A : 0xFFFFFFFF;
        }
    }
}
