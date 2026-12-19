package dev.sotkai.island;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import static dev.sotkai.island.Ui.*;

/** The same tab content runs inside the app and the WindowManager overlay. */
final class Panel {
    static final int HOME = 0, TIMER = 1, FOCUS = 2, USAGE = 3, APPS = 4, NOTES = 5,
            CALC = 6, STYLE = 7, CAPTURE = 8;
    static final String[] LABELS = {"Главная", "Таймер", "Фокус", "Итоги дня", "Приложения",
            "Заметки", "Калькулятор", "Стиль", "Снимок"};
    static final int[] ICONS = {R.drawable.ic_house, R.drawable.ic_timer, R.drawable.ic_moon,
            R.drawable.ic_chart_no_axes_column, R.drawable.ic_grid_2x2, R.drawable.ic_notebook_pen,
            R.drawable.ic_calculator, R.drawable.ic_palette, R.drawable.ic_crop};
    static final int EDIT_NOTE = 10, CUSTOM_TIME = 11, PICK_APPS = 12, DESIGN = 13,
            SETTINGS = 14, WEATHER = 15, PERMISSION = 16;

    interface Host {
        void collapse();
        void refresh();
        void resize();
        void action(int type, int value);
    }

    static final class State {
        int tab;
        boolean stopwatch, volumeVisible;
        int scroll;
        int tabScroll;
        String expression = "";
        boolean solved;
        State(int tab) { this.tab = Look.clamp(tab, 0, LABELS.length - 1); }
    }

    final Ui ui;
    final Look look;
    final Shell view;
    final State state;
    final Host host;
    final Signals s;
    final Prefs p;
    final LinearLayout body;
    final ScrollView content;
    final List<Runnable> updates = new ArrayList<>();
    long delay = 60_000;
    boolean interacting;
    private final int tab, charge, playerVersion, controlsVersion;
    private final boolean stopwatch, plugged, weather;
    private View chosen;
    private HorizontalScrollView tabs;

    Panel(Ui ui, Look style, State state, Signals signals, Host host) {
        this.ui = ui;
        look = style;
        this.state = state;
        this.host = host;
        s = signals;
        p = s.prefs;
        tab = state.tab;
        stopwatch = state.stopwatch;
        charge = s.charge;
        plugged = s.plugged;
        weather = tab == HOME && Weather.fresh(p);
        playerVersion = s.player.revision;
        controlsVersion = s.controlsVersion;
        view = new Shell(ui.c, look, false);
        LinearLayout box = ui.col();
        ui.pad(box, 0, 9, 0, 9);
        box.addView(navigation(), ui.lp(FILL, FIT));
        body = ui.col();
        ui.pad(body, 17, 10, 17, 9);
        content = ui.scroll(body);
        box.addView(content, ui.lp(FILL, FIT));
        view.addView(box, new FrameLayout.LayoutParams(FILL, FIT));
        switch (state.tab) {
            case TIMER -> new TimePage(this).render(false);
            case FOCUS -> new TimePage(this).render(true);
            case USAGE -> new ToolsPage(this).usage();
            case APPS -> new ToolsPage(this).apps();
            case NOTES -> new ToolsPage(this).notes();
            case CALC -> new ToolsPage(this).calculator();
            case STYLE -> new ToolsPage(this).style();
            case CAPTURE -> screenshot();
            default -> new HomePage(this).render();
        }
        tick();
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                v.removeOnLayoutChangeListener(this);
                content.scrollTo(0, state.scroll);
                if (chosen != null) {
                    int pos = Math.min(state.tabScroll, chosen.getLeft());
                    tabs.scrollTo(Math.max(pos, chosen.getRight() - tabs.getWidth()), 0);
                }
                content.setOnScrollChangeListener((unused, x, y, oldX, oldY) -> state.scroll = y);
                tabs.setOnScrollChangeListener((unused, x, y, oldX, oldY) -> state.tabScroll = x);
            }
        });
    }

    static List<Integer> order(Prefs p) {
        List<Integer> order = new ArrayList<>();
        order.add(HOME);
        for (String token : p.value(Prefs.TABS).split(",")) {
            try {
                int id = Integer.parseInt(token);
                if (id > HOME && id < LABELS.length && !order.contains(id)) order.add(id);
            } catch (NumberFormatException ignored) { }
        }
        for (int i = 1; i < LABELS.length; i++) if (!order.contains(i)) order.add(i);
        return order;
    }

    private View navigation() {
        LinearLayout header = ui.row();
        ui.pad(header, 10, 0, 5, 0);
        tabs = new HorizontalScrollView(ui.c);
        tabs.setHorizontalScrollBarEnabled(false);
        tabs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabs.setFadingEdgeLength(ui.dp(12));
        tabs.setHorizontalFadingEdgeEnabled(true);
        LinearLayout icons = ui.row();
        for (int i : order(p)) {
            boolean active = state.tab == i;
            FrameLayout target = new FrameLayout(ui.c);
            ImageView key = ui.icon(ICONS[i], active ? look.onAccent : look.sub);
            key.setBackground(ui.box(active ? look.accent : look.card, 13));
            ui.pad(key, 10, 10);
            target.addView(key, ui.at(40, 40, Gravity.CENTER));
            target.setContentDescription(LABELS[i]);
            target.setSelected(active);
            ui.tap(target, () -> page(i));
            target.setOnLongClickListener(v -> { Ui.toast(ui.c, LABELS[i]); return true; });
            icons.addView(target, ui.lp(46, 48));
            if (active) chosen = target;
        }
        tabs.addView(icons, new FrameLayout.LayoutParams(FIT, FIT));
        header.addView(tabs, ui.weight(FIT));
        header.addView(ui.key(R.drawable.ic_chevron_down, "Свернуть остров", look.sub, CLEAR, 22, 48,
                host::collapse));
        return header;
    }

    void page(int tab) {
        if (this.tab == tab && stopwatch == state.stopwatch) return;
        state.tab = tab;
        state.scroll = 0;
        host.refresh();
    }

    /** Time, position, volume and unrelated notifications don't invalidate the layout. */
    boolean matches(State next) {
        if (state != next || state.tab != tab || state.stopwatch != stopwatch) return false;
        if (tab == FOCUS) return controlsVersion == s.controlsVersion;
        if (tab != HOME) return true;
        return charge == s.charge && plugged == s.plugged && playerVersion == s.player.revision
                && controlsVersion == s.controlsVersion && weather == Weather.fresh(p);
    }

    private void screenshot() {
        heading("Снимок экрана");
        explanation("Android запросит разрешение на один снимок. Остров скроется до открытия редактора. Защищённое содержимое может остаться пустым.");
        body.addView(action("Сделать снимок", () -> openEditor(true)), ui.lp(FILL, FIT));
        ui.space(body, 8);
        body.addView(secondary("Выбрать изображение", () -> openEditor(false)), ui.lp(FILL, FIT));
    }

    private void openEditor(boolean capture) {
        host.collapse();
        android.content.Intent intent = new android.content.Intent(ui.c,
                capture ? CaptureActivity.class : MarkupActivity.class);
        if (capture) intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!Access.launch(ui.c, intent)) Ui.toast(ui.c, "Не удалось открыть снимок");
    }

    void tick() {
        for (Runnable refresh : updates) refresh.run();
    }

    void heading(String label) {
        body.addView(ui.line(label, 22, look.ink, true));
        ui.space(body, 12);
    }

    TextView action(String label, Runnable run) {
        return ui.button(label, look.accent, look.onAccent, run);
    }

    TextView secondary(String label, Runnable run) {
        return ui.button(label, look.card, look.ink, run);
    }

    void explanation(String message) {
        body.addView(ui.text(message, 13, look.sub, false));
        ui.space(body, 12);
    }

    void require(int access, String text, String button) {
        explanation(text);
        body.addView(action(button, () -> host.action(PERMISSION, access)), ui.lp(FILL, FIT));
    }

    SeekBar slider(String name, int max, int position, IntConsumer change) {
        SeekBar slider = new SeekBar(ui.c);
        slider.setContentDescription(name);
        slider.setMax(max);
        slider.setProgress(position);
        slider.setProgressTintList(ColorStateList.valueOf(look.accent));
        slider.setThumbTintList(ColorStateList.valueOf(look.accent));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(look.stroke));
        slider.setSplitTrack(false);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user && !interacting) change.accept(value);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { interacting = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                interacting = false;
                change.accept(bar.getProgress());
            }
        });
        return slider;
    }
}
