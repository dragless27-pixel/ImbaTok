package com.imbatok.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Collapsible 5-tab Inspector Sheet for the Free Live UI Editor ("Свободный редактор").
 * Tabs: 0 = Форма, 1 = Размер, 2 = Жидкость, 3 = Цвета, 4 = Расширенные.
 */
final class ViewEditorSheet {

    private static final int TAB_SHAPE = 0, TAB_SIZE = 1, TAB_GLASS = 2, TAB_COLOR = 3, TAB_ADV = 4;
    private static final String[] TABS = {"Форма", "Размер", "Жидкость", "Цвета", "Расширенные"};

    private final Activity activity;
    private final ViewEditor.Overlay overlay;
    private final LinearLayout card;
    private int activeTab = TAB_SHAPE;
    private boolean cornersExpanded;

    ViewEditorSheet(Activity activity, ViewEditor.Overlay overlay) {
        this.activity = activity;
        this.overlay = overlay;
        card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(8), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF0151822);
        bg.setCornerRadius(dp(26));
        bg.setStroke(Math.max(1, dp(1)), 0x2EFFFFFF);
        card.setBackground(bg);
        if (Build.VERSION.SDK_INT >= 21) card.setElevation(dp(12));
        card.setClickable(true);
    }

    View root() { return card; }

    private int dp(float v) { return overlay.dp(v); }
    private int accent() { return overlay.accent(); }

    void refresh() {
        card.removeAllViews();
        View v = overlay.selected();
        if (overlay.mode == ViewEditor.USE || (v == null && ViewEditor.collapsed)) {
            card.setVisibility(View.GONE);
            ViewEditor.tagEditor(card);
            return;
        }
        card.setVisibility(View.VISIBLE);
        card.addView(buildHeader());
        if (!ViewEditor.collapsed && v != null) {
            card.addView(buildTabStrip());
            ScrollView scroller = new ScrollView(activity) {
                @Override protected void onMeasure(int ws, int hs) {
                    int cap = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.36f);
                    super.onMeasure(ws, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST));
                }
            };
            scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(0, dp(4), 0, dp(4));
            populateTab(content, v);
            scroller.addView(content);
            card.addView(scroller);
        } else if (!ViewEditor.collapsed) {
            card.addView(buildEmptyPrompt());
        }
        ViewEditor.tagEditor(card);
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(2), dp(2), dp(4));

        View v = overlay.selected();
        ViewEditor.Rule r = v == null ? null : ViewEditor.ruleOf(v);
        boolean edited = r != null && !r.empty();

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        String headTitle = v == null
                ? Local.of("Свободный редактор")
                : ViewEditor.title(v) + (edited ? "  ●" : "");
        TextView titleTv = txt(headTitle, 14.5f, ViewEditor.INK, true);
        info.addView(titleTv);
        if (v != null) {
            String sub = v.getClass().getSimpleName() + " · "
                    + Math.round(v.getWidth() / overlay.unit) + "×"
                    + Math.round(v.getHeight() / overlay.unit) + " dp";
            info.addView(txt(sub, 11f, ViewEditor.MUTED, false));
        } else {
            info.addView(txt(Local.of("Правки сохраняются на всех экранах · ") + ViewEditor.count() + Local.of(" правил"), 11f, ViewEditor.MUTED, false));
        }
        info.setOnClickListener(x -> {
            ViewEditor.collapsed = !ViewEditor.collapsed;
            refresh();
        });
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (v != null) {
            if (overlay.hits.size() > 1) {
                row.addView(chipBtn("↑", false, () -> overlay.step(1)));
                row.addView(chipBtn("↓", false, () -> overlay.step(-1)));
            }
            if (edited) {
                row.addView(chipBtn("↺", false, overlay::resetSelected));
            }
        }
        row.addView(chipBtn(ViewEditor.collapsed ? "▲" : "▼", false, () -> {
            ViewEditor.collapsed = !ViewEditor.collapsed;
            refresh();
        }));
        row.addView(chipBtn(Local.of("Сохранить"), true, () -> {
            ViewEditor.save();
            Toast.makeText(activity, Local.of("Сохранено"), Toast.LENGTH_SHORT).show();
            overlay.finish();
        }));
        row.addView(chipBtn("✕", false, () -> {
            ViewEditor.collapsed = true;
            refresh();
        }));
        return row;
    }

    private View buildEmptyPrompt() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(4), dp(6), dp(4), dp(2));
        TextView hint = txt(Local.of("Коснитесь любой кнопки, текста или панели на экране — здесь откроются форма, размер, Liquid Glass, цвета и дерево элементов."), 12.5f, ViewEditor.MUTED, false);
        hint.setMaxLines(3);
        hint.setSingleLine(false);
        box.addView(hint);

        LinearLayout quick = new LinearLayout(activity);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setPadding(0, dp(8), 0, 0);
        quick.addView(pillAction(Local.of("Дерево элементов"), false, this::openTreeDialog), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View g = new View(activity);
        quick.addView(g, new LinearLayout.LayoutParams(dp(8), 1));
        quick.addView(pillAction(Local.of("Пресеты / JSON"), true, this::openPresetsDialog), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(quick);
        return box;
    }

    private View buildTabStrip() {
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(2), 0, dp(6));
        for (int i = 0; i < TABS.length; i++) {
            final int tab = i;
            boolean sel = activeTab == tab;
            TextView tv = new TextView(activity);
            tv.setText(Local.of(TABS[i]));
            tv.setTextSize(12f);
            tv.setSingleLine(true);
            tv.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            tv.setTextColor(sel ? contrastOn(accent()) : ViewEditor.INK);
            tv.setPadding(dp(12), dp(6), dp(12), dp(6));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(sel ? accent() : 0x1EFFFFFF);
            bg.setCornerRadius(dp(16));
            tv.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            tv.setOnClickListener(x -> { activeTab = tab; refresh(); });
            row.addView(tv, lp);
        }
        scroll.addView(row);
        return scroll;
    }

    private void populateTab(LinearLayout out, View v) {
        ViewEditor.Rule r = ViewEditor.ruleOf(v);
        switch (activeTab) {
            case TAB_SHAPE: buildShapeTab(out, v, r); break;
            case TAB_SIZE: buildSizeTab(out, v, r); break;
            case TAB_GLASS: buildGlassTab(out, v, r); break;
            case TAB_COLOR: buildColorTab(out, v, r); break;
            case TAB_ADV: buildAdvTab(out, v, r); break;
        }
    }

    // ---- TAB 0: SHAPE ----
    private void buildShapeTab(LinearLayout out, View v, ViewEditor.Rule r) {
        out.addView(sectionLabel(Local.of("ФОРМА ЭЛЕМЕНТА")));
        int curShape = r == null ? 0 : r.shape;

        LinearLayout grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int rowStart = 0; rowStart < ViewEditor.SHAPE_NAMES.length; rowStart += 3) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 3 && rowStart + c < ViewEditor.SHAPE_NAMES.length; c++) {
                final int idx = rowStart + c;
                boolean sel = curShape == idx;
                TextView tile = new TextView(activity);
                tile.setText(Local.of(ViewEditor.SHAPE_NAMES[idx]));
                tile.setTextSize(11.5f);
                tile.setGravity(Gravity.CENTER);
                tile.setSingleLine(true);
                tile.setTextColor(sel ? contrastOn(accent()) : ViewEditor.INK);
                tile.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
                tile.setPadding(dp(4), dp(8), dp(4), dp(8));
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(sel ? accent() : 0x19FFFFFF);
                bg.setCornerRadius(dp(idx == ViewEditor.SHAPE_RECT ? 4 : (idx == ViewEditor.SHAPE_PILL || idx == ViewEditor.SHAPE_CIRCLE ? 20 : 12)));
                if (sel) bg.setStroke(Math.max(1, dp(1)), 0x66FFFFFF);
                tile.setBackground(bg);
                tile.setOnClickListener(x -> overlay.edit(rule -> rule.shape = idx));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(2), dp(2), dp(2), dp(2));
                row.addView(tile, lp);
            }
            grid.addView(row);
        }
        out.addView(grid);

        float cr = r != null && r.cornerRadius >= 0f ? r.cornerRadius : 16f;
        out.addView(sliderRow(Local.of("Скругление углов"), cr, 0f, 48f, "%.0f dp", false, (val, commit) ->
                overlay.editQuiet(rule -> { rule.cornerRadius = val; if (rule.shape == ViewEditor.SHAPE_DEFAULT) rule.shape = ViewEditor.SHAPE_ROUNDED; }, commit)));

        out.addView(pillAction(cornersExpanded ? Local.of("Скрыть отдельные углы ▴") : Local.of("Отдельные углы (TL / TR / BL / BR) ▾"), false, () -> {
            cornersExpanded = !cornersExpanded;
            refresh();
        }));
        if (cornersExpanded) {
            out.addView(sliderRow("Верх-лево (TL)", r != null && r.cornerTL >= 0f ? r.cornerTL : cr, 0f, 48f, "%.0f dp", false,
                    (val, commit) -> overlay.editQuiet(rule -> rule.cornerTL = val, commit)));
            out.addView(sliderRow("Верх-право (TR)", r != null && r.cornerTR >= 0f ? r.cornerTR : cr, 0f, 48f, "%.0f dp", false,
                    (val, commit) -> overlay.editQuiet(rule -> rule.cornerTR = val, commit)));
            out.addView(sliderRow("Низ-лево (BL)", r != null && r.cornerBL >= 0f ? r.cornerBL : cr, 0f, 48f, "%.0f dp", false,
                    (val, commit) -> overlay.editQuiet(rule -> rule.cornerBL = val, commit)));
            out.addView(sliderRow("Низ-право (BR)", r != null && r.cornerBR >= 0f ? r.cornerBR : cr, 0f, 48f, "%.0f dp", false,
                    (val, commit) -> overlay.editQuiet(rule -> rule.cornerBR = val, commit)));
        }

        float sw = r == null ? 0f : r.strokeWidth;
        out.addView(sliderRow(Local.of("Толщина обводки"), sw, 0f, 6f, "%.1f dp", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.strokeWidth = val, commit)));

        float el = r != null && r.elevation >= 0f ? r.elevation : 0f;
        out.addView(sliderRow(Local.of("Тень / Подъём"), el, 0f, 24f, "%.0f dp", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.elevation = val, commit)));
    }

    // ---- TAB 1: SIZE & LAYOUT ----
    private void buildSizeTab(LinearLayout out, View v, ViewEditor.Rule r) {
        out.addView(sectionLabel(Local.of("МАСШТАБ И РАЗМЕРЫ")));
        float sx = r == null ? 1f : r.scaleX;
        float sy = r == null ? 1f : r.scaleY;
        out.addView(sliderRow(Local.of("Масштаб X"), sx, 0.3f, 3.0f, "%.2f×", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.scaleX = val, commit)));
        out.addView(sliderRow(Local.of("Масштаб Y"), sy, 0.3f, 3.0f, "%.2f×", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.scaleY = val, commit)));

        float curW = r != null && r.widthDp >= 0f ? r.widthDp : Math.max(16f, Math.round(v.getWidth() / overlay.unit));
        float curH = r != null && r.heightDp >= 0f ? r.heightDp : Math.max(16f, Math.round(v.getHeight() / overlay.unit));
        out.addView(sliderRow(Local.of("Ширина (dp)"), Math.min(420f, curW), 16f, 420f, "%.0f dp", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.widthDp = val, commit)));
        out.addView(sliderRow(Local.of("Высота (dp)"), Math.min(420f, curH), 16f, 420f, "%.0f dp", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.heightDp = val, commit)));

        if (r != null && (r.widthDp >= 0f || r.heightDp >= 0f)) {
            out.addView(pillAction(Local.of("Вернуть авто-ширину и высоту"), false, () ->
                    overlay.edit(rule -> { rule.widthDp = -1f; rule.heightDp = -1f; })));
        }

        float rot = r == null ? 0f : r.rotation;
        out.addView(sliderRow(Local.of("Поворот"), rot, -180f, 180f, "%.0f°", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.rotation = val, commit)));

        float pad = r != null && r.paddingDp >= 0f ? r.paddingDp : 0f;
        out.addView(sliderRow(Local.of("Внутренний отступ"), pad, 0f, 32f, "%.0f dp", false, (val, commit) ->
                overlay.editQuiet(rule -> rule.paddingDp = val, commit)));

        out.addView(sectionLabel(Local.of("СДВИГ И ВИДИМОСТЬ")));
        LinearLayout dpad = new LinearLayout(activity);
        dpad.setOrientation(LinearLayout.HORIZONTAL);
        dpad.setGravity(Gravity.CENTER_VERTICAL);
        dpad.addView(chipBtn("◀", false, () -> overlay.nudge(-1, 0)));
        dpad.addView(chipBtn("▲", false, () -> overlay.nudge(0, -1)));
        dpad.addView(chipBtn("▼", false, () -> overlay.nudge(0, 1)));
        dpad.addView(chipBtn("▶", false, () -> overlay.nudge(1, 0)));
        dpad.addView(chipBtn("0,0", true, () -> overlay.edit(rule -> { rule.dx = 0f; rule.dy = 0f; })));
        String[] steps = {"1dp", "5dp", "20dp"};
        dpad.addView(chipBtn(steps[ViewEditor.stepAt], false, () -> {
            ViewEditor.stepAt = (ViewEditor.stepAt + 1) % ViewEditor.STEPS.length;
            refresh();
        }));
        out.addView(dpad);

        int vis = r == null ? ViewEditor.VIS_VISIBLE : r.visibility;
        String[] visNames = {Local.of("Видим"), Local.of("Скрыт"), Local.of("Убран (GONE)")};
        LinearLayout visRow = new LinearLayout(activity);
        visRow.setOrientation(LinearLayout.HORIZONTAL);
        visRow.setPadding(0, dp(6), 0, 0);
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            boolean sel = vis == mode;
            TextView b = pillAction(visNames[i], sel, () -> overlay.edit(rule -> rule.visibility = mode));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            visRow.addView(b, lp);
        }
        out.addView(visRow);
    }

    // ---- TAB 2: LIQUID GLASS ----
    private void buildGlassTab(LinearLayout out, View v, ViewEditor.Rule r) {
        boolean on = r != null && r.glassEnabled;
        out.addView(sectionLabel(Local.of("МАТЕРИАЛ ЖИДКОГО СТЕКЛА (LIQUID GLASS)")));

        TextView toggle = pillAction(on ? Local.of("✓ Жидкое стекло включено") : Local.of("Включить Liquid Glass на этом элементе"), on, () ->
                overlay.edit(rule -> rule.glassEnabled = !rule.glassEnabled));
        out.addView(toggle);

        // 3 One-Tap Material Presets
        LinearLayout presets = new LinearLayout(activity);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        presets.setPadding(0, dp(6), 0, dp(2));
        presets.addView(presetGlassBtn(Local.of("Кристалл"), 0.85f, 1.35f, 1.45f, 1.30f, 0.14f));
        presets.addView(presetGlassBtn(Local.of("Мороз"), 1.65f, 0.80f, 0.60f, 0.90f, 0.42f));
        presets.addView(presetGlassBtn(Local.of("Неон"), 1.05f, 1.50f, 1.85f, 1.60f, 0.26f));
        out.addView(presets);

        float blur = r == null ? 1.0f : r.glassBlur;
        float refract = r == null ? 1.0f : r.glassRefract;
        float disp = r == null ? 1.0f : r.glassDispersion;
        float spec = r == null ? 1.0f : r.glassSpecular;
        float tint = r == null ? 0.28f : r.glassTint;

        out.addView(sliderRow(Local.of("Размытие фона"), blur, 0.2f, 2.0f, "%.2f×", false, (val, commit) ->
                overlay.editQuiet(rule -> { rule.glassEnabled = true; rule.glassBlur = val; }, commit)));
        out.addView(sliderRow(Local.of("Сила преломления"), refract, 0.0f, 2.0f, "%.2f×", false, (val, commit) ->
                overlay.editQuiet(rule -> { rule.glassEnabled = true; rule.glassRefract = val; }, commit)));
        out.addView(sliderRow(Local.of("Хроматическая дисперсия"), disp, 0.0f, 2.0f, "%.2f×", false, (val, commit) ->
                overlay.editQuiet(rule -> { rule.glassEnabled = true; rule.glassDispersion = val; }, commit)));
        out.addView(sliderRow(Local.of("Яркость бликов"), spec, 0.0f, 2.0f, "%.2f×", false, (val, commit) ->
                overlay.editQuiet(rule -> { rule.glassEnabled = true; rule.glassSpecular = val; }, commit)));
        out.addView(sliderRow(Local.of("Плотность оттенка"), tint, 0.04f, 0.85f, "%.0f%%", true, (val, commit) ->
                overlay.editQuiet(rule -> { rule.glassEnabled = true; rule.glassTint = val; }, commit)));
    }

    private View presetGlassBtn(String name, final float b, final float rf, final float d, final float sp, final float t) {
        TextView btn = pillAction(name, false, () -> overlay.edit(rule -> {
            rule.glassEnabled = true;
            rule.glassBlur = b;
            rule.glassRefract = rf;
            rule.glassDispersion = d;
            rule.glassSpecular = sp;
            rule.glassTint = t;
        }));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        btn.setLayoutParams(lp);
        return btn;
    }

    // ---- TAB 3: COLORS & TYPOGRAPHY ----
    private void buildColorTab(LinearLayout out, View v, ViewEditor.Rule r) {
        out.addView(sectionLabel(Local.of("ЦВЕТА (КОСНИТЕСЬ КРУГА)")));
        LinearLayout circles = new LinearLayout(activity);
        circles.setOrientation(LinearLayout.HORIZONTAL);
        circles.setPadding(0, dp(4), 0, dp(4));

        circles.addView(colorCircleBtn(Local.of("Фон"), r != null && r.fill != null ? r.fill : 0xFF282C3D, () -> pickColor(0, r)));
        circles.addView(colorCircleBtn(Local.of("Градиент"), r != null && r.fillEnd != null ? r.fillEnd : 0xFF6B4EFF, () -> pickColor(1, r)));
        if (v instanceof TextView) {
            circles.addView(colorCircleBtn(Local.of("Текст"), r != null && r.text != null ? r.text : ((TextView) v).getCurrentTextColor(), () -> pickColor(2, r)));
        }
        if (v instanceof ImageView) {
            circles.addView(colorCircleBtn(Local.of("Иконка"), r != null && r.icon != null ? r.icon : Accent.colour(), () -> pickColor(3, r)));
        }
        circles.addView(colorCircleBtn(Local.of("Обводка"), r != null && r.strokeColor != null ? r.strokeColor : Accent.colour(), () -> pickColor(4, r)));
        out.addView(circles);

        if (r != null && r.fillEnd != null) {
            LinearLayout angRow = new LinearLayout(activity);
            angRow.setOrientation(LinearLayout.HORIZONTAL);
            int[] angles = {0, 45, 90, 135};
            for (final int a : angles) {
                TextView btn = pillAction(a + "°", r.gradientAngle == a, () -> overlay.edit(rule -> rule.gradientAngle = a));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(2), 0, dp(2), 0);
                angRow.addView(btn, lp);
            }
            out.addView(angRow);
        }

        float op = r == null ? 1.0f : r.alpha;
        out.addView(sliderRow(Local.of("Прозрачность элемента"), op, 0.05f, 1.0f, "%.0f%%", true, (val, commit) ->
                overlay.editQuiet(rule -> rule.alpha = val, commit)));

        if (v instanceof TextView) {
            out.addView(sectionLabel(Local.of("ТИПОГРАФИКА ТЕКСТА")));
            float curSp = r != null && r.textSizeSp > 0f ? r.textSizeSp : ((TextView) v).getTextSize() / overlay.unit;
            out.addView(sliderRow(Local.of("Размер текста"), Math.max(8f, Math.min(36f, curSp)), 8f, 36f, "%.0f sp", false, (val, commit) ->
                    overlay.editQuiet(rule -> rule.textSizeSp = val, commit)));

            int bMode = r == null ? 0 : r.textBold;
            LinearLayout bRow = new LinearLayout(activity);
            bRow.setOrientation(LinearLayout.HORIZONTAL);
            String[] bNames = {Local.of("Авто"), Local.of("Жирный"), Local.of("Обычный")};
            for (int i = 0; i < 3; i++) {
                final int bm = i;
                TextView btn = pillAction(bNames[i], bMode == bm, () -> overlay.edit(rule -> rule.textBold = bm));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(dp(2), 0, dp(2), 0);
                bRow.addView(btn, lp);
            }
            out.addView(bRow);
        }
    }

    private void pickColor(final int role, ViewEditor.Rule r) {
        final View v = overlay.selected();
        if (v == null) return;
        int init = Accent.colour();
        if (r != null) {
            if (role == 0 && r.fill != null) init = r.fill;
            else if (role == 1 && r.fillEnd != null) init = r.fillEnd;
            else if (role == 2 && r.text != null) init = r.text;
            else if (role == 3 && r.icon != null) init = r.icon;
            else if (role == 4 && r.strokeColor != null) init = r.strokeColor;
        }
        String[] titles = {Local.of("Цвет фона"), Local.of("Второй цвет градиента"), Local.of("Цвет текста"), Local.of("Цвет значка"), Local.of("Цвет обводки")};
        Skin skin = Skin.remembered(activity);
        ColorWheelPicker.show(activity, skin, titles[role], init, true, picked -> {
            overlay.edit(rule -> {
                if (role == 0) rule.fill = picked;
                else if (role == 1) rule.fillEnd = picked;
                else if (role == 2) rule.text = picked;
                else if (role == 3) rule.icon = picked;
                else {
                    rule.strokeColor = picked;
                    if (rule.strokeWidth <= 0f) rule.strokeWidth = 1.5f;
                }
            });
        });
    }

    // ---- TAB 4: ADVANCED ----
    private void buildAdvTab(LinearLayout out, final View v, final ViewEditor.Rule r) {
        out.addView(sectionLabel(Local.of("ИНСТРУМЕНТЫ И ПРОФИЛИ")));

        LinearLayout row1 = new LinearLayout(activity);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(pillAction(Local.of("Копировать стиль"), false, () -> {
            if (r == null) { Toast.makeText(activity, Local.of("Сначала измените элемент"), Toast.LENGTH_SHORT).show(); return; }
            ViewEditor.Rule copy = new ViewEditor.Rule("", "");
            copy.copyStyleFrom(r);
            ViewEditor.clipboardStyle = copy;
            Toast.makeText(activity, Local.of("Стиль скопирован"), Toast.LENGTH_SHORT).show();
        }), half());
        row1.addView(pillAction(Local.of("Вставить стиль"), ViewEditor.clipboardStyle != null, () -> {
            if (ViewEditor.clipboardStyle == null) return;
            overlay.edit(rule -> rule.copyStyleFrom(ViewEditor.clipboardStyle));
        }), half());
        out.addView(row1);

        LinearLayout row2 = new LinearLayout(activity);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(6), 0, 0);
        row2.addView(pillAction(Local.of("Ко всем похожим"), false, () -> {
            if (r == null) return;
            ViewEditor.applyToSiblings(v, r);
            Toast.makeText(activity, Local.of("Применено к соседним элементам"), Toast.LENGTH_SHORT).show();
            refresh();
        }), half());
        row2.addView(pillAction(ViewEditor.guides ? Local.of("Гиды: Вкл") : Local.of("Гиды: Выкл"), ViewEditor.guides, () -> {
            ViewEditor.guides = !ViewEditor.guides;
            overlay.invalidate();
            refresh();
        }), half());
        out.addView(row2);

        LinearLayout row3 = new LinearLayout(activity);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        row3.setPadding(0, dp(6), 0, 0);
        row3.addView(pillAction(Local.of("Дерево View"), false, this::openTreeDialog), half());
        row3.addView(pillAction(Local.of("Пресеты (") + ViewEditor.listPresets().size() + ")", false, this::openPresetsDialog), half());
        out.addView(row3);

        LinearLayout row4 = new LinearLayout(activity);
        row4.setOrientation(LinearLayout.HORIZONTAL);
        row4.setPadding(0, dp(6), 0, 0);
        row4.addView(pillAction(Local.of("Изменённые (") + ViewEditor.count() + ")", false, this::openModifiedDialog), half());
        TextView resetAllBtn = pillAction(Local.of("Сбросить всё"), false, this::askResetAll);
        resetAllBtn.setTextColor(ViewEditor.DANGER);
        row4.addView(resetAllBtn, half());
        out.addView(row4);
    }

    // ---- MODALS: TREE / PRESETS / MODIFIED ----

    void openTreeDialog() {
        final List<View> nodes = new ArrayList<View>();
        final List<String> labels = new ArrayList<String>();
        View root = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        View sel = overlay.selected();
        if (sel != null) {
            View cur = sel;
            List<View> chain = new ArrayList<View>();
            for (int i = 0; i < 6 && cur != null; i++) {
                chain.add(0, cur);
                cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
            }
            for (int i = 0; i < chain.size(); i++) {
                View node = chain.get(i);
                if (ViewEditor.isEditorView(node)) continue;
                nodes.add(node);
                String indent = i == 0 ? "" : (i == 1 ? "└ " : "  └ ");
                labels.add(indent + ViewEditor.title(node) + (node == sel ? "  ◀" : ""));
            }
            if (sel instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) sel;
                for (int i = 0; i < Math.min(20, g.getChildCount()); i++) {
                    View ch = g.getChildAt(i);
                    if (ViewEditor.isEditorView(ch)) continue;
                    nodes.add(ch);
                    labels.add("    • " + ViewEditor.title(ch));
                }
            }
        } else if (root instanceof ViewGroup) {
            collectVisibleNodes(root, 0, nodes, labels);
        }
        if (labels.isEmpty()) {
            Toast.makeText(activity, Local.of("Элементы не найдены"), Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(Local.of("Иерархия элементов"))
                .setItems(labels.toArray(new String[0]), (d, which) -> overlay.selectExact(nodes.get(which)))
                .setNegativeButton(Local.of("Закрыть"), null)
                .show();
    }

    private static void collectVisibleNodes(View v, int depth, List<View> nodes, List<String> labels) {
        if (v == null || depth > 5 || nodes.size() >= 40 || ViewEditor.isEditorView(v)) return;
        if (v.getVisibility() == View.VISIBLE && v.getWidth() > 0 && v.getHeight() > 0 && depth > 0) {
            StringBuilder ind = new StringBuilder();
            for (int i = 1; i < depth; i++) ind.append("  ");
            nodes.add(v);
            labels.add(ind + ViewEditor.title(v));
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectVisibleNodes(g.getChildAt(i), depth + 1, nodes, labels);
        }
    }

    private void openModifiedDialog() {
        final List<ViewEditor.Rule> changed = new ArrayList<ViewEditor.Rule>();
        for (ViewEditor.Rule rule : ViewEditor.rules.values()) if (!rule.empty()) changed.add(rule);
        if (changed.isEmpty()) {
            Toast.makeText(activity, Local.of("Изменённых элементов пока нет"), Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = new String[changed.size()];
        for (int i = 0; i < items.length; i++) {
            ViewEditor.Rule r = changed.get(i);
            items[i] = r.label + (r.glassEnabled ? " · Glass" : "") + (r.shape > 0 ? " · " + ViewEditor.SHAPE_NAMES[r.shape] : "");
        }
        new AlertDialog.Builder(activity)
                .setTitle(Local.of("Нажмите для сброса элемента"))
                .setItems(items, (d, which) -> {
                    ViewEditor.remember();
                    ViewEditor.Rule r = changed.get(which);
                    ViewEditor.rules.remove(r.key);
                    ViewEditor.reindex();
                    ViewEditor.refresh(r);
                    ViewEditor.save();
                    refresh();
                    overlay.invalidate();
                })
                .setNegativeButton(Local.of("Закрыть"), null)
                .show();
    }

    private void openPresetsDialog() {
        List<String> names = ViewEditor.listPresets();
        List<String> actions = new ArrayList<String>();
        actions.add(Local.of("＋ Сохранить текущий стиль как пресет"));
        actions.add(Local.of("↗ Экспорт правил в буфер (JSON)"));
        actions.add(Local.of("↙ Импорт правил из буфера (JSON)"));
        for (String n : names) actions.add(Local.of("Пресет: ") + n);

        new AlertDialog.Builder(activity)
                .setTitle(Local.of("Пресеты Свободного редактора"))
                .setItems(actions.toArray(new String[0]), (d, which) -> {
                    if (which == 0) askSavePreset();
                    else if (which == 1) {
                        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("ImbaTok Editor", ViewEditor.exportJson()));
                        Toast.makeText(activity, Local.of("JSON скопирован"), Toast.LENGTH_SHORT).show();
                    } else if (which == 2) {
                        askImportJson();
                    } else {
                        String pName = names.get(which - 3);
                        if (ViewEditor.loadPreset(pName)) {
                            Toast.makeText(activity, Local.of("Пресет применён: ") + pName, Toast.LENGTH_SHORT).show();
                            refresh();
                            overlay.invalidate();
                        }
                    }
                })
                .setNegativeButton(Local.of("Закрыть"), null)
                .show();
    }

    private void askSavePreset() {
        final EditText et = new EditText(activity);
        et.setHint(Local.of("Название пресета"));
        et.setSingleLine(true);
        new AlertDialog.Builder(activity)
                .setTitle(Local.of("Сохранить пресет"))
                .setView(et)
                .setPositiveButton(Local.of("Сохранить"), (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (!n.isEmpty()) {
                        ViewEditor.savePreset(n);
                        Toast.makeText(activity, Local.of("Сохранено: ") + n, Toast.LENGTH_SHORT).show();
                        refresh();
                    }
                })
                .setNegativeButton(Local.of("Отмена"), null)
                .show();
    }

    private void askImportJson() {
        final EditText et = new EditText(activity);
        et.setHint("{...}");
        new AlertDialog.Builder(activity)
                .setTitle(Local.of("Вставьте JSON правил"))
                .setView(et)
                .setPositiveButton(Local.of("Импортировать"), (d, w) -> {
                    if (ViewEditor.importJson(et.getText().toString())) {
                        Toast.makeText(activity, Local.of("Правила применены"), Toast.LENGTH_SHORT).show();
                        refresh();
                        overlay.invalidate();
                    } else {
                        Toast.makeText(activity, Local.of("Некорректный JSON"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(Local.of("Отмена"), null)
                .show();
    }

    private void askResetAll() {
        new AlertDialog.Builder(activity)
                .setTitle(Local.of("Сбросить все правки редактора?"))
                .setMessage(Local.of("Все изменённые кнопки и панели вернутся в исходный вид."))
                .setPositiveButton(Local.of("Сбросить"), (d, w) -> {
                    ViewEditor.resetAll();
                    overlay.hits.clear();
                    refresh();
                    overlay.invalidate();
                })
                .setNegativeButton(Local.of("Отмена"), null)
                .show();
    }

    // ---- UI PRIMITIVES ----

    private interface SliderCallback {
        void onValue(float val, boolean commit);
    }

    private View sliderRow(String title, float val, final float min, final float max, final String fmt, final boolean percent, final SliderCallback cb) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, dp(6), 0, dp(2));

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(txt(title, 12f, ViewEditor.INK, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView valTv = txt(formatVal(fmt, val, percent), 11.5f, accent(), true);
        top.addView(valTv);
        wrap.addView(top);

        SeekBar sb = new SeekBar(activity);
        sb.setMax(100);
        float clamped = Math.max(min, Math.min(max, val));
        sb.setProgress(Math.round((clamped - min) * 100f / Math.max(0.001f, max - min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            float latest = clamped;
            @Override public void onProgressChanged(SeekBar seekBar, int p, boolean fromUser) {
                if (!fromUser) return;
                latest = min + (max - min) * (p / 100f);
                valTv.setText(formatVal(fmt, latest, percent));
                cb.onValue(latest, false);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { ViewEditor.remember(); }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                cb.onValue(latest, true);
            }
        });
        wrap.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private static String formatVal(String fmt, float val, boolean percent) {
        return String.format(Locale.US, fmt, percent ? val * 100f : val);
    }

    private View colorCircleBtn(String label, final int color, final Runnable onClick) {
        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(4), dp(2), dp(4), dp(2));

        View dot = new View(activity) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float r = Math.min(getWidth(), getHeight()) / 2f - dp(2);
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                c.drawCircle(getWidth() / 2f, getHeight() / 2f, r, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, overlay.unit * 1.4f));
                p.setColor(0x88FFFFFF);
                c.drawCircle(getWidth() / 2f, getHeight() / 2f, r, p);
            }
        };
        col.addView(dot, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView lb = txt(label, 10.5f, ViewEditor.MUTED, false);
        lb.setPadding(0, dp(3), 0, 0);
        col.addView(lb);
        col.setOnClickListener(x -> onClick.run());
        return col;
    }

    private View sectionLabel(String words) {
        TextView tv = txt(words, 10.5f, ViewEditor.MUTED, true);
        tv.setLetterSpacing(0.08f);
        tv.setPadding(dp(2), dp(8), 0, dp(4));
        return tv;
    }

    private TextView txt(String words, float sp, int color, boolean bold) {
        TextView tv = new TextView(activity);
        tv.setText(words);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    private View chipBtn(String label, boolean strong, final Runnable action) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(strong ? contrastOn(accent()) : ViewEditor.INK);
        tv.setPadding(dp(9), dp(5), dp(9), dp(5));
        GradientDrawable d = new GradientDrawable();
        d.setColor(strong ? accent() : 0x24FFFFFF);
        d.setCornerRadius(dp(14));
        tv.setBackground(d);
        tv.setOnClickListener(x -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView pillAction(String label, boolean active, final Runnable action) {
        TextView tv = new TextView(activity);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(active ? contrastOn(accent()) : ViewEditor.INK);
        tv.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        tv.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable d = new GradientDrawable();
        d.setColor(active ? accent() : 0x1EFFFFFF);
        d.setCornerRadius(dp(16));
        tv.setBackground(d);
        tv.setOnClickListener(x -> action.run());
        return tv;
    }

    private LinearLayout.LayoutParams half() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        return lp;
    }

    private static int contrastOn(int c) {
        int l = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000;
        return l > 155 ? 0xFF14151A : 0xFFFFFFFF;
    }
}
