package dev.sotkai.island;

import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.sotkai.island.Ui.*;

final class ToolsPage {
    private final Ui ui;
    private final Panel panel;
    private final Look look;
    private final LinearLayout body;

    ToolsPage(Panel panel) {
        this.panel = panel;
        ui = panel.ui;
        look = panel.look;
        body = panel.body;
    }

    void usage() {
        panel.heading("Итоги дня");
        if (!Access.usage(ui.c)) {
            panel.require(Access.USAGE, "Чтобы показать время в приложениях с полуночи, Island нужен доступ к статистике использования. Расчёт выполняется на телефоне.",
                    "Открыть доступ");
            return;
        }
        TextView header = ui.line("Считаем время…", 14, look.sub, false);
        body.addView(header);
        Apps.today(ui.c, summary -> {
            if (!panel.view.isAttachedToWindow()) return;
            if (summary.top.isEmpty()) {
                header.setText("Сегодня пока нет данных");
                return;
            }
            header.setText(ui.c.getString(R.string.daily_total, TimeText.duration(summary.total)));
            long longest = Math.max(summary.top.get(0).millis, 1);
            for (Apps.Entry entry : summary.top) {
                ui.space(body, 14);
                LinearLayout line = ui.row();
                line.addView(appIcon(entry), ui.lp(32, 32));
                ui.space(line, 12);
                LinearLayout right = ui.col();
                LinearLayout title = ui.row();
                title.addView(ui.line(entry.name, 13, look.ink, true), ui.weight(FIT));
                title.addView(ui.line(TimeText.duration(entry.millis), 12, look.sub, false));
                right.addView(title);
                ui.space(right, 6);
                ProgressBar bar = new ProgressBar(ui.c, null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(1000);
                bar.setProgress((int) Math.max(4, 1000 * entry.millis / longest));
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(look.accent));
                bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(look.stroke));
                right.addView(bar, ui.lp(FILL, 7));
                line.addView(right, ui.weight(FIT));
                body.addView(line);
            }
            panel.host.resize();
        });
    }

    private ImageView appIcon(Apps.Entry entry) {
        ImageView image = ui.icon(R.drawable.ic_grid_2x2, look.sub);
        if (entry.icon != null) {
            image.clearColorFilter();
            image.setImageDrawable(entry.icon);
        }
        return image;
    }

    void apps() {
        panel.heading("Приложения");
        List<String> favourites = new ArrayList<>(panel.p.list(Prefs.FAVOURITES));
        if (favourites.isEmpty()) {
            panel.explanation("Добавьте любимые приложения, чтобы открывать их прямо с острова.");
        }
        LinearLayout grid = ui.col();
        body.addView(grid, ui.lp(FILL, FIT));
        body.addView(panel.action(favourites.isEmpty() ? "Выбрать приложения" : "Изменить список",
                () -> panel.host.action(Panel.PICK_APPS, 0)), ui.lp(FILL, FIT));
        if (favourites.isEmpty()) return;
        Apps.IO.execute(() -> {
            List<Apps.Entry> entries = new ArrayList<>();
            for (String pkg : favourites) entries.add(Apps.entry(panel.p.app, pkg, 0));
            entries.sort((x, y) -> x.name.compareToIgnoreCase(y.name));
            Apps.MAIN.post(() -> {
                if (!panel.view.isAttachedToWindow()) return;
                for (int i = 0; i < entries.size(); i += 3) {
                    LinearLayout row = ui.row();
                    for (int j = i; j < i + 3; j++) {
                        if (j > i) ui.space(row, 8);
                        if (j >= entries.size()) {
                            row.addView(new View(ui.c), ui.weight(1));
                            continue;
                        }
                        Apps.Entry entry = entries.get(j);
                        LinearLayout card = ui.col();
                        card.setGravity(Gravity.CENTER);
                        ui.click(card, look.card, 15, () -> {
                            if (Access.launch(ui.c, ui.c.getPackageManager()
                                    .getLaunchIntentForPackage(entry.pkg))) panel.host.collapse();
                            else Ui.toast(ui.c, "Приложение недоступно");
                        });
                        ui.pad(card, 5, 10);
                        card.addView(appIcon(entry), ui.lp(36, 36));
                        ui.space(card, 6);
                        card.addView(ui.line(entry.name, 12, look.ink, true), ui.lp(FIT, FIT));
                        row.addView(card, ui.weight(FIT));
                    }
                    grid.addView(row);
                    ui.space(grid, 8);
                }
                panel.host.resize();
            });
        });
    }

    void notes() {
        LinearLayout bar = ui.row();
        bar.addView(ui.line("Заметки", 22, look.ink, true), ui.weight(FIT));
        bar.addView(ui.key(R.drawable.ic_plus, "Добавить заметку", look.onAccent, look.accent,
                20, 44, () -> panel.host.action(Panel.EDIT_NOTE, 0)));
        body.addView(bar);
        ui.space(body, 12);
        List<Notes.Item> entries = new Notes(panel.p).all();
        if (entries.isEmpty()) {
            panel.explanation("Запишите идею или поставьте напоминание. Заметки останутся на этом телефоне.");
            body.addView(panel.action("Новая заметка", () -> panel.host.action(Panel.EDIT_NOTE, 0)));
        }
        DateTimeFormatter format = DateTimeFormatter.ofPattern("d MMM, HH:mm", new Locale("ru"));
        for (Notes.Item note : entries) {
            LinearLayout line = ui.row();
            ui.click(line, look.card, 15, () -> panel.host.action(Panel.EDIT_NOTE, note.id));
            ui.pad(line, 14, 12);
            LinearLayout text = ui.col();
            TextView memo = ui.text(note.body, 14, look.ink, false);
            memo.setMaxLines(4);
            memo.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.addView(memo);
            if (note.reminder > 0) {
                ui.space(text, 5);
                LinearLayout when = ui.row();
                when.addView(ui.icon(R.drawable.ic_bell, look.accent), ui.lp(14, 14));
                ui.space(when, 5);
                when.addView(ui.line(Instant.ofEpochMilli(note.reminder).atZone(ZoneId.systemDefault())
                        .format(format), 12, look.accent, true));
                text.addView(when);
            }
            line.addView(text, ui.weight(FIT));
            ui.space(line, 8);
            line.addView(ui.icon(R.drawable.ic_square_pen, look.sub), ui.lp(17, 17));
            body.addView(line);
            ui.space(body, 7);
        }
    }

    void style() {
        panel.heading("Оформление");
        panel.explanation("Выберите тему острова");
        for (int i = 0; i < Look.THEMES.length; i += 3) {
            LinearLayout row = ui.row();
            for (int j = i; j < i + 3; j++) {
                if (j != i) ui.space(row, 7);
                int id = j;
                Look.Theme choice = Look.THEMES[id];
                TextView tile = ui.button(choice.name, choice.base, choice.accent, () -> {
                    panel.p.useTheme(id);
                    panel.host.refresh();
                });
                ui.pad(tile, 3, 4);
                tile.setTextSize(12);
                tile.setBackground(ui.outline(choice.base, 14,
                        panel.p.number(Prefs.THEME, 0) == id ? look.accent : look.stroke));
                row.addView(tile, ui.weight(FIT));
            }
            body.addView(row);
            ui.space(body, 7);
        }
        ui.space(body, 7);
        body.addView(panel.action("Настроить стиль", () -> panel.host.action(Panel.DESIGN, 0)));
        ui.space(body, 7);
        body.addView(panel.secondary("Все настройки", () -> panel.host.action(Panel.SETTINGS, 0)));
    }

    void calculator() {
        panel.heading("Калькулятор");
        TextView result = ui.digits(panel.state.expression.isEmpty() ? "0" : panel.state.expression,
                29, look.ink, look.font);
        result.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        result.setEllipsize(android.text.TextUtils.TruncateAt.START);
        result.setAutoSizeTextTypeUniformWithConfiguration(13, 31, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        body.addView(result, ui.lp(FILL, 54));
        String[][] keys = {{"C", "⌫", "%", "÷"}, {"7", "8", "9", "×"}, {"4", "5", "6", "−"},
                {"1", "2", "3", "+"}, {"( )", "0", ",", "="}};
        for (String[] values : keys) {
            ui.space(body, 7);
            LinearLayout row = ui.row();
            for (int j = 0; j < values.length; j++) {
                String key = values[j];
                if (j != 0) ui.space(row, 7);
                TextView button = ui.button(key, key.equals("=") ? look.accent : look.card,
                        key.equals("=") ? look.onAccent : j == 3 ? look.accent : look.ink,
                        () -> enter(key, result));
                if ("⌫".equals(key)) button.setContentDescription("Удалить цифру");
                if ("C".equals(key)) button.setContentDescription("Очистить");
                button.setTextSize(17);
                row.addView(button, ui.weight(FIT));
            }
            body.addView(row);
        }
    }

    private void enter(String key, TextView display) {
        String value = panel.state.expression;
        if (key.equals("=")) {
            try {
                if (value.isEmpty()) return;
                value = Calculator.evaluate(value);
                panel.state.solved = true;
            } catch (IllegalArgumentException | ArithmeticException error) {
                Ui.toast(ui.c, "Проверьте выражение");
                return;
            }
        } else {
            if (panel.state.solved && "0123456789,".contains(key)) value = "";
            panel.state.solved = false;
            if (key.equals("C")) value = "";
            else if (key.equals("⌫")) value = value.substring(0, Math.max(0, value.length() - 1));
            else if (value.length() < 100) {
                if (key.equals("( )")) key = value.isEmpty() || "+−×÷(".indexOf(value.charAt(value.length()-1)) >= 0
                        ? "(" : ")";
                value += key;
            }
        }
        panel.state.expression = value;
        display.setText(value.isEmpty() ? "0" : value);
    }
}
