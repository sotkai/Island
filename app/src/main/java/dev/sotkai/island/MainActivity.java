package dev.sotkai.island;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import static dev.sotkai.island.Ui.*;

public final class MainActivity extends Activity implements Panel.Host, Signals.Observer {
    static final int HOME = 0, DESIGN = 1, SETTINGS = 2;
    static final int PHOTO = 50, NOTIFICATIONS = 51;
    private static final String ROUTE = "dev.sotkai.island.OPEN";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable ticker = this::tick;
    private final Runnable rebuild = this::redrawData;
    private final int[] offsets = new int[3];
    private FrameLayout root, page, scrim;
    private ScrollView scroll;
    private LinearLayout nav;
    private final ImageView[] navIcons = new ImageView[3];
    private final TextView[] navLabels = new TextView[3];
    private int highlighted = -1;
    private Panel.State panelState;
    private Panel panel;
    private int section;
    private boolean started, enableOnReturn, panelDirty, dataPosted;
    private Dashboard dashboard;
    private final Runnable barChange = () -> {
        if (started && section == SETTINGS && !isFinishing() && !isDestroyed()) rebuild();
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsChanged = (prefs, key) -> {
        if (key == null || key.startsWith("timer.") || key.startsWith("watch.")
                || key.equals(Prefs.NOTES) || key.equals(Prefs.ON) || key.equals(Weather.STAMP)) {
            panelDirty = true;
            onData();
        }
    };

    Ui ui;
    Prefs p;
    Signals s;
    Editors editors;
    LensSetup lensSetup;
    int scenario = Compact.MUSIC;

    static Intent intent(Context c, int tab) {
        return new Intent(c, MainActivity.class).setAction(ROUTE).putExtra("tab", tab)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP |
                        Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    static Intent command(Context c, int tab, int type, int value) {
        return intent(c, tab).putExtra("command", type).putExtra("value", value);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        s = Signals.get(this);
        p = s.prefs;
        editors = new Editors(this);
        if (state != null) {
            enableOnReturn = state.getBoolean("enabling");
            section = state.getInt("section");
            scenario = state.getInt("demo");
            int[] restored = state.getIntArray("offsets");
            if (restored != null) System.arraycopy(restored, 0, offsets, 0, offsets.length);
            if (state.containsKey("tab")) {
                panelState = new Panel.State(state.getInt("tab"));
                panelState.expression = state.getString("expression", "");
                panelState.stopwatch = state.getBoolean("stopwatch");
            }
        } else if (p.has(Prefs.ON)) scenario = Compact.LIVE;
        configureWindow();
        LinearLayout content = ui.col();
        page = new FrameLayout(this);
        nav = ui.row();
        buildNavigation();
        content.addView(page, new LinearLayout.LayoutParams(FILL, 0, 1));
        content.addView(nav, ui.lp(FILL, FIT));
        root.addView(content, ui.at(FILL, FILL, Gravity.CENTER));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
        if (state == null) route(getIntent());
    }

    @SuppressWarnings("deprecation")
    private void configureWindow() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        StatusBars.layout(getWindow());
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(BG);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            StatusBars.inset(view, insets, p.has(Prefs.HIDE_STATUS_BAR));
            return insets;
        });
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && p != null) StatusBars.configure(getWindow(), p.has(Prefs.HIDE_STATUS_BAR));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (scroll != null) offsets[section] = scroll.getScrollY();
        out.putIntArray("offsets", offsets);
        out.putInt("section", section);
        out.putInt("demo", scenario);
        out.putBoolean("enabling", enableOnReturn);
        if (panelState != null) {
            out.putInt("tab", panelState.tab);
            out.putBoolean("stopwatch", panelState.stopwatch);
            out.putString("expression", panelState.expression);
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        route(intent);
    }

    private void route(Intent intent) {
        if (!ROUTE.equals(intent.getAction())) return;
        int tab = intent.getIntExtra("tab", -1);
        int command = intent.getIntExtra("command", 0);
        int value = intent.getIntExtra("value", 0);
        root.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (command == Panel.DESIGN || command == Panel.SETTINGS) {
                action(command, 0);
                return;
            }
            if (tab >= 0 && tab < Panel.LABELS.length) openPanel(tab);
            else select(HOME);
            if (command != 0) action(command, value);
        });
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        s.activityVisible = true;
        s.observe(this);
        p.data.registerOnSharedPreferenceChangeListener(prefsChanged);
        IslandApp.bars(this).observe(barChange);
        s.changed();
    }

    @Override protected void onResume() {
        super.onResume();
        StatusBars.configure(getWindow(), p.has(Prefs.HIDE_STATUS_BAR));
        if (!Settings.canDrawOverlays(this)) {
            if (p.has(Prefs.ON)) IslandService.disable(this);
            if (enableOnReturn) toast(this, "Доступ не выдан. Предпросмотр по-прежнему работает.");
        } else if (enableOnReturn || p.has(Prefs.ON)) {
            if (IslandService.enable(this) && enableOnReturn) {
                scenario = Compact.LIVE;
                toast(this, "Остров включён. Сверните приложение, чтобы его увидеть.");
            }
        }
        enableOnReturn = false;
        IslandApp.bars(this).refresh();
        s.player.connect(p.has(Prefs.MUSIC));
        // Revoking exact-alarm access clears scheduled alarms and terminates the process.
        // Re-arm existing future alarms when the user next returns, also in inexact mode.
        s.timers.rearm();
        new Notes(p).reschedule(true);
        Weather.refreshIfNeeded(p);
        rebuild();
        if (panelState != null) refresh();
    }

    @Override protected void onStop() {
        started = false;
        IslandApp.bars(this).forget(barChange);
        p.data.unregisterOnSharedPreferenceChangeListener(prefsChanged);
        s.activityVisible = false;
        s.release(this);
        s.changed();
        main.removeCallbacksAndMessages(null);
        dataPosted = false;
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (lensSetup != null) lensSetup.close();
        editors.close();
        super.onDestroy();
    }

    @Override public void onData() {
        if (!started || dataPosted) return;
        dataPosted = true;
        main.postDelayed(rebuild, 80);
    }

    private void redrawData() {
        dataPosted = false;
        if (!started) return;
        if (panelState != null) {
            if (panel != null && panel.interacting) onData();
            else if (panelDirty || panel == null || !panel.matches(panelState)) refresh();
            else tick();
            return;
        }
        if (dashboard == null || dashboard.islandOn != p.has(Prefs.ON)) rebuild();
        else {
            dashboard.refreshSignals();
            tick();
        }
    }

    void rebuild() {
        if (scroll != null) offsets[section] = scroll.getScrollY();
        dashboard = new Dashboard(this, section);
        scroll = ui.scroll(dashboard.build());
        page.removeAllViews();
        page.addView(scroll, ui.at(FILL, FILL, Gravity.TOP));
        dashboard.bindPreview(page, scroll);
        int y = offsets[section];
        ScrollView current = scroll;
        current.post(() -> current.scrollTo(0, y));
        highlightDestination();
        tick();
    }

    void select(int destination) {
        if (panelState != null) collapse();
        if (section == destination && scroll != null) {
            scroll.smoothScrollTo(0, 0);
            return;
        }
        if (scroll != null) offsets[section] = scroll.getScrollY();
        scroll = null;
        section = destination;
        rebuild();
        if (new Look(p).animate) {
            scroll.setAlpha(.4f);
            scroll.setTranslationY(ui.dp(8));
            scroll.animate().alpha(1).translationY(0).setDuration(180).start();
        }
    }

    // A preview refresh can arrive between DOWN and UP. Keep touch and
    // accessibility targets for the entire lifetime of the activity.
    private void buildNavigation() {
        nav.setBackgroundColor(BG);
        ui.pad(nav, 12, 5, 12, 6);
        String[] names = {"Остров", "Стиль", "Настройки"};
        int[] icons = {R.drawable.ic_island, R.drawable.ic_palette, R.drawable.ic_sliders_horizontal};
        for (int i = 0; i < names.length; i++) {
            int tab = i;
            LinearLayout button = ui.col();
            button.setGravity(Gravity.CENTER);
            ui.click(button, CLEAR, 18, () -> select(tab));
            ui.pad(button, 3, 6);
            navIcons[i] = ui.icon(icons[i], QUIET);
            button.addView(navIcons[i], ui.lp(24, 24));
            ui.space(button, 4);
            navLabels[i] = ui.line(names[i], 11.5f, QUIET, true);
            button.addView(navLabels[i], ui.lp(FIT, FIT));
            nav.addView(button, ui.weight(FIT));
        }
    }

    private void highlightDestination() {
        if (highlighted == section) return;
        highlighted = section;
        for (int i = 0; i < nav.getChildCount(); i++) {
            int color = i == section ? LIME : QUIET;
            nav.getChildAt(i).setSelected(i == section);
            navIcons[i].setColorFilter(color);
            navLabels[i].setTextColor(color);
        }
    }

    void toggleIsland() {
        if (p.has(Prefs.ON)) {
            IslandService.disable(this);
            scenario = Compact.MUSIC;
            rebuild();
        } else if (Settings.canDrawOverlays(this)) {
            if (IslandService.enable(this)) {
                scenario = Compact.LIVE;
                toast(this, "Сверните приложение, чтобы увидеть остров");
            }
            rebuild();
        } else permission(Access.OVERLAY);
    }

    void permission(int type) {
        if (type < 1 || type > Access.NOTIFY) return;
        if (type == Access.MEDIA && Access.listener(this)) {
            s.player.connect(p.has(Prefs.MUSIC));
            rebuild();
            if (panelState != null) refresh();
            return;
        }
        String[] titles = {"", "Поверх других приложений", "Музыка и уведомления",
                "Режим «Не беспокоить»", "Статистика использования", "Точные будильники",
                "Уведомления Island"};
        String[] details = {"",
                "Найдите Island в списке и разрешите показ поверх других приложений. Остров появится, когда вы выйдете из приложения. Его можно перетащить или выключить в любой момент.",
                "Android выдаёт общий доступ к уведомлениям для управления плеером и показа сообщений. Выберите Island и разрешите доступ. Текст сообщений скрыт по умолчанию. Музыка и сообщения не отправляются в интернет.",
                "В настройках разрешите Island переключать «Не беспокоить». На Android 15 и новее у Island свой режим. Другие активные режимы нужно выключать отдельно.",
                "Island использует время открытия приложений для итогов дня и скрытия острова в выбранных программах. Данные обрабатываются только на телефоне.",
                "Разрешите Island ставить точные будильники для таймеров и напоминаний. Иначе Android может отложить сигнал, пока телефон спит.",
                "Показывать напоминания, сигнал таймера и кнопку выключения острова в шторке."};
        new AlertDialog.Builder(this).setTitle(titles[type]).setMessage(details[type])
                .setNegativeButton("Позже", null).setPositiveButton("Продолжить", (d, which) -> {
                    if (type == Access.OVERLAY) enableOnReturn = true;
                    if (type == Access.NOTIFY && Build.VERSION.SDK_INT >= 33 &&
                            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            && (!p.has("askedPost") || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                        p.set("askedPost", true);
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATIONS);
                    } else Access.request(this, type);
                }).show();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code == NOTIFICATIONS) {
            rebuild();
            if (panelState != null) refresh();
        }
    }

    @SuppressWarnings("deprecation")
    void pickPhoto() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(intent, PHOTO); }
        catch (android.content.ActivityNotFoundException e) { toast(this, "Нет приложения для выбора фото"); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PHOTO && result == RESULT_OK && data != null && data.getData() != null) {
            Shell.savePhoto(p, data.getData(), saved -> {
                if (isDestroyed()) return;
                if (!saved) toast(this, "Не удалось открыть изображение");
                rebuild();
            });
        }
    }

    void openPanel(int tab) {
        panelState = new Panel.State(tab);
        refresh();
    }

    @Override public void refresh() {
        if (panelState == null) return;
        panelDirty = false;
        boolean first = scrim == null;
        if (first) {
            scrim = new FrameLayout(this);
            scrim.setBackgroundColor(0xb307080c);
            scrim.setOnClickListener(v -> collapse());
            root.addView(scrim, ui.at(FILL, FILL, Gravity.CENTER));
            root.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        } else scrim.removeAllViews();
        Look look = new Look(p);
        panel = new Panel(ui, look, panelState, s, this);
        panel.view.setClickable(true);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels - ui.dp(24), ui.dp(420));
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(width, FIT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        layout.setMargins(0, ui.dp(14), 0, ui.dp(14));
        scrim.addView(panel.view, layout);
        if (first && look.animate) {
            panel.view.setPivotY(0);
            panel.view.setAlpha(.55f);
            panel.view.setScaleX(.98f);
            panel.view.setScaleY(.95f);
            panel.view.animate().alpha(1).scaleX(1).scaleY(1).setDuration(look.duration)
                    .setInterpolator(new PathInterpolator(.2f, .94f, .4f, 1)).start();
        }
        tick();
    }

    @Override public void collapse() {
        if (scrim != null) root.removeView(scrim);
        root.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        scrim = null;
        panel = null;
        panelState = null;
        if (s.timers.read(Timers.TIMER) != null || s.timers.read(Timers.WATCH) != null) scenario = Compact.LIVE;
        rebuild();
    }

    @Override public void resize() { if (panel != null) panel.view.requestLayout(); }

    @Override public void action(int type, int value) {
        switch (type) {
            case Panel.EDIT_NOTE -> editors.note(value);
            case Panel.CUSTOM_TIME -> editors.timer();
            case Panel.PICK_APPS -> editors.apps(Prefs.FAVOURITES, "Быстрый запуск");
            case Panel.DESIGN -> select(DESIGN);
            case Panel.SETTINGS -> select(SETTINGS);
            case Panel.WEATHER -> editors.weather();
            case Panel.PERMISSION -> permission(value);
            default -> { }
        }
    }

    @Override public void onAlert(Signals.Alert event) {
        if (event.key == null && started) toast(this, event.title + " · " + event.body);
    }

    private void tick() {
        main.removeCallbacks(ticker);
        if (!started) return;
        s.timers.finishIfDue();
        long delay = 60_000 - System.currentTimeMillis() % 60_000;
        if (panel != null) {
            panel.tick();
            delay = Math.min(delay, panel.delay);
        }
        if (dashboard != null && dashboard.preview != null) {
            dashboard.preview.tick();
            delay = Math.min(delay, dashboard.preview.delay());
        }
        if (s.timers.read(Timers.TIMER) != null) delay = Math.min(delay, 1000);
        main.postDelayed(ticker, Math.max(80, delay));
    }

    // Android 8–12 fallback. Android 13+ registers the platform gesture callback in onCreate.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override @SuppressWarnings("deprecation")
    public void onBackPressed() { goBack(); }

    private void goBack() {
        if (panelState != null) collapse();
        else if (section != HOME) select(HOME);
        else finish();
    }
}
