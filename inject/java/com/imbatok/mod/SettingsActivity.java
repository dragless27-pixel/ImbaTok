package com.imbatok.mod;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * ImbaTok 3.0 Studio — complete Material 3 Expressive, Material You & Liquid Glass
 * configuration hub with live UI editor integration, visual color wheel themes,
 * and GitHub crash reporting.
 */
public class SettingsActivity extends Activity {

    static final String OPEN_PLUGIN = "imbatok_open_plugin";
    static final String OPEN_STYLE = "imbatok_open_style";

    private static final int CREATE_BACKUP = 0x4D42;
    private static final int PICK_BACKUP = 0x4D49;
    private static final int PICK_FONT = 0x4D46;
    private static final int PICK_EMOJI = 0x4D45;
    private static final int PICK_PLUGIN = 0x4D50;
    private static final int PICK_STYLE = 0x4D55;
    private static final int CREATE_STYLE = 0x4D56;
    private static final int PICK_BANNER = 0x4D57;

    private static final String KEY_RESTART_PENDING = "imbatok_restart_pending";

    private Skin skin;
    private FrameLayout root;
    private ScrollView page;
    private LinearLayout column;
    private View dockHost;
    private View restartBanner;
    private EditText searchBox;
    private LinearLayout searchResultsBox;

    private int activeTab = 0; // 0: Home, 1: Design, 2: Features, 3: System
    private String subPage = ""; // "", "country", "flags", "plugins", "plugin_detail", "diary", "crashes", "stats"
    private Plugins.Info openPluginInfo;
    private Bundle statsBundle;
    private String searchQuery = "";
    private String flagQuery = "";
    private int savedScrollY = 0;
    private int topInsetPx = 0;
    private int bottomInsetPx = 0;
    private boolean restartBannerHidden = false;
    private final boolean[] designOpen = {true, false, false, false, false, false, false};

    // =========================================================================
    //  External Contracts
    // =========================================================================

    private static volatile boolean restartPending = false;
    private boolean pinUnlocked = false;

    static void restartOwed() {
        restartPending = true;
    }

    void accountAppearanceChanged() {
        skin = Skin.forSettings(this);
        rebuild();
    }

    void tutorialStep(int step) {
        if (step <= 1) activeTab = 1;
        else if (step == 2) activeTab = 2;
        else activeTab = 3;
        subPage = "";
        rebuild();
    }

    private void markRestartNeeded() {
        restartBannerHidden = false;
        restartOwed();
        updateRestartBar();
    }

    private boolean isRestartPending() {
        return restartPending;
    }

    // =========================================================================
    //  Lifecycle
    // =========================================================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ImbaTok.attach(this);
        skin = Skin.forSettings(this);
        int bg = Design.pageColour(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(bg));
        getWindow().getDecorView().setBackgroundColor(bg);
        dressWindow();

        root = new FrameLayout(this);
        page = new ScrollView(this);
        page.setFillViewport(true);
        page.setVerticalScrollBarEnabled(false);

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        page.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (Build.VERSION.SDK_INT >= 20) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                    topInsetPx = sys.top;
                    bottomInsetPx = sys.bottom;
                } else {
                    topInsetPx = insets.getSystemWindowInsetTop();
                    bottomInsetPx = insets.getSystemWindowInsetBottom();
                }
                applyInsetsPadding();
                return insets;
            });
        }

        setContentView(root);
        openStats(getIntent());
        openPluginFile(getIntent());
        openStyleFile(getIntent());
        String pin = ImbaFeatures.pinCode();
        if (pin.isEmpty() || pinUnlocked) {
            rebuild();
            if (getIntent().getBooleanExtra("imbatok_tutorial", false)) {
                root.postDelayed(() -> Tutorial.show(this), 320L);
            } else {
                root.postDelayed(() -> CrashReports.maybePromptPending(this), 420L);
            }
        } else {
            showPinLockDialog(pin);
        }
    }

    private void showPinLockDialog(final String expectedPin) {
        column.removeAllViews();
        Panel p = Panel.with(this, skin, Local.of("Вход в ImbaTok Studio"));
        p.text(Local.of("Введите установленный PIN-код для доступа к настройкам"));
        final EditText pinField = p.field("PIN");
        pinField.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        p.primary(Local.of("Открыть"), () -> {
            if (expectedPin.equals(pinField.getText().toString().trim())) {
                pinUnlocked = true;
                rebuild();
            } else {
                Toast.makeText(this, Local.of("Неверный PIN-код"), Toast.LENGTH_SHORT).show();
                finish();
            }
        });
        p.quiet(Text.CANCEL, this::finish);
        p.show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        openStats(intent);
        openPluginFile(intent);
        openStyleFile(intent);
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ImbaTok.attach(this);
        skin = Skin.forSettings(this);
        dressWindow();
    }

    @Override
    public void onBackPressed() {
        if (!subPage.isEmpty()) {
            if ("plugin_detail".equals(subPage)) subPage = "plugins";
            else subPage = "";
            savedScrollY = 0;
            rebuild();
            return;
        }
        if (!searchQuery.isEmpty()) {
            searchQuery = "";
            if (searchBox != null) searchBox.setText("");
            rebuild();
            return;
        }
        if (activeTab != 0) {
            activeTab = 0;
            savedScrollY = 0;
            rebuild();
            return;
        }
        super.onBackPressed();
    }

    private void dressWindow() {
        skin = Skin.forSettings(this);
        Window w = getWindow();
        if (w == null) return;
        int pageColor = Design.pageColour(this);
        Design.page(this, root != null ? root : w.getDecorView(), pageColor);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 23) {
            View decor = w.getDecorView();
            int flags = decor.getSystemUiVisibility();
            boolean lightBg = StudioComponents.luminance(pageColor) > 0.56f && !Design.frosted();
            if (lightBg) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                if (lightBg) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    private void applyInsetsPadding() {
        int top = Math.max(dp(12), topInsetPx + dp(8));
        int bot = bottomInsetPx + dp(96);
        column.setPadding(0, top, 0, bot);
        if (dockHost != null && dockHost.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) dockHost.getLayoutParams();
            lp.bottomMargin = bottomInsetPx + dp(14);
            dockHost.setLayoutParams(lp);
        }
        if (restartBanner != null && restartBanner.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) restartBanner.getLayoutParams();
            lp.bottomMargin = bottomInsetPx + dp(82);
            restartBanner.setLayoutParams(lp);
        }
    }

    private int accent() {
        int a = AppearanceColors.get(AppearanceColors.ACCENT);
        if (a != 0) return a;
        int c = Accent.colour();
        return c != 0 ? c : 0xFF7C5CFF;
    }

    private void rebuild() {
        if (page != null) savedScrollY = page.getScrollY();
        skin = Skin.forSettings(this);
        dressWindow();

        column.removeAllViews();
        if (dockHost != null) {
            root.removeView(dockHost);
            dockHost = null;
        }
        if (restartBanner != null) {
            root.removeView(restartBanner);
            restartBanner = null;
        }

        column.addView(buildStudioHeader());

        if ("stats".equals(subPage) && statsBundle != null) {
            buildStatsView();
        } else if ("country".equals(subPage)) {
            buildCountryPickerView();
        } else if ("flags".equals(subPage)) {
            buildFlagsView();
        } else if ("plugins".equals(subPage)) {
            buildPluginsView();
        } else if ("plugin_detail".equals(subPage) && openPluginInfo != null) {
            buildPluginSettingsView(openPluginInfo);
        } else if ("crashes".equals(subPage)) {
            buildCrashesView();
        } else if ("diary".equals(subPage)) {
            buildDiaryView();
        } else {
            column.addView(buildSearchBar());
            if (!searchQuery.trim().isEmpty()) {
                searchResultsBox = new LinearLayout(this);
                searchResultsBox.setOrientation(LinearLayout.VERTICAL);
                column.addView(searchResultsBox);
                populateSearchResults();
            } else if (activeTab == 0) {
                buildHomeTab();
            } else if (activeTab == 1) {
                buildDesignTab();
            } else if (activeTab == 2) {
                buildFeaturesTab();
            } else {
                buildSystemTab();
            }
            dockHost = buildDockOverlay();
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            dlp.leftMargin = dp(16);
            dlp.rightMargin = dp(16);
            dlp.bottomMargin = bottomInsetPx + dp(14);
            root.addView(dockHost, dlp);
        }

        updateRestartBar();
        applyInsetsPadding();
        Fonts.applyTree(root);

        final int targetY = savedScrollY;
        page.post(() -> {
            if (page != null) page.scrollTo(0, targetY);
        });
    }

    // =========================================================================
    //  Header & Search & Floating Dock
    // =========================================================================

    private View buildStudioHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(6), dp(18), dp(12));

        if (!subPage.isEmpty()) {
            ImageView back = new ImageView(this);
            back.setImageDrawable(SettingsGlyph.make("arrow_back", skin.text));
            back.setPadding(dp(8), dp(8), dp(8), dp(8));
            back.setBackground(StudioComponents.roundedRect(
                    Expressive.mix(skin.card, skin.text, 0.08f), dpf(14f), 0, 0));
            back.setOnClickListener(v -> {
                Motion.press(v);
                onBackPressed();
            });
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            bLp.rightMargin = dp(12);
            bar.addView(back, bLp);
        }

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);

        TextView headline = new TextView(this);
        headline.setText(headerTitle());
        headline.setTextColor(skin.text);
        headline.setTextSize(TypedValue.COMPLEX_UNIT_SP, subPage.isEmpty() ? 22f : 19f);
        headline.setTypeface(Typeface.DEFAULT_BOLD);
        headline.setSingleLine(true);
        headline.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(headline);

        TextView sub = new TextView(this);
        sub.setText(headerSubtitle());
        sub.setTextColor(skin.muted());
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(sub);

        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Top Free Live UI Editor Quick Pill
        if (subPage.isEmpty()) {
            LinearLayout editPill = new LinearLayout(this);
            editPill.setOrientation(LinearLayout.HORIZONTAL);
            editPill.setGravity(Gravity.CENTER_VERTICAL);
            editPill.setPadding(dp(12), dp(8), dp(14), dp(8));
            int a = accent();
            editPill.setBackground(StudioComponents.roundedRect(
                    Expressive.mix(skin.card, a, skin.dark() ? 0.28f : 0.16f),
                    dpf(20f), (a & 0x00FFFFFF) | 0x66000000, dp(1f)));

            ImageView eIcon = new ImageView(this);
            eIcon.setImageDrawable(SettingsGlyph.make("editor_free", skin.dark() ? Color.WHITE : a));
            LinearLayout.LayoutParams eiLp = new LinearLayout.LayoutParams(dp(16), dp(16));
            eiLp.rightMargin = dp(6);
            editPill.addView(eIcon, eiLp);

            TextView eLbl = new TextView(this);
            eLbl.setText(Local.of("Редактор"));
            eLbl.setTextColor(skin.dark() ? Color.WHITE : a);
            eLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            eLbl.setTypeface(Typeface.DEFAULT_BOLD);
            editPill.addView(eLbl);

            editPill.setOnClickListener(v -> {
                Motion.press(v);
                openEditorLauncherSheet();
            });
            bar.addView(editPill);
        }
        return bar;
    }

    private String headerTitle() {
        if ("country".equals(subPage)) return Text.REGION;
        if ("flags".equals(subPage)) return Text.DEV_FLAGS;
        if ("plugins".equals(subPage)) return Text.PLUGINS;
        if ("plugin_detail".equals(subPage) && openPluginInfo != null) return openPluginInfo.name;
        if ("crashes".equals(subPage)) return Local.of("Сбои и GitHub");
        if ("diary".equals(subPage)) return Text.DIARY;
        if ("stats".equals(subPage)) return Local.of("Статистика видео");
        if (activeTab == 1) return Local.of("Дизайн-студия");
        if (activeTab == 2) return Local.of("Функции и лента");
        if (activeTab == 3) return Local.of("Система и модули");
        return "ImbaTok Studio";
    }

    private String headerSubtitle() {
        if (!subPage.isEmpty()) return "ImbaTok " + Version.MOD;
        return Design.name() + " • v" + Version.MOD;
    }

    private View buildSearchBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setPadding(dp(14), dp(8), dp(14), dp(8));
        wrap.setBackground(StudioComponents.expressCardBg(this, skin, accent(), false));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(SettingsGlyph.make("search", skin.muted()));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        iLp.rightMargin = dp(10);
        wrap.addView(icon, iLp);

        EditText box = new EditText(this);
        searchBox = box;
        box.setBackground(null);
        box.setText(searchQuery);
        box.setHint(Local.of("Поиск: стиль, жидкое стекло, редактор, сбои…"));
        box.setHintTextColor(skin.muted());
        box.setTextColor(skin.text);
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        box.setSingleLine(true);
        box.setPadding(0, dp(2), 0, dp(2));
        box.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String next = s == null ? "" : s.toString();
                if (!next.equals(searchQuery)) {
                    searchQuery = next;
                    if (next.trim().isEmpty()) {
                        rebuild();
                    } else if (searchResultsBox == null) {
                        rebuild();
                    } else {
                        populateSearchResults();
                    }
                }
            }
        });
        wrap.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!searchQuery.isEmpty()) {
            TextView clear = new TextView(this);
            clear.setText("✕");
            clear.setTextColor(skin.muted());
            clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            clear.setPadding(dp(8), dp(2), dp(4), dp(2));
            clear.setOnClickListener(v -> {
                searchQuery = "";
                box.setText("");
                hideKeyboard();
                rebuild();
            });
            wrap.addView(clear);
        }

        LinearLayout outer = new LinearLayout(this);
        outer.setPadding(dp(16), dp(2), dp(16), dp(14));
        outer.addView(wrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    private View buildDockOverlay() {
        String[] labels = {
                Local.of("Главная"),
                Local.of("Дизайн"),
                Local.of("Функции"),
                Local.of("Система")
        };
        String[] icons = {"home", "palette_circle", "widgets", "sliders"};
        return StudioComponents.studioDock(this, skin, accent(), activeTab, labels, icons, idx -> {
            if (idx != activeTab) {
                activeTab = idx;
                savedScrollY = 0;
                rebuild();
            }
        });
    }

    private void updateRestartBar() {
        if (restartBanner != null) {
            root.removeView(restartBanner);
            restartBanner = null;
        }
        if (!isRestartPending() || restartBannerHidden) return;

        int a = accent();
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(10), dp(12), dp(10));
        bar.setElevation(dpf(14f));
        bar.setBackground(StudioComponents.roundedRect(
                Expressive.mix(skin.card, a, skin.dark() ? 0.34f : 0.20f),
                dpf(22f), a, dp(1.2f)));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(SettingsGlyph.make("restart", a));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        iLp.rightMargin = dp(10);
        bar.addView(iv, iLp);

        TextView txt = new TextView(this);
        txt.setText(Local.of("Нужен перезапуск для части изменений"));
        txt.setTextColor(skin.text);
        txt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        txt.setTypeface(Typeface.DEFAULT_BOLD);
        txt.setSingleLine(true);
        txt.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btn = new TextView(this);
        btn.setText(Local.of("Перезапуск"));
        btn.setTextColor(StudioComponents.contrastInk(a));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(12), dp(7), dp(12), dp(7));
        btn.setBackground(StudioComponents.roundedRect(a, dpf(14f), 0, 0));
        btn.setOnClickListener(v -> restartTikTok());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.leftMargin = dp(8);
        bar.addView(btn, btnLp);

        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(skin.muted());
        close.setPadding(dp(8), dp(4), dp(4), dp(4));
        close.setOnClickListener(v -> {
            restartBannerHidden = true;
            updateRestartBar();
        });
        bar.addView(close);

        restartBanner = bar;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.bottomMargin = bottomInsetPx + dp(82);
        root.addView(bar, lp);
    }

    // =========================================================================
    //  TAB 0: HOME HUB
    // =========================================================================

    private void buildHomeTab() {
        int a = accent();

        // Crash alert card if any pending crash logs exist
        int pendingCrashes = CrashReports.pendingCount(this);
        if (pendingCrashes > 0) {
            LinearLayout alert = cardContainer(true);
            alert.addView(actionRow("github_bug",
                    Local.of("Обнаружен сбой приложения (" + pendingCrashes + ")"),
                    Local.of("Нажми, чтобы отправить отчёт напрямую в GitHub"),
                    () -> {
                        subPage = "crashes";
                        savedScrollY = 0;
                        rebuild();
                    }));
            column.addView(wrapCard(alert));
        }

        // Studio Hero Card + Live UI Editor Launcher
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));
        hero.setBackground(StudioComponents.expressCardBg(this, skin, a, true));

        TextView heroTag = new TextView(this);
        heroTag.setText("IMBATOK 3.0 STUDIO");
        heroTag.setTextColor(a);
        heroTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        heroTag.setTypeface(Typeface.DEFAULT_BOLD);
        heroTag.setLetterSpacing(0.08f);
        hero.addView(heroTag);

        TextView heroTitle = new TextView(this);
        heroTitle.setText(Local.of("Живой визуальный дизайн и свободный редактор"));
        heroTitle.setTextColor(skin.text);
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f);
        heroTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams htLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        htLp.topMargin = dp(6);
        hero.addView(heroTitle, htLp);

        TextView heroDesc = new TextView(this);
        int editedCount = ViewEditor.count();
        heroDesc.setText(Local.of("Стиль: ") + Design.name()
                + Local.of(" • Сессия: ") + ImbaFeatures.sessionMinutes() + Local.of(" мин")
                + (editedCount > 0 ? Local.of(" • Правок UI: ") + editedCount : ""));
        heroDesc.setTextColor(skin.muted());
        heroDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams hdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdLp.topMargin = dp(4);
        hdLp.bottomMargin = dp(14);
        hero.addView(heroDesc, hdLp);

        LinearLayout heroBtns = new LinearLayout(this);
        heroBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnFeedEdit = primaryPill(Local.of("Редактор TikTok"), () -> {
            ViewEditor.begin();
            finish();
        });
        TextView btnStudioEdit = tonalPill(Local.of("Здесь (Studio)"), () -> ViewEditor.beginHere(this));
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = dp(8);
        heroBtns.addView(btnFeedEdit, b1);
        heroBtns.addView(btnStudioEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(heroBtns);
        column.addView(wrapCard(hero));

        // Quick Toggles Card
        column.addView(sectionHeader(Local.of("Быстрые переключатели")));
        LinearLayout quick = cardContainer(false);
        quick.addView(toggleRow("image", Text.NO_WATERMARK,
                Local.of("Скачивание видео без водяного знака TikTok"), Download.isEnabled(),
                on -> Download.setEnabled(on)));
        quick.addView(divider());
        quick.addView(toggleRow("visibility_off", Local.of("Лента без рекламы"),
                Local.of("Убирать рекламные посты в «Рекомендациях»"), Feed.isEnabled(),
                on -> { Feed.setEnabled(on); markRestartNeeded(); }));
        quick.addView(divider());
        quick.addView(toggleRow("view_compact", Local.of("Капсула навигации"),
                Local.of("Нижняя панель в стиле Material 3 / Liquid Glass"), NavBar.isEnabled(),
                on -> { NavBar.setEnabled(on); markRestartNeeded(); }));
        quick.addView(divider());
        quick.addView(toggleRow("banner", Local.of("Шапка-баннер профиля"),
                Local.of("Градиент или своё фото в верхней части профиля"), ProfileMd3.bannerEnabled(),
                ProfileMd3::setBannerEnabled));
        quick.addView(divider());
        quick.addView(toggleRow("sparkles", Local.of("Анимация набора текста"),
                Local.of("Плавное появление букв и курсора при вводе"), TextAnim.on(),
                TextAnim::set));
        quick.addView(divider());
        quick.addView(toggleRow("palette", Local.of("Тема оформления мода"),
                Local.of("Применять выбранную палитру к экранам TikTok"), Themes.isEnabled(),
                on -> { Themes.setEnabled(on); markRestartNeeded(); dressWindow(); rebuild(); }));
        column.addView(wrapCard(quick));

        // Quick Shortcuts to Subpages
        column.addView(sectionHeader(Local.of("Быстрый доступ")));
        LinearLayout jumps = cardContainer(false);
        jumps.addView(actionRow("palette_circle", Local.of("Стили, цвета, стекло и шрифты"),
                Local.of("Expressive, Material You, Liquid Glass и цветовой круг"), () -> {
                    activeTab = 1;
                    savedScrollY = 0;
                    rebuild();
                }));
        jumps.addView(divider());
        jumps.addView(actionRow("public", Text.REGION + ": " + countryLabel(ImbaTok.iso()),
                Local.of("Выбор страны рекомендаций ленты"), () -> {
                    subPage = "country";
                    savedScrollY = 0;
                    rebuild();
                }));
        jumps.addView(divider());
        jumps.addView(actionRow("extension", Text.PLUGINS,
                Local.of("Установлено: ") + (Plugins.list().size() + ScriptPlugins.list(this).size()),
                () -> {
                    subPage = "plugins";
                    savedScrollY = 0;
                    rebuild();
                }));
        jumps.addView(divider());
        jumps.addView(actionRow("github_bug", Local.of("Отчёты о сбоях и GitHub"),
                Local.of("Логи ошибок, тест-краш и автоотправка"), () -> {
                    subPage = "crashes";
                    savedScrollY = 0;
                    rebuild();
                }));
        column.addView(wrapCard(jumps));
    }

    // =========================================================================
    //  TAB 1: DESIGN STUDIO
    // =========================================================================

    private void buildDesignTab() {
        int a = accent();

        // Section 0: UI Architecture Style + Liquid Glass Optics (expanded by default)
        column.addView(accordionHeader(0, "palette_circle", Local.of("Стиль и Жидкое стекло"),
                Design.name() + Local.of(" • Размытие, преломление, блики")));
        if (designOpen[0]) {
            HorizontalScrollView styleScroll = new HorizontalScrollView(this);
            styleScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout styleRow = new LinearLayout(this);
            styleRow.setOrientation(LinearLayout.HORIZONTAL);
            styleRow.setPadding(dp(16), dp(4), dp(16), dp(10));

            List<UiStyle> styles = new ArrayList<>();
            styles.add(UiStyle.EXPRESSIVE);
            styles.add(UiStyle.MATERIAL_YOU);
            styles.add(UiStyle.LIQUID);
            styles.add(UiStyle.ACRYLIC);
            styles.addAll(UiStyle.installed(this));

            String currentKey = Design.key();
            for (int i = 0; i < styles.size(); i++) {
                final UiStyle st = styles.get(i);
                boolean sel = st.key.equals(currentKey);
                View card = StudioComponents.stylePreviewCard(this, skin, st, sel, a,
                        () -> applyDesignStyle(st.key),
                        UiStyle.custom(st.key) ? () -> askRemoveStyle(st) : null);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.leftMargin = dp(10);
                styleRow.addView(card, lp);
            }
            styleScroll.addView(styleRow);
            column.addView(styleScroll);

            LinearLayout styleActions = cardContainer(false);
            styleActions.addView(actionRow("download_done", Local.of("Установить пакет стиля .imbastyle"),
                    Local.of("Загрузить пакет оформления из файла"), this::pickStyleFile));
            styleActions.addView(divider());
            styleActions.addView(actionRow("backup", Local.of("Сохранить текущий стиль"),
                    Local.of("Экспортировать настройки оптики и радиусов"), this::exportStyleFile));
            column.addView(wrapCard(styleActions));

            LinearLayout glassBox = cardContainer(false);
            final StudioComponents.GlassOpticsPreviewCard preview = new StudioComponents.GlassOpticsPreviewCard(this, a);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(96));
            pLp.setMargins(dp(12), dp(12), dp(12), dp(8));
            glassBox.addView(preview, pLp);

            glassBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Размытие фона"), Math.round(Design.glassBlur() * 100f), 20, 260, "%",
                    v -> {
                        Design.setGlassFloat(this, Design.KEY_GLASS_BLUR, v / 100f);
                        preview.invalidate();
                    }));
            glassBox.addView(divider());
            glassBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Сила преломления (линза)"), Math.round(Design.glassRefraction() * 100f), 0, 220, "%",
                    v -> {
                        Design.setGlassFloat(this, Design.KEY_GLASS_REFRACT, v / 100f);
                        preview.invalidate();
                    }));
            glassBox.addView(divider());
            glassBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Хроматическая дисперсия"), Math.round(Design.glassDispersion() * 1000f), 0, 280, "‰",
                    v -> {
                        Design.setGlassFloat(this, Design.KEY_GLASS_DISPERSION, v / 1000f);
                        preview.invalidate();
                    }));
            glassBox.addView(divider());
            glassBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Тонировка стекла"), Math.round(Design.glassTint() * 100f), 2, 75, "%",
                    v -> {
                        Design.setGlassFloat(this, Design.KEY_GLASS_TINT, v / 100f);
                        preview.invalidate();
                    }));
            glassBox.addView(divider());
            glassBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Зеркальный блик"), Math.round(Design.glassSpecular() * 100f), 0, 200, "%",
                    v -> {
                        Design.setGlassFloat(this, Design.KEY_GLASS_SPECULAR, v / 100f);
                        preview.invalidate();
                    }));
            glassBox.addView(divider());
            glassBox.addView(toggleRow("auto_awesome", Local.of("Свечение при касании"),
                    Local.of("Интерактивный световой отклик на палец"), Design.glassTouchGlow(),
                    on -> {
                        Design.setGlassTouchGlow(this, on);
                        preview.invalidate();
                    }));
            glassBox.addView(divider());
            glassBox.addView(actionRow("restart", Local.of("Сбросить оптику стекла"), null, () -> {
                Design.resetGlassTuning(this);
                rebuild();
            }));
            column.addView(wrapCard(glassBox));
        }

        // Section 1: Colors & Themes (ColorWheelPicker + Material Seeds + 9 Presets)
        column.addView(accordionHeader(1, "contrast", Local.of("Цвета и Тема"),
                Local.of("Цветовой круг, палитра Material You, пресеты и роли")));
        if (designOpen[1]) {
            LinearLayout themeMain = cardContainer(false);
            themeMain.addView(toggleRow("contrast", Local.of("Перекраска TikTok"),
                    Local.of("Глубокое применение палитры ко всем экранам"), Themes.isEnabled(),
                    on -> { Themes.setEnabled(on); markRestartNeeded(); dressWindow(); }));
            themeMain.addView(divider());
            themeMain.addView(toggleRow("auto_awesome", Local.of("Динамический Material You"),
                    Local.of("Цвета из обоев устройства или выбранного зерна"), Themes.isMaterial(),
                    on -> { Themes.setMaterial(on); Accent.setMaterial(on); markRestartNeeded(); }));
            themeMain.addView(divider());
            themeMain.addView(toggleRow("brightness", Local.of("Глубокий AMOLED чёрный"),
                    Local.of("Абсолютно чёрный фон в тёмной теме"), Themes.amoledChosen(),
                    on -> { Themes.setAmoled(on); markRestartNeeded(); }));
            themeMain.addView(divider());
            themeMain.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Насыщенность темы"), Themes.strength(), 0, 100, "%",
                    v -> { Themes.setStrength(v); Themes.repaintVisible(); }));
            column.addView(wrapCard(themeMain));

            LinearLayout circleCard = cardContainer(false);
            HorizontalScrollView seedScroll = new HorizontalScrollView(this);
            seedScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout seedRow = new LinearLayout(this);
            seedRow.setOrientation(LinearLayout.HORIZONTAL);
            seedRow.setPadding(dp(14), dp(12), dp(14), dp(12));

            final int customCol = Accent.custom();
            final StudioComponents.SwatchCircle wheelBtn = new StudioComponents.SwatchCircle(
                    this, customCol != 0 ? customCol : 0x00000000, customCol != 0);
            wheelBtn.setCustomWheelMode(true);
            wheelBtn.setOnClickListener(v -> ColorWheelPicker.show(
                    this, skin, Local.of("Свой цвет акцента"), accent(), false, picked -> {
                        Accent.setMaterial(false);
                        Themes.setMaterial(false);
                        Accent.setCustom(picked);
                        AppearanceColors.set(AppearanceColors.ACCENT, picked);
                        markRestartNeeded();
                        rebuild();
                    }));
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(dp(48), dp(48));
            wLp.rightMargin = dp(8);
            seedRow.addView(wheelBtn, wLp);

            int currentSeed = MaterialSeeds.seed();
            for (int i = 0; i < MaterialSeeds.SEEDS.length; i++) {
                final int seed = MaterialSeeds.SEEDS[i];
                int[] sw = MaterialSeeds.swatch(seed, skin.dark());
                boolean sel = Themes.isMaterial() && seed == currentSeed && customCol == 0;
                StudioComponents.SwatchCircle dot = new StudioComponents.SwatchCircle(this, sw[0], sel);
                dot.setTriTone(sw[0], sw[1], sw[2]);
                dot.setOnClickListener(v -> {
                    Themes.setEnabled(true);
                    Themes.setMaterial(true);
                    Accent.setCustom(0);
                    MaterialSeeds.choose(seed);
                    AppearanceColors.set(AppearanceColors.ACCENT, Accent.colour());
                    markRestartNeeded();
                    rebuild();
                });
                LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(dp(48), dp(48));
                if (i < MaterialSeeds.SEEDS.length - 1) sLp.rightMargin = dp(8);
                seedRow.addView(dot, sLp);
            }
            seedScroll.addView(seedRow);
            circleCard.addView(seedScroll);
            column.addView(wrapCard(circleCard));

            HorizontalScrollView presetScroll = new HorizontalScrollView(this);
            presetScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout presetRow = new LinearLayout(this);
            presetRow.setOrientation(LinearLayout.HORIZONTAL);
            presetRow.setPadding(dp(16), dp(4), dp(16), dp(10));
            int currentPreset = Themes.currentPreset();
            for (int i = 0; i < Themes.PRESET_COUNT; i++) {
                final int idx = i;
                StudioComponents.ThemePreviewCard card = new StudioComponents.ThemePreviewCard(
                        this, skin, idx, idx == currentPreset, () -> {
                            Themes.preset(idx);
                            markRestartNeeded();
                            rebuild();
                        });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.leftMargin = dp(10);
                presetRow.addView(card, lp);
            }
            presetScroll.addView(presetRow);
            column.addView(presetScroll);

            for (final String role : AppearanceColors.ROLES) {
                int val = AppearanceColors.get(role);
                int displayColor = val != 0 ? val : roleDefaultColor(role);
                View r = StudioComponents.colorRoleRow(
                        this, skin, a,
                        AppearanceColors.label(role),
                        val != 0 ? Local.of("Свой оттенок") : Local.of("Авто по теме"),
                        displayColor, val != 0,
                        () -> ColorWheelPicker.show(this, skin, AppearanceColors.label(role),
                                displayColor, false, picked -> {
                                    AppearanceColors.set(role, picked);
                                    if (AppearanceColors.ACCENT.equals(role)) {
                                        Accent.setCustom(picked);
                                    }
                                    Themes.repaintVisible();
                                    markRestartNeeded();
                                    rebuild();
                                }),
                        () -> {
                            AppearanceColors.set(role, 0);
                            Themes.repaintVisible();
                            markRestartNeeded();
                            rebuild();
                        });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(dp(16), dp(3), dp(16), dp(5));
                column.addView(r, lp);
            }
        }

        // Section 2: NavBar & Stock TikTok UI Upgrades
        column.addView(accordionHeader(2, "view_compact", Local.of("Навигация и TikTok MD3"),
                Local.of("Верхние вкладки, чаты, комментарии и нижняя капсула")));
        if (designOpen[2]) {
            LinearLayout navBox = cardContainer(false);
            navBox.addView(toggleRow("home", Local.of("Верхние вкладки MD3"),
                    Local.of("Expressive пилюля или Material You индикатор ленты"),
                    Md3.isOn(Md3.KEY_FEED), on -> { Md3.set(Md3.KEY_FEED, on); markRestartNeeded(); }));
            navBox.addView(divider());
            navBox.addView(toggleRow("account_circle", Local.of("Профиль в стиле Studio"),
                    Local.of("Современные карточки, вкладки и баннер профиля"),
                    Md3.isOn(Md3.KEY_PROFILE), on -> { Md3.set(Md3.KEY_PROFILE, on); markRestartNeeded(); }));
            navBox.addView(divider());
            navBox.addView(toggleRow("chat_bubble", Local.of("Сообщения MD3"),
                    Local.of("Скруглённые чаты, папки и чистый список входящих"),
                    Md3.isOn(Md3.KEY_INBOX), on -> { Md3.set(Md3.KEY_INBOX, on); markRestartNeeded(); }));
            navBox.addView(divider());
            navBox.addView(toggleRow("chat", Local.of("Комментарии MD3"),
                    Local.of("Акцентные ветки ответов и скругление панели"),
                    CommentStyle.enabled(), CommentStyle::set));
            navBox.addView(divider());
            navBox.addView(toggleRow("view_compact", Local.of("Капсула нижней панели"),
                    Local.of("Плавающая или пристыкованная панель вкладок"),
                    NavBar.isEnabled(), on -> { NavBar.setEnabled(on); markRestartNeeded(); rebuild(); }));
            if (NavBar.isEnabled()) {
                navBox.addView(divider());
                navBox.addView(StudioComponents.chipFlow(this, skin, a,
                        new String[]{Local.of("Плавающая капсула"), Local.of("Полная панель")},
                        NavBar.navStyle(), idx -> { NavBar.setNavStyle(idx); rebuild(); }));
                navBox.addView(StudioComponents.chipFlow(this, skin, a,
                        new String[]{Local.of("Активная подпись"), Local.of("Все подписи"), Local.of("Без подписей")},
                        NavBar.navLabels(), idx -> { NavBar.setNavLabels(idx); rebuild(); }));
                navBox.addView(StudioComponents.chipFlow(this, skin, a,
                        new String[]{Local.of("Компакт"), Local.of("Обычная"), Local.of("Высокая")},
                        NavBar.navHeight(), idx -> { NavBar.setNavHeight(idx); rebuild(); }));
                navBox.addView(divider());
                navBox.addView(toggleRow("visibility_off", Local.of("Оставлять на чистом экране"), null,
                        NavBar.isKept(), NavBar::setKept));
            }
            column.addView(wrapCard(navBox));
        }

        // Section 3: Profile Banner & Avatar Shapes
        column.addView(accordionHeader(3, "banner", Local.of("Профиль, Баннер и Аватарка"),
                Local.of("Фон шапки профиля и форма аватарки")));
        if (designOpen[3]) {
            LinearLayout profBox = cardContainer(false);
            profBox.addView(toggleRow("banner", Local.of("Баннер в шапке профиля"),
                    Local.of("Отображать декоративный баннер за аватаркой"),
                    ProfileMd3.bannerEnabled(), on -> { ProfileMd3.setBannerEnabled(on); rebuild(); }));
            if (ProfileMd3.bannerEnabled()) {
                profBox.addView(divider());
                profBox.addView(StudioComponents.chipFlow(this, skin, a,
                        new String[]{Local.of("Авто"), Local.of("Аврора"), Local.of("Закат"), Local.of("Неон"), Local.of("Графит")},
                        ProfileMd3.bannerStyle(), idx -> { ProfileMd3.setBannerStyle(idx); rebuild(); }));
                profBox.addView(divider());
                profBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                        Local.of("Высота баннера"), ProfileMd3.bannerHeightDp(), 88, 160, "dp",
                        ProfileMd3::setBannerHeightDp));
                profBox.addView(divider());
                profBox.addView(actionRow("photo", Local.of("Выбрать фото из галереи"),
                        Local.of("Установить свою картинку на фон шапки профиля"), () -> {
                            try {
                                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                                i.addCategory(Intent.CATEGORY_OPENABLE);
                                i.setType("image/*");
                                startActivityForResult(i, PICK_BANNER);
                            } catch (Throwable e) {
                                Toast.makeText(this, String.valueOf(e), Toast.LENGTH_SHORT).show();
                            }
                        }));
            }
            profBox.addView(divider());
            profBox.addView(toggleRow("restart", Local.of("Плавное вращение рамки аватарки"), null,
                    AvatarShape.spins(), on -> AvatarShape.setSpin(this, on)));
            column.addView(wrapCard(profBox));

            column.addView(StudioComponents.avatarShapeCarousel(this, skin, a, AvatarShape.chosen(), key -> {
                AvatarShape.choose(this, key);
                rebuild();
            }));
        }

        // Section 4: Fonts, Emoji & Typing Animation
        column.addView(accordionHeader(4, "text_fields", Local.of("Шрифты, Эмодзи и Набор текста"),
                Local.of("Шрифт: ") + fontDisplayName(Fonts.name()) + Local.of(" • Анимация букв")));
        if (designOpen[4]) {
            List<String> fontKeys = new ArrayList<>();
            List<String> fontNames = new ArrayList<>();
            for (String key : Fonts.PRESETS) {
                fontKeys.add(key);
                fontNames.add(fontDisplayName(key));
            }
            column.addView(StudioComponents.fontCarousel(this, skin, a, fontKeys, fontNames, Fonts.name(), key -> {
                Fonts.choose(key);
                markRestartNeeded();
                rebuild();
            }));
            LinearLayout fontCard = cardContainer(false);
            fontCard.addView(actionRow("text_fields", Local.of("Загрузить свой шрифт (.ttf / .otf)"), null, () -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, PICK_FONT);
            }));
            fontCard.addView(divider());
            fontCard.addView(actionRow("sparkles", Local.of("Стиль эмодзи: ") + Fonts.emoji(),
                    Local.of("Переключить набор эмодзи или выбрать .ttf файл"), () -> {
                        Panel p = Panel.with(this, skin, Local.of("Пакет эмодзи"));
                        String cur = Fonts.emoji();
                        p.option("System", "system".equals(cur), true, () -> { Fonts.chooseEmoji(this, "system"); markRestartNeeded(); rebuild(); });
                        p.option("Twemoji", "twemoji".equals(cur), true, () -> { Fonts.chooseEmoji(this, "twemoji"); markRestartNeeded(); rebuild(); });
                        for (EmojiPackManager.Pack pack : EmojiPackManager.packs(this)) {
                            p.option(pack.name, pack.id.equals(cur), true, () -> {
                                Fonts.chooseEmoji(this, pack.id);
                                markRestartNeeded();
                                rebuild();
                            });
                        }
                        p.primary(Local.of("Файл .ttf"), () -> {
                            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.setType("*/*");
                            startActivityForResult(i, PICK_EMOJI);
                        });
                        p.show();
                    }));
            column.addView(wrapCard(fontCard));

            LinearLayout typingBox = cardContainer(false);
            typingBox.addView(toggleRow("edit", Local.of("Анимация набора"),
                    Local.of("Плавное появление, размытие букв и бегущий курсор"),
                    TextAnim.on(), TextAnim::set));
            typingBox.addView(divider());
            String[] speedChips = {Local.of("Быстро"), Local.of("Плавно"), Local.of("Мягко")};
            typingBox.addView(StudioComponents.chipFlow(this, skin, a, speedChips, TypingAnim.speed(),
                    idx -> { TypingAnim.setSpeed(idx); rebuild(); }));
            typingBox.addView(divider());
            typingBox.addView(toggleRow("animation", Local.of("Размытие новых букв"), null,
                    TypingAnim.on(TypingAnim.BLUR), on -> TypingAnim.set(TypingAnim.BLUR, on)));
            typingBox.addView(divider());
            typingBox.addView(toggleRow("tune", Local.of("Анимация курсора"), null,
                    TypingAnim.on(TypingAnim.CURSOR), on -> TypingAnim.set(TypingAnim.CURSOR, on)));
            typingBox.addView(divider());
            typingBox.addView(actionRow("sliders", Local.of("Полные настройки анимации"),
                    Local.of("В теме ImbaTok Studio"), () -> TextAnim.openSettings(this)));
            column.addView(wrapCard(typingBox));
        }

        // Section 5: Feed Rail Buttons
        column.addView(accordionHeader(5, "tune", Local.of("Кнопки ленты справа"),
                Local.of("Форма, лайк, диск, отступы и прозрачность")));
        if (designOpen[5]) {
            LinearLayout railCard = cardContainer(false);
            View railPreview = RailStyle.preview(this, skin);
            LinearLayout.LayoutParams rpLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rpLp.setMargins(dp(12), dp(10), dp(12), dp(6));
            railCard.addView(railPreview, rpLp);

            railCard.addView(StudioComponents.chipFlow(this, skin, a,
                    new String[]{Local.of("Минимал"), Local.of("Expressive"), Local.of("Стекло"), Local.of("Сброс")},
                    -1, idx -> {
                        if (idx < 3) RailStyle.applyPreset(idx);
                        else RailStyle.resetDefaults();
                        rebuild();
                    }));

            int shapeIdx = indexOf(RailStyle.SHAPES, RailStyle.shape());
            railCard.addView(StudioComponents.chipFlow(this, skin, a, RailStyle.SHAPES, shapeIdx,
                    idx -> { RailStyle.setShape(RailStyle.SHAPES[idx]); rebuild(); }));
            railCard.addView(StudioComponents.chipFlow(this, skin, a,
                    new String[]{"Material You", "Liquid Glass", "Tonal"},
                    RailStyle.bgMode(), idx -> { RailStyle.setBgMode(idx); rebuild(); }));
            railCard.addView(StudioComponents.chipFlow(this, skin, a, RailStyle.LIKE_ICONS,
                    indexOf(RailStyle.LIKE_ICONS, RailStyle.likeIcon()),
                    idx -> { RailStyle.setLikeIcon(RailStyle.LIKE_ICONS[idx]); rebuild(); }));
            railCard.addView(StudioComponents.chipFlow(this, skin, a, RailStyle.DISC_SHAPES,
                    indexOf(RailStyle.DISC_SHAPES, RailStyle.discShape()),
                    idx -> { RailStyle.setDiscShape(RailStyle.DISC_SHAPES[idx]); rebuild(); }));

            railCard.addView(divider());
            railCard.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Масштаб кнопок"), RailStyle.scalePct(), 80, 120, "%",
                    RailStyle::setScalePct));
            railCard.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Прозрачность подложек"), RailStyle.alphaPct(), 20, 100, "%",
                    RailStyle::setAlphaPct));
            railCard.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Интервал между кнопками"), RailStyle.spacingDp(), 0, 12, "dp",
                    RailStyle::setSpacingDp));
            railCard.addView(divider());
            railCard.addView(toggleRow("restart", Local.of("Вращение музыкального диска"), null,
                    RailStyle.discSpin(), RailStyle::setDiscSpin));
            column.addView(wrapCard(railCard));
        }

        // Section 6: App Launcher Icons (clean rounded icons, no harsh squares!)
        column.addView(accordionHeader(6, "widgets", Local.of("Иконка приложения"),
                Launcher.nameOf(Launcher.chosen())));
        if (designOpen[6]) {
            HorizontalScrollView iconScroll = new HorizontalScrollView(this);
            iconScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout iconRow = new LinearLayout(this);
            iconRow.setOrientation(LinearLayout.HORIZONTAL);
            iconRow.setPadding(dp(16), dp(4), dp(16), dp(10));
            String activeIcon = Launcher.chosen();
            for (final String key : Launcher.shown()) {
                boolean sel = key.equals(activeIcon);
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setMinimumWidth(dp(92));
                tile.setPadding(dp(10), dp(10), dp(10), dp(10));
                tile.setBackground(StudioComponents.roundedRect(
                        sel ? Expressive.mix(skin.card, a, 0.2f) : skin.card,
                        dpf(18f), sel ? a : (skin.dark() ? 0x22FFFFFF : 0x18000000), dp(sel ? 2f : 1f)));

                ImageView iv = new ImageView(this);
                Bitmap bmp = Launcher.preview(key);
                if (bmp != null) iv.setImageBitmap(bmp);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if (Build.VERSION.SDK_INT >= 21) {
                    iv.setClipToOutline(true);
                    iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                        @Override public void getOutline(View v, android.graphics.Outline outline) {
                            outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dpf(16f));
                        }
                    });
                }
                tile.addView(iv, new LinearLayout.LayoutParams(dp(56), dp(56)));

                TextView lbl = new TextView(this);
                lbl.setText(Launcher.nameOf(key));
                lbl.setTextColor(sel ? a : skin.muted());
                lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                lbl.setSingleLine(true);
                lbl.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lLp.topMargin = dp(6);
                tile.addView(lbl, lLp);

                tile.setOnClickListener(v -> {
                    Launcher.choose(this, key);
                    rebuild();
                });
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tLp.rightMargin = dp(10);
                iconRow.addView(tile, tLp);
            }
            iconScroll.addView(iconRow);
            column.addView(iconScroll);

            LinearLayout customIconBox = cardContainer(false);
            customIconBox.addView(actionRow("photo", Text.CUSTOM_ICON,
                    Local.of("Загрузить свою картинку на рабочий стол"), () -> CustomIcon.pick(this)));
            column.addView(wrapCard(customIconBox));
        }
    }

    private View accordionHeader(final int index, String icon, String title, String subtitle) {
        LinearLayout row = cardContainer(designOpen[index]);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));

        int a = accent();
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(SettingsGlyph.make(icon, a));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        iLp.rightMargin = dp(12);
        row.addView(iv, iLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(skin.text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextColor(skin.muted());
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            s.setSingleLine(true);
            s.setEllipsize(TextUtils.TruncateAt.END);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText(designOpen[index] ? "▲" : "▼");
        chevron.setTextColor(designOpen[index] ? a : skin.muted());
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        row.addView(chevron);

        row.setOnClickListener(v -> {
            Motion.press(v);
            designOpen[index] = !designOpen[index];
            rebuild();
        });
        return wrapCard(row);
    }

    // =========================================================================
    //  TAB 2: FEATURES & FEED & PRIVACY
    // =========================================================================

    private void buildFeaturesTab() {
        int a = accent();

        // Feed & Filters
        column.addView(sectionHeader(Local.of("Лента и Фильтры")));
        LinearLayout feedBox = cardContainer(false);
        feedBox.addView(toggleRow("visibility_off", Text.FEED, Local.of("Скрывать рекламные ролики"),
                Feed.isEnabled(), on -> { Feed.setEnabled(on); markRestartNeeded(); }));
        feedBox.addView(divider());
        feedBox.addView(toggleRow("eye_off", Local.of("Скрыть прямые эфиры (LIVE)"), null,
                Feed.hides(Feed.KEY_LIVE), on -> Feed.setHides(Feed.KEY_LIVE, on)));
        feedBox.addView(divider());
        feedBox.addView(toggleRow("photo", Local.of("Скрыть фото-карусели"), null,
                Feed.hides(Feed.KEY_PHOTOS), on -> Feed.setHides(Feed.KEY_PHOTOS, on)));
        feedBox.addView(divider());
        feedBox.addView(toggleRow("layers", Local.of("Скрыть истории (Stories)"), null,
                Feed.hides(Feed.KEY_STORIES), on -> Feed.setHides(Feed.KEY_STORIES, on)));
        feedBox.addView(divider());
        feedBox.addView(toggleRow("widgets", Local.of("Скрыть рекомендации друзей"), null,
                Feed.hides(Feed.KEY_SUGGESTIONS), on -> Feed.setHides(Feed.KEY_SUGGESTIONS, on)));
        feedBox.addView(divider());
        feedBox.addView(toggleRow("view_compact", Text.SIMPLE_FEED, Local.of("Убрать лишние подписи с видео"),
                SimpleFeed.isOn(), on -> { SimpleFeed.set(this, on); markRestartNeeded(); }));
        feedBox.addView(divider());
        feedBox.addView(StudioComponents.chipFlow(this, skin, a,
                new String[]{Local.of("Обычный режим"), Local.of("Ультра оптимизация"), Local.of("Макс. качество")},
                PerformanceMode.mode(), idx -> { PerformanceMode.setMode(this, idx); rebuild(); }));
        feedBox.addView(divider());
        feedBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                Local.of("Фильтр по возрасту видео: ") + FeedDates.describe(FeedDates.hours()),
                FeedDates.hours(), 0, 720, "ч", h -> {
                    FeedDates.setHours(h);
                    markRestartNeeded();
                }));
        column.addView(wrapCard(feedBox));

        // Region
        column.addView(sectionHeader(Local.of("Регион контента")));
        LinearLayout regionBox = cardContainer(false);
        regionBox.addView(toggleRow("public", Local.of("Подмена региона TikTok"),
                Local.of("Сейчас: ") + countryLabel(ImbaTok.iso()), ImbaTok.isEnabled(),
                on -> { ImbaTok.setEnabled(on); markRestartNeeded(); }));
        regionBox.addView(divider());
        regionBox.addView(actionRow("public", Text.COUNTRY,
                Local.of("Выбрать страну из списка"), () -> {
                    subPage = "country";
                    savedScrollY = 0;
                    rebuild();
                }));
        column.addView(wrapCard(regionBox));

        // Player & Video & SponsorBlock
        column.addView(sectionHeader(Local.of("Плеер и Видео")));
        LinearLayout videoBox = cardContainer(false);
        float[] speeds = {0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f};
        String[] speedLabels = {"0.5x", "1x", "1.25x", "1.5x", "2x", "2.5x", "3x"};
        int curSp = 0;
        float spVal = PlayerTools.speed();
        for (int i = 0; i < speeds.length; i++) if (Math.abs(speeds[i] - spVal) < 0.05f) curSp = i;
        videoBox.addView(StudioComponents.chipFlow(this, skin, a, speedLabels, curSp,
                idx -> { PlayerTools.setSpeed(speeds[idx]); rebuild(); }));
        videoBox.addView(divider());
        videoBox.addView(toggleRow("lock", Text.SPEED_LOCK, Local.of("Фиксировать скорость при перелистывании"),
                Flags.isOn(Flags.KEY_SPEED_LOCK), on -> Flags.set(Flags.KEY_SPEED_LOCK, on)));
        videoBox.addView(divider());
        String[] fpsLabels = new String[Rate.CHOICES.length];
        int fpsAt = 0;
        String curFps = Rate.name();
        for (int i = 0; i < Rate.CHOICES.length; i++) {
            fpsLabels[i] = Rate.CHOICES[i].isEmpty() ? Text.FPS_AUTO : Rate.CHOICES[i];
            if (Rate.CHOICES[i].equals(curFps)) fpsAt = i;
        }
        videoBox.addView(StudioComponents.chipFlow(this, skin, a, fpsLabels, fpsAt,
                idx -> { Rate.choose(Rate.CHOICES[idx]); rebuild(); }));
        videoBox.addView(divider());
        videoBox.addView(toggleRow("animation", Local.of("Скрыть интерфейс (Чистый экран)"), null,
                Dim.isEnabled(), on -> { Dim.setEnabled(on); rebuild(); }));
        if (Dim.isEnabled()) {
            videoBox.addView(StudioComponents.expressiveSlider(this, skin, a,
                    Local.of("Прозрачность элементов"), Dim.strength(), 0, 100, "%", Dim::setStrength));
        }
        videoBox.addView(divider());
        videoBox.addView(toggleRow("animation", Local.of("Размытие переходов видео"), null,
                MotionBlur.on(), on -> { MotionBlur.set(on); rebuild(); }));
        videoBox.addView(divider());
        videoBox.addView(toggleRow("sparkles", Local.of("Метки от укачивания"), null,
                MotionCues.enabled(), on -> MotionCues.setEnabled(this, on)));
        videoBox.addView(divider());
        videoBox.addView(toggleRow("fast_forward", Local.of("SponsorBlock (пропуск интеграций)"), null,
                SponsorBlock.enabled(), on -> { SponsorBlock.set(SponsorBlock.KEY_ON, on); rebuild(); }));
        if (SponsorBlock.enabled()) {
            videoBox.addView(StudioComponents.chipFlow(this, skin, a,
                    new String[]{
                            SponsorBlock.skipOn() ? "✓ Автопропуск" : "Автопропуск",
                            SponsorBlock.marksOn() ? "✓ Метки" : "Метки",
                            SponsorBlock.soundOn() ? "✓ Звук" : "Звук"
                    }, -1, idx -> {
                        if (idx == 0) SponsorBlock.set(SponsorBlock.KEY_SKIP, !SponsorBlock.skipOn());
                        else if (idx == 1) SponsorBlock.set(SponsorBlock.KEY_MARKS, !SponsorBlock.marksOn());
                        else SponsorBlock.set(SponsorBlock.KEY_SOUND, !SponsorBlock.soundOn());
                        rebuild();
                    }));
        }
        column.addView(wrapCard(videoBox));

        // Downloads & Links
        column.addView(sectionHeader(Local.of("Загрузки и Ссылки")));
        LinearLayout dlBox = cardContainer(false);
        dlBox.addView(toggleRow("image", Text.NO_WATERMARK, null,
                Download.isEnabled(), on -> Download.setEnabled(on)));
        dlBox.addView(divider());
        dlBox.addView(toggleRow("download_done", Local.of("Разрешать загрузку любых видео"), null,
                Download.isAlways(), on -> Download.setAlways(on)));
        dlBox.addView(divider());
        dlBox.addView(toggleRow("link", Local.of("Чистые ссылки (без слежки)"),
                Local.of("Убирать параметры отслеживания из ссылок"), ShareLinks.enabled(),
                ShareLinks::setEnabled));
        dlBox.addView(divider());
        int[] quals = {480, 720, 1080};
        int qIdx = FrameCapture.quality() == 480 ? 0 : FrameCapture.quality() == 1080 ? 2 : 1;
        dlBox.addView(StudioComponents.chipFlow(this, skin, a,
                new String[]{"480p", "720p", "1080p"}, qIdx, idx -> {
                    AccountAppearance.prefs(this).edit().putInt(FrameCapture.KEY, quals[idx]).apply();
                    rebuild();
                }));
        column.addView(wrapCard(dlBox));

        // Privacy / Ghost / Streaks / Reposts
        column.addView(sectionHeader(Local.of("Приватность, Огоньки и Репосты")));
        LinearLayout ghostBox = cardContainer(false);
        ghostBox.addView(toggleRow("visibility_off", Local.of("Не читать сообщения"), null,
                Ghost.on(Ghost.READ), on -> Ghost.set(Ghost.READ, on)));
        ghostBox.addView(divider());
        ghostBox.addView(toggleRow("edit", Local.of("Скрыть «печатает…»"), null,
                Ghost.on(Ghost.TYPING), on -> Ghost.set(Ghost.TYPING, on)));
        ghostBox.addView(divider());
        ghostBox.addView(toggleRow("eye_off", Local.of("Скрыть статус «В сети»"), null,
                Ghost.on(Ghost.ONLINE), on -> Ghost.set(Ghost.ONLINE, on)));
        ghostBox.addView(divider());
        ghostBox.addView(toggleRow("account_circle", Local.of("Не отмечаться в просмотрах профилей"), null,
                Ghost.on(Ghost.PROFILES), on -> Ghost.set(Ghost.PROFILES, on)));
        ghostBox.addView(divider());
        ghostBox.addView(toggleRow("eye_off", Local.of("Анонимный просмотр Историй (Stories)"), null,
                Ghost.on(Ghost.STORIES), on -> Ghost.set(Ghost.STORIES, on)));
        ghostBox.addView(divider());
        ghostBox.addView(toggleRow("shield", Local.of("Запрет скриншотов и скрытие превью"),
                Local.of("Защищает экран в недавних приложениях (FLAG_SECURE)"),
                ImbaFeatures.flagSecureEnabled(), on -> ImbaFeatures.setFlagSecure(this, on)));
        ghostBox.addView(divider());
        String curPin = ImbaFeatures.pinCode();
        ghostBox.addView(actionRow("fingerprint", Local.of("PIN-код на вход в ImbaTok Studio"),
                curPin.isEmpty() ? Local.of("Выключен") : Local.of("Установлен (••••)"), () -> {
                    Panel pp = Panel.with(this, skin, Local.of("PIN-код ImbaTok"));
                    pp.text(Local.of("Оставьте поле пустым, чтобы отключить PIN."));
                    final EditText pf = pp.field(Local.of("Например 1234"));
                    pf.setInputType(InputType.TYPE_CLASS_NUMBER);
                    pf.setText(ImbaFeatures.pinCode());
                    pp.primary(Local.of("Сохранить"), () -> {
                        ImbaFeatures.setPinCode(pf.getText().toString());
                        rebuild();
                    });
                    pp.show();
                }));
        ghostBox.addView(divider());
        ghostBox.addView(toggleRow("schedule", Text.STREAK_AUTO,
                Local.of("Расписание: ") + StreakSchedule.label(), Streaks.isEnabled(),
                on -> { Streaks.setEnabled(on); if (on) StreakAlarm.schedule(this, false); rebuild(); }));
        ghostBox.addView(divider());
        ghostBox.addView(actionRow("schedule", Local.of("Настроить время огоньков"),
                StreakAlarm.status(this), () -> StreakSchedule.choose(this, this::rebuild)));
        ghostBox.addView(divider());
        ghostBox.addView(actionRow("play_circle", Text.STREAK_ALL, null, () -> Streaks.sendAll(this)));
        ghostBox.addView(divider());
        ghostBox.addView(actionRow("repeat", Local.of("Удалить все мои репосты"), null,
                () -> RepostPurge.begin(this)));
        column.addView(wrapCard(ghostBox));

        // 3 New Useful Studio Features
        column.addView(sectionHeader(Local.of("Удобство и Автоматизация")));
        LinearLayout utilBox = cardContainer(false);
        int[] scrollSecs = {0, 15, 30, 45, 60};
        String[] scrollLabels = {Local.of("Автопрокрутка выкл"), "15с", "30с", "45с", "60с"};
        int scrollIdx = 0;
        int curScroll = ImbaFeatures.autoScrollSec();
        for (int i = 0; i < scrollSecs.length; i++) if (scrollSecs[i] == curScroll) scrollIdx = i;
        utilBox.addView(StudioComponents.chipFlow(this, skin, a, scrollLabels, scrollIdx, idx -> {
            ImbaFeatures.setAutoScrollSec(scrollSecs[idx]);
            rebuild();
        }));
        utilBox.addView(divider());
        int[] breakMins = {0, 30, 60, 90};
        String[] breakLabels = {Local.of("Перерыв выкл"), "30 мин", "60 мин", "90 мин"};
        int breakIdx = 0;
        int curBreak = ImbaFeatures.breakReminderMin();
        for (int i = 0; i < breakMins.length; i++) if (breakMins[i] == curBreak) breakIdx = i;
        utilBox.addView(StudioComponents.chipFlow(this, skin, a, breakLabels, breakIdx, idx -> {
            ImbaFeatures.setBreakReminderMin(breakMins[idx]);
            rebuild();
        }));
        utilBox.addView(divider());
        utilBox.addView(toggleRow("shield", Local.of("Подтверждение выхода «Назад»"),
                Local.of("Защита от случайного закрытия ленты"),
                ImbaFeatures.doubleBackEnabled(), ImbaFeatures::setDoubleBackEnabled));
        utilBox.addView(divider());
        utilBox.addView(actionRow("restart", Local.of("Быстрая очистка кэша журнала UI"),
                Local.of("Сейчас в сессии: ") + ImbaFeatures.sessionMinutes() + Local.of(" мин"), () -> {
                    Diary.clear();
                    Toast.makeText(this, Local.of("Журнал и кэш очищены"), Toast.LENGTH_SHORT).show();
                }));
        column.addView(wrapCard(utilBox));

        // Notifications
        column.addView(sectionHeader(Text.NOTIFICATIONS));
        LinearLayout notifBox = cardContainer(false);
        notifBox.addView(toggleRow("chat", Text.NOTIFY_MESSAGES, null,
                ModNotifications.option(0), on -> ModNotifications.set(ModNotifications.MESSAGES, on)));
        notifBox.addView(divider());
        notifBox.addView(toggleRow("notifications", Text.NOTIFY_PROMOS, null,
                ModNotifications.option(1), on -> ModNotifications.set(ModNotifications.PROMOS, on)));
        notifBox.addView(divider());
        notifBox.addView(toggleRow("notifications", Text.NOTIFY_OTHER, null,
                ModNotifications.option(2), on -> ModNotifications.set(ModNotifications.OTHER, on)));
        notifBox.addView(divider());
        notifBox.addView(actionRow("settings", Text.NOTIFY_SETTINGS, null,
                () -> ModNotifications.settings(this)));
        column.addView(wrapCard(notifBox));
    }

    // =========================================================================
    //  TAB 3: SYSTEM, LIVE EDITOR, CRASH TO GITHUB, PLUGINS, BACKUP, FLAGS
    // =========================================================================

    private void buildSystemTab() {
        // Free Live UI Editor controls
        column.addView(sectionHeader(Local.of("Свободный редактор интерфейса")));
        LinearLayout edBox = cardContainer(true);
        edBox.addView(actionRow("editor_free", Local.of("Открыть редактор в TikTok"),
                Local.of("Меняй форму, размер, скругление и стекло любой кнопки на экране"), () -> {
                    ViewEditor.begin();
                    finish();
                }));
        edBox.addView(divider());
        edBox.addView(actionRow("shapes", Local.of("Редактировать текущую Studio"),
                Local.of("Активных правил: ") + ViewEditor.count(), () -> ViewEditor.beginHere(this)));
        edBox.addView(divider());
        edBox.addView(actionRow("code", Local.of("Пресеты и JSON редактора"),
                Local.of("Сохранить раскладку, поделиться или импортировать JSON"), this::showEditorPresetsSheet));
        if (ViewEditor.count() > 0) {
            edBox.addView(divider());
            edBox.addView(actionRow("restart", Local.of("Сбросить все правки редактора"), null, () -> {
                ViewEditor.resetAll();
                rebuild();
            }));
        }
        column.addView(wrapCard(edBox));

        // GitHub Crash Reporting & Diagnostics
        column.addView(sectionHeader(Local.of("Сбои, GitHub и Диагностика")));
        LinearLayout crashBox = cardContainer(false);
        crashBox.addView(toggleRow("github_bug", Local.of("Автоперехват отчётов о сбоях"),
                Local.of("Сохраняет стек, стиль и журнал при каждом краше"), CrashReports.enabled(this),
                on -> CrashReports.set(this, on)));
        crashBox.addView(divider());
        crashBox.addView(actionRow("bug_report", Local.of("Менеджер краш-логов и GitHub"),
                Local.of("Накоплено отчётов: ") + CrashReports.pendingCount(this) + Local.of(" • 1-тап Issue в GitHub"),
                () -> {
                    subPage = "crashes";
                    savedScrollY = 0;
                    rebuild();
                }));
        crashBox.addView(divider());
        crashBox.addView(toggleRow("timeline", Local.of("Записывать подвисания"), null,
                Lag.wanted(), Lag::setWanted));
        crashBox.addView(divider());
        crashBox.addView(actionRow("article", Text.DIARY,
                Local.of("Живой журнал событий ImbaTok"), () -> {
                    subPage = "diary";
                    savedScrollY = 0;
                    rebuild();
                }));
        column.addView(wrapCard(crashBox));

        // Plugins
        column.addView(sectionHeader(Text.PLUGINS));
        LinearLayout plugBox = cardContainer(false);
        plugBox.addView(actionRow("extension", Local.of("Плагины и скрипты"),
                Local.of("Модулей: ") + Plugins.list().size() + Local.of(" • Скриптов: ") + ScriptPlugins.list(this).size(),
                () -> {
                    subPage = "plugins";
                    savedScrollY = 0;
                    rebuild();
                }));
        plugBox.addView(divider());
        plugBox.addView(actionRow("add", Local.of("Установить .mtp или создать скрипт"), null, this::showPluginAdd));
        column.addView(wrapCard(plugBox));

        // Profile Look & Account
        column.addView(sectionHeader(Local.of("Аккаунт и Профиль")));
        LinearLayout accBox = cardContainer(false);
        accBox.addView(toggleRow("view_compact", Text.NEW_PROFILE, null,
                Flags.isOn(Flags.KEY_NEW_PROFILE), on -> Flags.set(Flags.KEY_NEW_PROFILE, on)));
        accBox.addView(divider());
        String handle = Account.profileHandle();
        accBox.addView(actionRow("fingerprint", Local.of("ID аккаунта"),
                (handle != null && !handle.isEmpty() ? "@" + handle + " • " : "") + "UID: " + Account.id(),
                () -> {
                    copyText("UID: " + Account.id() + "\nSecUID: " + Account.secId());
                    Toast.makeText(this, Local.of("Скопировано"), Toast.LENGTH_SHORT).show();
                }));
        if (BioProof.available()) {
            accBox.addView(divider());
            accBox.addView(actionRow("verified_user", Local.of("Подтверждение профиля ImbaTok"),
                    Proof.proved() ? Local.of("Аккаунт подтверждён") : Local.of("Нажми для привязки значков"),
                    () -> BioProof.start((ok, msg) -> runOnUiThread(() -> {
                        Toast.makeText(this, msg != null ? msg : (ok ? "OK" : Text.PROVE_FAILED), Toast.LENGTH_LONG).show();
                        rebuild();
                    }))));
        }
        column.addView(wrapCard(accBox));

        // Backup & Updates & Flags & Links
        column.addView(sectionHeader(Local.of("Бэкап, Обновления и Флаги")));
        LinearLayout sysBox = cardContainer(false);
        sysBox.addView(actionRow("backup", Text.BACKUP_EXPORT, Text.BACKUP_EXPORT_NOTE, this::startExportBackup));
        sysBox.addView(divider());
        sysBox.addView(actionRow("download", Text.BACKUP_IMPORT, Text.BACKUP_IMPORT_NOTE, this::startImportBackup));
        sysBox.addView(divider());
        sysBox.addView(actionRow("restore", Text.BACKUP_RESET, Text.BACKUP_RESET_NOTE, this::pickResetGroup));
        sysBox.addView(divider());
        sysBox.addView(actionRow("update", Text.UPDATE,
                Updater.newer() ? Text.UPDATE_THERE_IS + " " + Updater.latest()
                        : Local.of("Версия ") + Version.MOD + " • " + Local.of("Проверить GitHub"),
                () -> Updater.check(this, true)));
        if (Updater.waiting(this)) {
            sysBox.addView(divider());
            sysBox.addView(actionRow("download_done", Text.UPDATE_INSTALL, null, () -> Updater.install(this)));
        }
        sysBox.addView(divider());
        sysBox.addView(actionRow("code", Text.DEV_FLAGS,
                Local.of("Переопределено: ") + Flags.overrides().size(), () -> {
                    subPage = "flags";
                    savedScrollY = 0;
                    rebuild();
                }));
        sysBox.addView(divider());
        sysBox.addView(actionRow("link", Local.of("Репозиторий ImbaTok на GitHub"),
                ChannelBanner.URL, () -> openUrl(ChannelBanner.URL)));
        column.addView(wrapCard(sysBox));
    }

    // =========================================================================
    //  SUBPAGES: CRASHES TO GITHUB, COUNTRY, PLUGINS, FLAGS, DIARY, VIDEO STATS
    // =========================================================================

    private void buildCrashesView() {
        int a = accent();
        LinearLayout top = cardContainer(true);
        top.addView(actionRow("github_bug", Local.of("Создать тестовый отчёт о сбое"),
                Local.of("Проверит формат стека и позволит сразу отправить Issue"), () -> {
                    CrashReports.createTestReport(this);
                    rebuild();
                }));
        top.addView(divider());
        top.addView(actionRow("sliders", Local.of("Настроить Webhook / GitHub Token"),
                CrashReports.getWebhook(this).isEmpty() && CrashReports.getToken(this).isEmpty()
                        ? Local.of("Режим 1-тап через браузер GitHub (опционально токен)")
                        : Local.of("Автоотправка настроена"),
                this::showCrashEndpointDialog));
        top.addView(divider());
        top.addView(actionRow("article", Local.of("Скопировать диагностику устройства"), null, () -> {
            copyText(Diagnostics.fullReport());
            Toast.makeText(this, Local.of("Скопировано"), Toast.LENGTH_SHORT).show();
        }));
        column.addView(wrapCard(top));

        List<File> files = CrashReports.listReports(this);
        column.addView(sectionHeader(Local.of("Сохранённые сбои (") + files.size() + ")"));
        if (files.isEmpty()) {
            LinearLayout empty = cardContainer(false);
            empty.addView(actionRow("download_done", Local.of("Сбоев не зафиксировано"),
                    Local.of("При любом необработанном исключении лог появится здесь"), () -> {}));
            column.addView(wrapCard(empty));
            return;
        }

        for (final File f : files) {
            LinearLayout c = cardContainer(false);
            c.addView(actionRow("bug_report", f.getName(), CrashReports.readSummary(f), () -> {
                Panel p = Panel.with(this, skin, f.getName());
                p.text(CrashReports.formatMarkdown(f));
                p.primary(Local.of("Открыть Issue в GitHub"), () -> CrashReports.openGitHubIssue(this, f));
                p.quiet(Local.of("Отправить через Webhook/API"), () -> CrashReports.sendNow(this, f, () -> {
                    runOnUiThread(() -> {
                        Toast.makeText(this, Local.of("Отправка завершена"), Toast.LENGTH_SHORT).show();
                        rebuild();
                    });
                }));
                p.quiet(Local.of("Скопировать Markdown"), () -> {
                    copyText(CrashReports.formatMarkdown(f));
                    Toast.makeText(this, Local.of("Скопировано"), Toast.LENGTH_SHORT).show();
                });
                p.show();
            }));
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(dp(14), 0, dp(14), dp(12));
            TextView gh = primaryPill(Local.of("В GitHub Issue"), () -> CrashReports.openGitHubIssue(this, f));
            TextView cp = tonalPill(Local.of("Копировать"), () -> {
                copyText(CrashReports.formatMarkdown(f));
                Toast.makeText(this, Local.of("Скопировано"), Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            l1.rightMargin = dp(8);
            btns.addView(gh, l1);
            btns.addView(cp, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            c.addView(btns);
            column.addView(wrapCard(c));
        }

        LinearLayout clr = cardContainer(false);
        clr.addView(actionRow("restart", Local.of("Очистить все логи сбоев"), null, () -> {
            CrashReports.clearAll(this);
            rebuild();
        }));
        column.addView(wrapCard(clr));
    }

    private void buildCountryPickerView() {
        String cur = ImbaTok.iso();
        LinearLayout list = cardContainer(false);
        for (int i = 0; i < ImbaTok.COUNTRIES.length; i++) {
            final String[] row = ImbaTok.COUNTRIES[i];
            if (i > 0) list.addView(divider());
            boolean sel = row[ImbaTok.ISO].equals(cur);
            list.addView(actionRow(sel ? "download_done" : "public",
                    row[ImbaTok.LABEL] + " (" + row[ImbaTok.ISO].toUpperCase(Locale.ROOT) + ")",
                    sel ? Local.of("Выбрана сейчас") : null, () -> {
                        ImbaTok.setIso(row[ImbaTok.ISO]);
                        markRestartNeeded();
                        subPage = "";
                        rebuild();
                    }));
        }
        column.addView(wrapCard(list));
    }

    private void buildPluginsView() {
        LinearLayout head = cardContainer(false);
        head.addView(actionRow("add", Local.of("Добавить плагин (.mtp / скрипт)"), null, this::showPluginAdd));
        head.addView(divider());
        head.addView(actionRow("code", Local.of("Магазин модулей ImbaTok"), null,
                () -> startActivity(new Intent(this, StoreActivity.class))));
        column.addView(wrapCard(head));

        List<ScriptPlugins.Program> scripts = ScriptPlugins.list(this);
        if (!scripts.isEmpty()) {
            column.addView(sectionHeader(Local.of("Скрипт-плагины")));
            LinearLayout sBox = cardContainer(false);
            for (int i = 0; i < scripts.size(); i++) {
                final ScriptPlugins.Program prog = scripts.get(i);
                if (i > 0) sBox.addView(divider());
                boolean on = getSharedPreferences(ScriptPlugins.STORE, 0).getBoolean("on:" + prog.id, false);
                sBox.addView(actionRow("code", prog.name,
                        on ? Local.of("Включён") : Local.of("Выключен"),
                        () -> ScriptPlugins.details(this, prog, this::rebuild)));
            }
            column.addView(wrapCard(sBox));
        }

        List<Plugins.Info> installed = Plugins.list();
        column.addView(sectionHeader(Local.of("Модули .mtp")));
        if (installed.isEmpty()) {
            LinearLayout empty = cardContainer(false);
            empty.addView(actionRow("extension", Local.of("Пока нет установленных плагинов"),
                    Local.of("Откройте .mtp файл или загляните в Магазин"), this::showPluginAdd));
            column.addView(wrapCard(empty));
            return;
        }
        for (final Plugins.Info info : installed) {
            LinearLayout card = cardContainer(false);
            boolean on = Plugins.isEnabled(info.id);
            card.addView(toggleRow("extension", info.name + " v" + info.version,
                    info.author != null ? info.author : "", on, wanted -> {
                        Net.away("plugin toggle", () -> {
                            Plugins.setEnabled(info.id, wanted);
                            runOnUiThread(() -> {
                                markRestartNeeded();
                                rebuild();
                            });
                        });
                    }));
            card.addView(divider());
            card.addView(actionRow("sliders", Local.of("Параметры / Удалить"), null, () -> {
                openPluginInfo = info;
                subPage = "plugin_detail";
                savedScrollY = 0;
                rebuild();
            }));
            column.addView(wrapCard(card));
        }
    }

    private void buildPluginSettingsView(final Plugins.Info info) {
        if (Plugins.isEnabled(info.id) && Plugins.openSettings(info.id, this)) {
            subPage = "plugins";
            return;
        }
        LinearLayout card = cardContainer(false);
        boolean addedRows = false;
        if (Plugins.isEnabled(info.id)) {
            SharedPreferences store = getSharedPreferences("plugin:" + info.id, MODE_PRIVATE);
            for (final Plugins.Row item : Plugins.rows()) {
                if (!info.id.equals(item.plugin)) continue;
                if (addedRows) card.addView(divider());
                addedRows = true;
                if (item.kind == Plugins.Row.TOGGLE) {
                    card.addView(toggleRow("sliders", item.title, item.detail,
                            store.getBoolean(item.key, item.def != 0),
                            on -> {
                                store.edit().putBoolean(item.key, on).apply();
                                Plugins.settingsChanged(item.plugin, item.key);
                            }));
                } else if (item.kind == Plugins.Row.SLIDER) {
                    card.addView(StudioComponents.expressiveSlider(this, skin, accent(),
                            item.title, store.getInt(item.key, item.def), item.min, item.max, "",
                            v -> {
                                store.edit().putInt(item.key, v).apply();
                                Plugins.settingsChanged(item.plugin, item.key);
                            }));
                } else {
                    card.addView(actionRow("tune", item.title, item.detail, () -> {}));
                }
            }
        }
        if (!addedRows) {
            String why = Plugins.problem(info.id);
            card.addView(actionRow("extension", info.name,
                    why != null ? why : Local.of("Отдельных настроек нет"), () -> {}));
        }
        card.addView(divider());
        card.addView(actionRow("restart", Text.PLUGIN_REMOVE, null, () -> askToRemovePlugin(info)));
        column.addView(wrapCard(card));
    }

    private void buildFlagsView() {
        LinearLayout filterBox = cardContainer(false);
        EditText et = new EditText(this);
        et.setHint(Local.of("Фильтр флагов (ключ)…"));
        et.setText(flagQuery);
        et.setTextColor(skin.text);
        et.setHintTextColor(skin.muted());
        et.setBackground(null);
        et.setPadding(dp(16), dp(12), dp(16), dp(12));
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                flagQuery = s == null ? "" : s.toString();
            }
        });
        filterBox.addView(et);
        filterBox.addView(divider());
        filterBox.addView(actionRow("search", Local.of("Применить фильтр"), null, this::rebuild));
        filterBox.addView(divider());
        filterBox.addView(actionRow("restart", Local.of("Сбросить все переопределения"), null, () -> {
            Flags.clearOverrides();
            markRestartNeeded();
            rebuild();
        }));
        column.addView(wrapCard(filterBox));

        List<Flags.Known> list = Flags.catalogue();
        String q = flagQuery.toLowerCase(Locale.ROOT).trim();
        int shown = 0;
        LinearLayout items = cardContainer(false);
        for (final Flags.Known f : list) {
            if (!q.isEmpty() && !f.key.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (shown >= 60) break;
            if (shown > 0) items.addView(divider());
            Object cur = Flags.own(f);
            items.addView(actionRow("code", f.key,
                    Local.of("Значение: ") + String.valueOf(cur),
                    () -> {
                        Panel p = Panel.with(this, skin, f.key);
                        final EditText flagInput = p.field(Local.of("Новое значение"));
                        flagInput.setText(String.valueOf(cur));
                        p.primary(Local.of("Применить"), () -> {
                            Flags.override(f, Flags.parse(f, flagInput.getText().toString()));
                            markRestartNeeded();
                            rebuild();
                        });
                        p.show();
                    }));
            shown++;
        }
        column.addView(wrapCard(items));
    }

    private void buildDiaryView() {
        LinearLayout box = cardContainer(false);
        List<String> lines = Diary.lines();
        TextView tv = new TextView(this);
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, lines.size() - 80);
        for (int i = lines.size() - 1; i >= start; i--) sb.append(lines.get(i)).append('\n');
        tv.setText(sb.length() == 0 ? Local.of("Журнал пуст") : sb.toString());
        tv.setTextColor(skin.text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.addView(tv);
        box.addView(divider());
        box.addView(actionRow("restart", Local.of("Очистить журнал"), null, () -> {
            Diary.clear();
            rebuild();
        }));
        column.addView(wrapCard(box));
    }

    private void buildStatsView() {
        Bundle b = statsBundle;
        if (b == null) return;
        LinearLayout box = cardContainer(false);
        long views = b.getLong("views", 0);
        long likes = b.getLong("likes", 0);
        long comments = b.getLong("comments", 0);
        long shares = b.getLong("shares", 0);
        long saves = b.getLong("saves", 0);
        String author = b.getString("author", "");
        String desc = b.getString("desc", "");
        box.addView(actionRow("play_circle", (author.isEmpty() ? "TikTok Video" : "@" + author),
                desc, () -> {}));
        box.addView(divider());
        box.addView(actionRow("timeline", Local.of("Просмотры: ") + views + " • " + Local.of("Лайки: ") + likes,
                Local.of("Комментарии: ") + comments + " • " + Local.of("Репосты: ") + shares + " • " + Local.of("Сохранения: ") + saves,
                () -> {
                    copyText("Views: " + views + "\nLikes: " + likes + "\nComments: " + comments + "\nShares: " + shares + "\nSaves: " + saves);
                    Toast.makeText(this, Local.of("Скопировано"), Toast.LENGTH_SHORT).show();
                }));
        column.addView(wrapCard(box));
    }

    // =========================================================================
    //  SEARCH RESULTS
    // =========================================================================

    private void populateSearchResults() {
        if (searchResultsBox == null) return;
        searchResultsBox.removeAllViews();
        String q = searchQuery.toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) return;

        LinearLayout results = cardContainer(false);
        int hits = 0;
        hits += addSearchHit(results, hits, q, "стиль expressive material you liquid glass акрил", Local.of("Стили интерфейса и Жидкое стекло"), () -> { searchQuery = ""; activeTab = 1; rebuild(); });
        hits += addSearchHit(results, hits, q, "тема цвет круг палитра акцент обои amoled", Local.of("Цветовой круг и палитра тем"), () -> { searchQuery = ""; activeTab = 1; rebuild(); });
        hits += addSearchHit(results, hits, q, "шрифт текст эмодзи анимация набора курсор", Local.of("Шрифты, Эмодзи и Анимация набора"), () -> { searchQuery = ""; activeTab = 1; rebuild(); });
        hits += addSearchHit(results, hits, q, "баннер профиль аватарка форма кнопки ленты панель", Local.of("Профиль, баннер, аватарка и кнопки ленты"), () -> { searchQuery = ""; activeTab = 1; rebuild(); });
        hits += addSearchHit(results, hits, q, "свободный редактор ui кнопка размер скругление стекло", Local.of("Свободный редактор UI"), () -> { searchQuery = ""; openEditorLauncherSheet(); });
        hits += addSearchHit(results, hits, q, "реклама лента эфиры фото истории дата скорость fps", Local.of("Лента, плеер и фильтры"), () -> { searchQuery = ""; activeTab = 2; rebuild(); });
        hits += addSearchHit(results, hits, q, "регион страна скачать водяной знак ссылки sponsorblock", Local.of("Регион, загрузки и SponsorBlock"), () -> { searchQuery = ""; subPage = "country"; rebuild(); });
        hits += addSearchHit(results, hits, q, "сбой краш логи github диагностика журнал", Local.of("Сбои и отправка в GitHub"), () -> { searchQuery = ""; subPage = "crashes"; rebuild(); });
        hits += addSearchHit(results, hits, q, "плагин скрипт магазин бэкап сброс обновление флаги", Local.of("Плагины, Бэкап и Система"), () -> { searchQuery = ""; activeTab = 3; rebuild(); });

        if (hits == 0) {
            results.addView(actionRow("search", Local.of("Ничего не найдено по запросу «" + searchQuery + "»"), null, () -> {}));
        }
        searchResultsBox.addView(wrapCard(results));
    }

    private int addSearchHit(LinearLayout parent, int curHits, String q, String keywords, String title, Runnable action) {
        if (!keywords.contains(q) && !title.toLowerCase(Locale.ROOT).contains(q)) return 0;
        if (curHits > 0) parent.addView(divider());
        parent.addView(actionRow("search", title, Local.of("Перейти к разделу"), action));
        return 1;
    }

    // =========================================================================
    //  ACTIVITY RESULTS & INTENT HANDLERS
    // =========================================================================

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri source = data.getData();

        if (requestCode == CREATE_BACKUP) {
            boolean ok = Backup.write(this, source);
            Screen.say(ok ? Text.BACKUP_DONE : Text.BACKUP_FAILED);
        } else if (requestCode == PICK_BACKUP) {
            reviewBackup(source);
        } else if (requestCode == PICK_FONT) {
            if (Fonts.take(this, source, false)) {
                markRestartNeeded();
                rebuild();
                Screen.say(Local.of("Шрифт установлен"));
            }
        } else if (requestCode == PICK_EMOJI) {
            if (Fonts.take(this, source, true)) {
                markRestartNeeded();
                rebuild();
                Screen.say(Local.of("Пакет эмодзи установлен"));
            }
        } else if (requestCode == PICK_PLUGIN) {
            reviewPlugin(source);
        } else if (requestCode == PICK_STYLE) {
            reviewStyle(source);
        } else if (requestCode == CREATE_STYLE) {
            writeActiveStyleToUri(source);
        } else if (requestCode == PICK_BANNER) {
            if (ProfileMd3.saveBannerFromUri(this, source)) {
                rebuild();
                Toast.makeText(this, Local.of("Картинка баннера обновлена"), Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, Local.of("Не удалось прочитать фото"), Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == CustomIcon.PICK) {
            CustomIcon.offer(this, source);
            rebuild();
        }
    }

    private void openStats(Intent intent) {
        Bundle b = intent == null ? null : intent.getBundleExtra(VideoStats.EXTRA);
        if (b != null) {
            statsBundle = b;
            subPage = "stats";
        }
    }

    private void openPluginFile(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(OPEN_PLUGIN, false) || intent.getData() == null) return;
        final Uri file = intent.getData();
        intent.removeExtra(OPEN_PLUGIN);
        subPage = "plugins";
        root.post(() -> reviewPlugin(file));
    }

    private void openStyleFile(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(OPEN_STYLE, false) || intent.getData() == null) return;
        final Uri file = intent.getData();
        intent.removeExtra(OPEN_STYLE);
        activeTab = 1;
        root.post(() -> reviewStyle(file));
    }

    // =========================================================================
    //  SHEETS & ACTIONS (Style, Editor, Backup, Plugins, Crashes)
    // =========================================================================

    private void applyDesignStyle(String key) {
        Design.choose(this, key);
        markRestartNeeded();
        dressWindow();
        rebuild();
    }

    private void openEditorLauncherSheet() {
        Panel p = Panel.with(this, skin, Local.of("Свободный редактор UI"));
        p.text(Local.of("Нажми на любой элемент или кнопку на экране, чтобы изменить форму, скругление, размер, цвета или наложить Жидкое Стекло."));
        p.primary(Local.of("Запустить в ленте TikTok"), () -> {
            ViewEditor.begin();
            finish();
        });
        p.quiet(Local.of("Редактировать этот экран (Studio)"), () -> ViewEditor.beginHere(this));
        p.quiet(Local.of("Пресеты и JSON (") + ViewEditor.count() + ")", this::showEditorPresetsSheet);
        p.show();
    }

    private void showEditorPresetsSheet() {
        Panel p = Panel.with(this, skin, Local.of("Пресеты и JSON редактора"));
        List<String> presets = ViewEditor.listPresets();
        p.text(presets.isEmpty()
                ? Local.of("Сохранённых пресетов пока нет. Активных правил: ") + ViewEditor.count()
                : Local.of("Нажми на пресет чтобы загрузить (активно правил: ") + ViewEditor.count() + ")");
        for (final String name : presets) {
            p.option(name, false, true, () -> {
                ViewEditor.loadPreset(name);
                rebuild();
                Toast.makeText(this, Local.of("Загружен пресет: ") + name, Toast.LENGTH_SHORT).show();
            });
        }
        p.primary(Local.of("Сохранить как пресет"), () -> {
            Panel np = Panel.with(this, skin, Local.of("Имя пресета"));
            final EditText nameInput = np.field(Local.of("Название"));
            np.primary(Local.of("Сохранить"), () -> {
                String n = nameInput.getText().toString().trim();
                if (!n.isEmpty()) {
                    ViewEditor.savePreset(n);
                    Toast.makeText(this, Local.of("Сохранено"), Toast.LENGTH_SHORT).show();
                }
            });
            np.show();
        });
        p.quiet(Local.of("Экспорт JSON в буфер"), () -> {
            copyText(ViewEditor.exportJson());
            Toast.makeText(this, Local.of("JSON скопирован"), Toast.LENGTH_SHORT).show();
        });
        p.quiet(Local.of("Импорт JSON из поля"), () -> {
            Panel ip = Panel.with(this, skin, Local.of("Импорт JSON редактора"));
            final EditText jsonInput = ip.field("{...}");
            ip.primary(Local.of("Применить"), () -> {
                boolean ok = ViewEditor.importJson(jsonInput.getText().toString());
                Toast.makeText(this, ok ? Local.of("Импортировано") : Local.of("Некорректный JSON"), Toast.LENGTH_SHORT).show();
                rebuild();
            });
            ip.show();
        });
        p.show();
    }

    private void showCrashEndpointDialog() {
        Panel p = Panel.with(this, skin, Local.of("Webhook / GitHub Token"));
        p.text(Local.of("Опционально для автоматической фоновой отправки. По умолчанию используется отправка через форму GitHub Issues."));
        final EditText hookInput = p.field("Webhook URL (https://...)");
        hookInput.setText(CrashReports.getWebhook(this));
        p.primary(Local.of("Сохранить Webhook"), () -> {
            CrashReports.setWebhook(this, hookInput.getText().toString());
            rebuild();
        });
        p.quiet(Local.of("Задать GitHub Token"), () -> {
            Panel tp = Panel.with(this, skin, Local.of("GitHub Personal Access Token"));
            final EditText tokenInput = tp.field("ghp_...");
            tokenInput.setText(CrashReports.getToken(this));
            tp.primary(Local.of("Сохранить Token"), () -> {
                CrashReports.setToken(this, tokenInput.getText().toString());
                rebuild();
            });
            tp.show();
        });
        p.show();
    }

    private void pickStyleFile() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, PICK_STYLE);
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    private void exportStyleFile() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE, UiStyle.fileName(Design.name()));
            startActivityForResult(intent, CREATE_STYLE);
        } catch (Throwable error) {
            Toast.makeText(this, String.valueOf(error), Toast.LENGTH_LONG).show();
        }
    }

    private void writeActiveStyleToUri(Uri dest) {
        try (OutputStream out = getContentResolver().openOutputStream(dest)) {
            if (out == null) return;
            UiStyle s = Design.style();
            String json = "{\n"
                    + "  \"name\": \"" + s.name + "\",\n"
                    + "  \"base\": \"" + (s.base == UiStyle.GLASS ? "glass" : s.base == UiStyle.FLUENT ? "fluent" : "md3") + "\",\n"
                    + "  \"blur\": " + Design.glassBlur() + ",\n"
                    + "  \"refraction\": " + Design.glassRefraction() + ",\n"
                    + "  \"dispersion\": " + Design.glassDispersion() + ",\n"
                    + "  \"tint\": " + Design.glassTint() + "\n"
                    + "}\n";
            out.write(json.getBytes(StandardCharsets.UTF_8));
            Toast.makeText(this, Local.of("Стиль сохранён"), Toast.LENGTH_SHORT).show();
        } catch (Throwable e) {
            Toast.makeText(this, String.valueOf(e), Toast.LENGTH_LONG).show();
        }
    }

    private void reviewStyle(final Uri source) {
        Net.away("style inspect", () -> {
            try (InputStream in = getContentResolver().openInputStream(source)) {
                if (in == null) return;
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = in.read(chunk)) >= 0) buf.write(chunk, 0, n);
                final byte[] raw = buf.toByteArray();
                final UiStyle preview = UiStyle.read(raw, "preview");
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    Panel p = Panel.with(this, skin, preview.name);
                    p.text(Local.of("Автор: ") + (preview.author != null ? preview.author : "ImbaTok Community"));
                    p.primary(Local.of("Установить и применить"), () -> {
                        try {
                            UiStyle installed = UiStyle.install(this, raw);
                            applyDesignStyle(installed.key);
                        } catch (UiStyle.Refused e) {
                            Toast.makeText(this, String.valueOf(e.getMessage()), Toast.LENGTH_LONG).show();
                        }
                    });
                    p.show();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> Toast.makeText(this, String.valueOf(error.getMessage()), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void askRemoveStyle(final UiStyle style) {
        new ModDialog.Builder(this, skin)
                .setTitle(Text.UI_FILE_REMOVE_ASK)
                .setMessage(style.name)
                .setNegativeButton(Text.CANCEL, null)
                .setPositiveButton(Text.UI_FILE_REMOVE, (d, w) -> {
                    boolean wearing = style.key.equals(Design.key());
                    UiStyle.remove(this, style.key);
                    if (wearing) applyDesignStyle("md3");
                    else rebuild();
                })
                .show();
    }

    private void startExportBackup() {
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "imbatok-backup.json");
            startActivityForResult(i, CREATE_BACKUP);
        } catch (Throwable e) {
            Toast.makeText(this, String.valueOf(e), Toast.LENGTH_LONG).show();
        }
    }

    private void startImportBackup() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_BACKUP);
        } catch (Throwable e) {
            Toast.makeText(this, String.valueOf(e), Toast.LENGTH_LONG).show();
        }
    }

    private void reviewBackup(final Uri source) {
        Screen.progress(Text.BACKUP_READING, 0);
        Net.away("backup", () -> {
            final Backup.Review review = Backup.review(this, source);
            if (review.fits()) Screen.progressDone();
            else Screen.progressGone();
            runOnUiThread(() -> {
                if (!review.fits()) {
                    Screen.say(Text.BACKUP_FAILED);
                    return;
                }
                new ModDialog.Builder(this, skin)
                        .setTitle(Text.BACKUP_IMPORT)
                        .setMessage(Text.backupPreview(review.count()))
                        .setNegativeButton(Text.CANCEL, null)
                        .setPositiveButton(Text.BACKUP_APPLY, (dialog, which) -> {
                            if (Backup.apply(this, review)) {
                                markRestartNeeded();
                                rebuild();
                                Screen.say(Text.BACKUP_DONE);
                            } else Screen.say(Text.BACKUP_FAILED);
                        })
                        .show();
            });
        });
    }

    private void pickResetGroup() {
        final String[] groups = {Text.RESET_APPEARANCE, Text.RESET_PLAYER, Text.RESET_FEED, Text.RESET_ALL};
        new ModDialog.Builder(this, skin)
                .setTitle(Text.BACKUP_RESET)
                .setItems(groups, (d, which) -> askToReset(which + 1))
                .setNegativeButton(Text.CANCEL, null)
                .show();
    }

    private void askToReset(final int group) {
        new ModDialog.Builder(this, skin)
                .setTitle(Text.BACKUP_RESET)
                .setMessage(Text.BACKUP_RESET_ASK)
                .setNegativeButton(Text.CANCEL, null)
                .setPositiveButton(Text.BACKUP_APPLY, (d, w) -> {
                    Backup.reset(this, group);
                    markRestartNeeded();
                    rebuild();
                })
                .show();
    }

    private void showPluginAdd() {
        Panel panel = Panel.with(this, skin, Local.of("Добавить плагин"));
        panel.primary(Local.of("Выбрать .mtp файл"), () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_PLUGIN);
        });
        panel.quiet(Local.of("Создать скрипт из шаблона"),
                () -> ScriptPlugins.edit(this, ScriptPlugins.SAMPLE, this::rebuild));
        panel.quiet(Local.of("Вставить JSON скрипта"),
                () -> ScriptPlugins.edit(this, "", this::rebuild));
        panel.quiet(Local.of("Магазин плагинов"),
                () -> startActivity(new Intent(this, StoreActivity.class)));
        panel.show();
    }

    private void reviewPlugin(final Uri source) {
        Net.away("plugin inspection", () -> {
            try {
                final PluginAudit.Report report = Plugins.inspect(this, source);
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    Panel panel = Panel.with(this, skin, Text.PLUGIN_REVIEW).text(report.summary());
                    panel.primary(Text.PLUGIN_INSTALL, () -> Net.away("plugin install", () -> {
                        try {
                            Plugins.install(this, source, report.digest);
                            runOnUiThread(() -> {
                                if (!isFinishing()) {
                                    markRestartNeeded();
                                    rebuild();
                                }
                            });
                            Screen.say(Text.PLUGIN_INSTALLED);
                        } catch (Throwable error) {
                            Screen.say(String.valueOf(error.getMessage()));
                        }
                    }));
                    panel.quiet(Local.of("Назад"), null).show();
                });
            } catch (Throwable error) {
                runOnUiThread(() -> {
                    if (!isFinishing()) {
                        Panel.with(this, skin, Local.of("Плагин не принят"))
                                .text(String.valueOf(error.getMessage()))
                                .quiet(Local.of("Назад"), null)
                                .show();
                    }
                });
            }
        });
    }

    private void askToRemovePlugin(final Plugins.Info info) {
        new ModDialog.Builder(this, skin)
                .setTitle(Text.PLUGIN_REMOVE_ASK)
                .setMessage(info.name + "  " + info.version)
                .setNegativeButton(Text.CANCEL, null)
                .setPositiveButton(Text.PLUGIN_REMOVE, (d, w) -> {
                    Plugins.uninstall(this, info.id);
                    openPluginInfo = null;
                    subPage = "plugins";
                    markRestartNeeded();
                    rebuild();
                })
                .show();
    }

    private void restartTikTok() {
        try {
            getSharedPreferences(ImbaTok.PREFS, MODE_PRIVATE).edit().putBoolean(KEY_RESTART_PENDING, false).apply();
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(launch);
            }
            finish();
            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable ignored) {
            finish();
        }
    }

    // =========================================================================
    //  ROW BUILDERS & UTILITIES
    // =========================================================================

    private LinearLayout cardContainer(boolean highlighted) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(StudioComponents.expressCardBg(this, skin, accent(), highlighted));
        return card;
    }

    private View wrapCard(View card) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(16), dp(2), dp(16), dp(10));
        wrap.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private View sectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(accent());
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(20), dp(12), dp(20), dp(6));
        return tv;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(skin.dark() ? 0x16FFFFFF : 0x12000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(52);
        lp.rightMargin = dp(16);
        v.setLayoutParams(lp);
        return v;
    }

    private View actionRow(String icon, String title, String subtitle, final Runnable onTap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setMinimumHeight(dp(56));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(SettingsGlyph.make(icon, accent()));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        iLp.rightMargin = dp(14);
        row.addView(iv, iLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(skin.text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextColor(skin.muted());
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(v -> {
            Motion.press(v);
            onTap.run();
        });
        return row;
    }

    interface ToggleChanged { void onChanged(boolean on); }

    private View toggleRow(String icon, String title, String subtitle, boolean initial, final ToggleChanged cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setMinimumHeight(dp(58));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(SettingsGlyph.make(icon, accent()));
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        iLp.rightMargin = dp(14);
        row.addView(iv, iLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(skin.text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(subtitle);
            s.setTextColor(skin.muted());
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final M3Switch sw = new M3Switch(this);
        int a = accent();
        int trackOff = Expressive.mix(skin.card, skin.text, 0.16f);
        sw.colours(a, trackOff, skin.card);
        sw.setChecked(initial, false);
        sw.setOnChanged(on -> cb.onChanged(on));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.leftMargin = dp(10);
        row.addView(sw, sLp);

        row.setOnClickListener(v -> sw.performClick());
        return row;
    }

    private TextView primaryPill(String text, Runnable onClick) {
        TextView b = new TextView(this);
        int a = accent();
        b.setText(text);
        b.setTextColor(StudioComponents.contrastInk(a));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(14), dp(11), dp(14), dp(11));
        b.setBackground(StudioComponents.roundedRect(a, dpf(18f), 0, 0));
        b.setOnClickListener(v -> {
            Motion.press(v);
            onClick.run();
        });
        return b;
    }

    private TextView tonalPill(String text, Runnable onClick) {
        TextView b = new TextView(this);
        int a = accent();
        b.setText(text);
        b.setTextColor(skin.text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(14), dp(11), dp(14), dp(11));
        b.setBackground(StudioComponents.roundedRect(
                Expressive.mix(skin.card, a, 0.18f), dpf(18f),
                (a & 0x00FFFFFF) | 0x44000000, dp(1f)));
        b.setOnClickListener(v -> {
            Motion.press(v);
            onClick.run();
        });
        return b;
    }

    private int roleDefaultColor(String role) {
        if (AppearanceColors.ACCENT.equals(role)) return accent();
        if (AppearanceColors.BACKGROUND.equals(role)) return Design.pageColour(this);
        if (AppearanceColors.SURFACE.equals(role)) return Design.cardColour(this);
        if (AppearanceColors.LIKE.equals(role) || AppearanceColors.COMMENT_LIKE.equals(role)) return 0xFFFF2C55;
        return accent();
    }

    private static int indexOf(String[] arr, String val) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(val)) return i;
        return 0;
    }

    private static String countryLabel(String iso) {
        String[] row = ImbaTok.row(iso);
        return row != null ? row[ImbaTok.LABEL] : iso.toUpperCase(Locale.ROOT);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable ignored) {}
    }

    private void copyText(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("ImbaTok", text));
        } catch (Throwable ignored) {}
    }

    private void hideKeyboard() {
        try {
            View v = getCurrentFocus();
            if (v != null) {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {}
    }

    private static String fontDisplayName(String key) {
        if (Fonts.ROUNDED.equals(key)) return "Nunito";
        if (Fonts.SYSTEM.equals(key)) return Local.of("Системный");
        if (Fonts.SANS.equals(key)) return "Sans";
        if (Fonts.SANS_LIGHT.equals(key)) return "Light";
        if (Fonts.SANS_CONDENSED.equals(key)) return "Condensed";
        if (Fonts.SERIF.equals(key)) return "Serif";
        if (Fonts.MONOSPACE.equals(key)) return "Mono";
        if (Fonts.CURSIVE.equals(key)) return "Cursive";
        return key;
    }

    private int dp(float v) { return StudioComponents.dp(this, v); }
    private float dpf(float v) { return StudioComponents.dpf(this, v); }
}
