package dev.sotkai.island;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import static dev.sotkai.island.Prefs.*;
import static dev.sotkai.island.Ui.*;

final class StylePage extends Options {
    StylePage(Dashboard dashboard) { super(dashboard); }

    void render() {
        page.heading("Темы");
        palette();
        page.heading("Фон и акцент");
        Look look = new Look(p);
        LinearLayout colors = page.group();
        ui.pad(colors, 12, 13);
        LinearLayout swatches = ui.row();
        for (int i = 0; i < Look.SWATCHES.length; i++) {
            int color = Look.SWATCHES[i];
            FrameLayout cell = new FrameLayout(a);
            View dot = new View(a);
            dot.setBackground(ui.outline(color, 30, color == look.accent ? WHITE : 0x33ffffff));
            cell.addView(dot, ui.at(24, 24, Gravity.CENTER));
            if (color == look.accent) cell.addView(ui.icon(R.drawable.ic_check, look.onAccent),
                    ui.at(15, 15, Gravity.CENTER));
            cell.setContentDescription("Цвет акцента " + String.format(java.util.Locale.ROOT, "#%06X", color & 0xffffff));
            ui.tap(cell, () -> {
                p.set(ACCENT, color);
                a.rebuild();
            });
            swatches.addView(cell, ui.weight(39));
        }
        colors.addView(swatches);
        ui.space(colors, 9);
        LinearLayout buttons = ui.row();
        buttons.addView(ui.button("Акцент", RAISED, WHITE, () -> a.editors.color(ACCENT, look.accent)), ui.weight(FIT));
        ui.space(buttons, 7);
        buttons.addView(ui.button("Фон", RAISED, WHITE, () -> a.editors.color(BASE, look.base)), ui.weight(FIT));
        ui.space(buttons, 7);
        buttons.addView(ui.button("Фото", RAISED, p.has(PHOTO) ? LIME : WHITE, a::pickPhoto), ui.weight(FIT));
        colors.addView(buttons);
        if (p.has(PHOTO)) {
            ui.space(colors, 5);
            colors.addView(ui.button("Убрать фото", CLEAR, RED, () -> {
                Shell.forgetPhoto(p);
                a.rebuild();
            }));
        }
        segment(body, "Эффект", new String[]{"Нет", "Волна", "Трава", "Снег"},
                p.number(VISUAL, 0), i -> set(VISUAL, i));
        page.heading("Форма");
        LinearLayout shape = page.group();
        slider(shape, "Размер острова", SCALE, 80, 135, 100, "%");
        slider(shape, "Скругление", RADIUS, 4, 40, 26, " dp");
        slider(shape, "Непрозрачность", OPACITY, 68, 100, 100, "%");
        toggle(shape, 0, "Контур", null, BORDER);
        toggle(shape, 0, "Тень", null, SHADOW);
        segment(body, "Шрифт часов", new String[]{"Manrope", "Roboto", "Моно", "Serif"},
                p.number(FONT, 0), i -> set(FONT, i));
        segment(body, "Раскрытие острова", new String[]{"Плавно", "Пружина", "Желе", "Выкл."},
                look.motion, i -> set(MOTION, i));
        if (look.motion != 3) {
            segment(body, "Скорость", new String[]{"Быстро", "Обычно", "Медленно"},
                    p.number(SPEED, 1), i -> set(SPEED, i));
        }
        if (p.has(ECONOMY)) caption("В режиме экономии энергии анимация отключена.");
        page.heading("Содержимое");
        LinearLayout group = page.group();
        link(group, R.drawable.ic_message_circle, "Приветствие", p.value(HINT).isEmpty() ?
                "Строка над часами" : p.value(HINT), a.editors::greeting);
        link(group, R.drawable.ic_arrow_down_up, "Порядок вкладок", null, a.editors::order);
        link(group, R.drawable.ic_house, "Блоки главной панели", "Выбор и порядок виджетов", a.editors::widgets);
        toggle(group, R.drawable.ic_clock, "Время рядом с треком", "Также во время отсчёта", SHOW_CLOCK);
        toggle(group, R.drawable.ic_battery, "Заряд рядом с часами", null, SHOW_BATTERY);
        toggle(group, R.drawable.ic_audio_lines, "Прогресс трека", null, PROGRESS);
        toggle(group, R.drawable.ic_music_2, "Волна в цвет обложки", "Декоративная анимация без микрофона", ART_TINT);
    }

    private void set(String key, int value) {
        p.set(key, value);
        a.rebuild();
    }

    private void palette() {
        for (int i = 0; i < Look.THEMES.length; i += 3) {
            LinearLayout row = ui.row();
            for (int j = i; j < i + 3; j++) {
                int id = j;
                Look.Theme theme = Look.THEMES[id];
                if (j != i) ui.space(row, 8);
                boolean chosen = p.number(THEME, 0) == j && !p.has(PHOTO)
                        && !p.data.contains(ACCENT) && !p.data.contains(BASE);
                LinearLayout swatch = ui.row();
                swatch.setGravity(Gravity.CENTER);
                swatch.setBackground(ui.outline(theme.base, 15, chosen ? LIME : LINE));
                swatch.setSelected(chosen);
                ui.tap(swatch, () -> {
                    if (p.has(PHOTO)) Shell.forgetPhoto(p);
                    p.useTheme(id);
                    a.rebuild();
                });
                if (chosen) {
                    swatch.addView(ui.icon(R.drawable.ic_check, LIME), ui.lp(13, 13));
                    ui.space(swatch, 4);
                }
                TextView label = ui.line(theme.name, 13, theme.accent, true);
                swatch.addView(label);
                row.addView(swatch, ui.weight(47));
            }
            body.addView(row);
            if (i != Look.THEMES.length - 3) ui.space(body, 8);
        }
    }

    private void slider(LinearLayout group, String name, String key, int min, int max, int fallback, String suffix) {
        LinearLayout box = ui.col();
        ui.pad(box, 14, 14, 14, 0);
        LinearLayout label = ui.row();
        label.addView(ui.line(name, 14, WHITE, true), ui.weight(FIT));
        int initial = p.number(key, fallback);
        TextView value = ui.line(initial + suffix, 13, LIME, true);
        label.addView(value);
        box.addView(label);
        SeekBar control = new SeekBar(a);
        control.setContentDescription(name);
        control.setMax(max - min);
        control.setProgress(initial - min);
        control.setProgressTintList(ColorStateList.valueOf(LIME));
        control.setThumbTintList(ColorStateList.valueOf(LIME));
        control.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));
        control.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) {}
            @Override public void onProgressChanged(SeekBar view, int progress, boolean user) {
                if (user) {
                    value.setText(a.getString(R.string.slider_amount, min + progress, suffix));
                    p.set(key, min + progress);
                    page.updatePreview(false);
                }
            }
        });
        box.addView(control, ui.lp(FILL, 39));
        group.addView(box);
    }
}
