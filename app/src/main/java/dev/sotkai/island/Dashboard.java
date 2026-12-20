package dev.sotkai.island;

import android.app.AlertDialog;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import static dev.sotkai.island.Ui.*;

/** Main screen and the shared, interactive preview at the top of the appearance editor. */
final class Dashboard {
    final MainActivity a;
    final Ui ui;
    final Prefs p;
    final int section;
    final boolean islandOn;
    final LinearLayout body;
    private FrameLayout stage;
    private FrameLayout pinnedStage;
    private boolean pinned;
    private LinearLayout modes;
    private int highlightedMode = Integer.MIN_VALUE;
    Compact preview;

    Dashboard(MainActivity activity, int section) {
        a = activity;
        ui = a.ui;
        p = a.p;
        this.section = section;
        islandOn = p.has(Prefs.ON);
        body = ui.col();
        ui.pad(body, 18, 8, 18, 22);
    }

    LinearLayout build() {
        boolean home = section == MainActivity.HOME;
        boolean style = section == MainActivity.DESIGN;
        LinearLayout header = ui.row();
        if (home) {
            header.addView(ui.icon(R.drawable.ic_island, LIME), ui.lp(36, 36));
            ui.space(header, 10);
        }
        TextView title = ui.line(home ? "Island" : style ? "Стиль" : "Настройки", 29, WHITE, true);
        title.setLetterSpacing(-.045f);
        header.addView(title, ui.weight(FIT));
        if (style) {
            header.addView(ui.key(R.drawable.ic_rotate_ccw, "Сбросить оформление", MUTED, CLEAR, 21, 48,
                    () -> new AlertDialog.Builder(a).setTitle("Вернуть исходный стиль?")
                            .setMessage("Сбросятся цвета, фото, эффекты, вкладки и блоки панели. Заметки и таймер останутся.")
                            .setPositiveButton("Сбросить", (d, i) -> {
                                Shell.forgetPhoto(p);
                                p.resetAppearance();
                                a.rebuild();
                            }).setNegativeButton("Отмена", null).show()));
        } else {
            header.addView(ui.key(R.drawable.ic_circle_help, "Как пользоваться", MUTED, CLEAR, 24, 48,
                    this::help));
        }
        body.addView(header, ui.lp(FILL, 54));
        ui.space(body, 10);
        if (section == MainActivity.SETTINGS) new SetupPage(this).render();
        else {
            previewArea(home);
            if (home) startPage();
            else new StylePage(this).render();
        }
        return body;
    }

    private void previewArea(boolean home) {
        FrameLayout frame = new FrameLayout(a);
        frame.setBackground(ui.box(0xff313658, 27));
        frame.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        frame.setClipToOutline(true);
        Vista landscape = new Vista(a, false);
        frame.addView(landscape, ui.at(FILL, FILL, Gravity.CENTER));
        stage = new FrameLayout(a);
        stage.setClipChildren(false);
        FrameLayout.LayoutParams anchor = ui.at(FILL, FILL, Gravity.TOP);
        anchor.bottomMargin = ui.dp(home ? 61 : 18);
        frame.addView(stage, anchor);
        if (home) {
            modes = ui.row();
            modes.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams controls = ui.at(FILL, 52, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            controls.setMargins(ui.dp(11), 0, ui.dp(11), ui.dp(9));
            frame.addView(modes, controls);
        }
        body.addView(frame, ui.lp(FILL, home ? 221 : 150));
        updatePreview(false);
        stage.setOnClickListener(v -> a.openPanel(preview.tab()));
        stage.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (oldR > oldL && r - l != oldR - oldL && r > l) stage.post(() -> updatePreview(false));
        });
    }

    // Keep one interactive instance while editing controls below the fold.
    void bindPreview(FrameLayout page, ScrollView scroll) {
        if (section != MainActivity.DESIGN) return;
        pinnedStage = new FrameLayout(a);
        pinnedStage.setBackgroundColor(0xfa101114);
        ui.pad(pinnedStage, 0, 8);
        pinnedStage.setVisibility(View.GONE);
        page.addView(pinnedStage, ui.at(FILL, FIT, Gravity.TOP));
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            boolean next = y >= ((View) stage.getParent()).getBottom() - ui.dp(24);
            if (next == pinned) return;
            pinned = next;
            pinnedStage.setVisibility(pinned ? View.VISIBLE : View.GONE);
            attachPreview();
        });
    }

    private void attachPreview() {
        Ui.detach(preview.view);
        (pinned ? pinnedStage : stage).addView(preview.view, ui.at(FIT, FIT, Gravity.CENTER));
    }

    void refreshSignals() {
        if (preview != null && !preview.canTickPreview()) updatePreview(false);
    }

    void updatePreview(boolean animate) {
        if (stage == null) return;
        Look look = new Look(p);
        int available = stage.getWidth() == 0 ? a.getResources().getDisplayMetrics().widthPixels - ui.dp(36) :
                stage.getWidth();
        int mode = a.scenario;
        if (section == MainActivity.DESIGN && (mode == Compact.MESSAGE || mode == Compact.TIMER)) mode = Compact.MUSIC;
        LensGeometry lens = null;
        if (section == MainActivity.DESIGN && p.centered()) {
            lens = CameraArea.read(a, a.getWindowManager(), a.getWindow().getDecorView())
                    .lens(p.lensMode(), p.number(Prefs.LENS_Y, 0), p.number(Prefs.LENS_GAP, 32), look.scale);
            if (lens.active && available < lens.gapPx + ui.dp(130)) lens = null;
        }
        if (preview != null) Ui.detach(preview.view);
        preview = new Compact(ui, a.s, look, mode, null, Math.max(1, available - ui.dp(20)), lens);
        attachPreview();
        ui.tap(preview.view, () -> a.openPanel(preview.tab()));
        if (animate && look.animate) {
            preview.view.setScaleX(.77f);
            preview.view.setAlpha(.5f);
            preview.view.animate().scaleX(1f).alpha(1f).setDuration(look.duration)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(.8f)).start();
        }
        if (modes == null) return;
        int selected = switch (preview.mode()) {
            case Compact.MUSIC, Compact.TIMER, Compact.MESSAGE -> preview.mode();
            default -> Compact.CLOCK;
        };
        if (highlightedMode == selected) return;
        highlightedMode = selected;
        modes.removeAllViews();
        int[] order = {Compact.CLOCK, Compact.MUSIC, Compact.TIMER, Compact.MESSAGE};
        int[] icons = {R.drawable.ic_clock, R.drawable.ic_music_2, R.drawable.ic_timer, R.drawable.ic_message_circle};
        String[] labels = {"Часы", "Музыка", "Таймер", "Чаты"};
        for (int i = 0; i < order.length; i++) {
            int choice = order[i];
            boolean active = choice == selected;
            int ink = active ? INK : WHITE;
            LinearLayout key = ui.row();
            key.setGravity(Gravity.CENTER);
            key.setContentDescription("Предпросмотр · " + labels[i]);
            key.setSelected(active);
            ui.click(key, active ? WHITE : 0x8c0d1020, 21, () -> {
                if (a.scenario == choice || (a.scenario == Compact.LIVE && preview.mode() == choice))
                    a.openPanel(preview.tab());
                else {
                    a.scenario = choice;
                    updatePreview(true);
                }
            });
            key.addView(ui.icon(icons[i], ink), ui.lp(18, 18));
            if (active) {
                ui.space(key, 6);
                key.addView(ui.line(labels[i], 13, ink, true));
            }
            if (i != 0) ui.space(modes, 6);
            modes.addView(key, new LinearLayout.LayoutParams(0, ui.dp(41), active ? 2.05f : 1));
        }
    }

    private void startPage() {
        ui.space(body, 15);
        boolean on = islandOn;
        LinearLayout power = ui.row();
        ui.click(power, on ? SURFACE : LIME, 19, a::toggleIsland);
        ui.pad(power, 17, 12);
        int color = on ? WHITE : INK;
        ImageView icon = ui.icon(R.drawable.ic_power, on ? LIME : INK);
        power.addView(icon, ui.lp(23, 23));
        ui.space(power, 13);
        power.addView(ui.line(on ? "Остров включён" : "Включить остров", 17, color, true), ui.weight(FIT));
        if (on) {
            TextView off = ui.line("Выключить", 13, MUTED, true);
            off.setBackground(ui.box(RAISED, 15));
            ui.pad(off, 10, 7);
            power.addView(off);
        } else power.addView(ui.icon(R.drawable.ic_arrow_right, INK), ui.lp(22, 22));
        body.addView(power, ui.lp(FILL, 60));

        if (on) {
            TextView show = ui.button("Посмотреть на рабочем столе", CLEAR, LIME, () -> {
                a.scenario = Compact.LIVE;
                a.moveTaskToBack(true);
            });
            body.addView(show, ui.lp(FILL, 44));
        }
        ui.space(body, on ? 5 : 19);
        LinearLayout heading = ui.row();
        heading.addView(ui.line("Быстрый доступ", 20, WHITE, true), ui.weight(FIT));
        LinearLayout show = ui.row();
        show.addView(ui.line("Открыть", 13, MUTED, true));
        ui.space(show, 3);
        show.addView(ui.icon(R.drawable.ic_arrow_up_right, MUTED), ui.lp(15, 15));
        ui.click(show, CLEAR, 12, () -> a.openPanel(Panel.HOME));
        ui.pad(show, 6, 10, 0, 10);
        heading.addView(show);
        body.addView(heading);
        ui.space(body, 9);
        int[] ids = {Panel.TIMER, Panel.NOTES, Panel.APPS, Panel.FOCUS, Panel.USAGE, Panel.CALC};
        int[] colors = {0xffbbf579, 0xffffce8d, 0xff9ac9ff, 0xffc2acff, 0xffff9fa5, 0xff84e4d2};
        for (int i = 0; i < ids.length; i += 2) {
            LinearLayout line = ui.row();
            for (int j = i; j < i + 2; j++) {
                int id = ids[j];
                LinearLayout item = ui.row();
                ui.click(item, SURFACE, 18, () -> a.openPanel(id));
                ui.pad(item, 12, 10);
                ImageView tile = ui.icon(Panel.ICONS[id], colors[j]);
                tile.setBackground(ui.box(Look.alpha(colors[j], 27), 13));
                ui.pad(tile, 8, 8);
                item.addView(tile, ui.lp(36, 36));
                ui.space(item, 10);
                TextView label = ui.line(Panel.LABELS[id], 14, WHITE, true);
                label.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
                item.addView(label, ui.weight(38));
                if (j > i) ui.space(line, 10);
                line.addView(item, ui.weight(67));
            }
            body.addView(line);
            if (i < 4) ui.space(body, 10);
        }
        ui.space(body, 18);
        TextView tip = ui.text(on ? (p.has(Prefs.GESTURES)
                ? "Смахните остров вбок, чтобы сменить событие. Для перемещения удерживайте и тяните."
                : "Нажмите на остров, чтобы развернуть его. Перетащите к краю, чтобы спрятать.") :
                "Нажмите на остров вверху, чтобы попробовать его без разрешений.", 13, QUIET, false);
        tip.setGravity(Gravity.CENTER);
        ui.pad(tip, 10, 0);
        body.addView(tip);
    }

    void heading(String name) {
        ui.space(body, 20);
        TextView title = ui.line(name, 18, WHITE, true);
        body.addView(title);
        ui.space(body, 10);
    }

    LinearLayout group() {
        LinearLayout group = ui.col();
        group.setBackground(ui.box(SURFACE, 20));
        body.addView(group, ui.lp(FILL, FIT));
        return group;
    }

    private void help() {
        new AlertDialog.Builder(a).setTitle("Как пользоваться Island")
                .setMessage("1. Коснитесь острова на картинке, чтобы открыть панель. Значки внизу меняют пример.\n\n"
                        + "2. Включите остров и разрешите показ поверх других приложений. Выйдите на рабочий стол.\n\n"
                        + "3. Коснитесь острова, чтобы развернуть его. Листайте верхний ряд значков вбок. Нажмите рядом, чтобы свернуть.\n\n"
                        + "4. Свайп вбок меняет событие, вниз открывает панель. Чтобы спрятать остров у края, удерживайте и тяните. Касание полоски вернёт его.\n\n"
                        + "5. Для управления музыкой откройте «Настройки» → «Музыка». Организуйте быстрый доступ через плитку Island в шторке Android.")
                .setPositiveButton("Понятно", null).show();
    }
}
