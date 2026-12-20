package dev.sotkai.island;

import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import static dev.sotkai.island.Ui.*;
import static dev.sotkai.island.Timers.*;

final class TimePage {
    private final Panel panel;
    private final Ui ui;
    private final Look look;
    private final LinearLayout body;
    private final Timers timers;

    TimePage(Panel panel) {
        this.panel = panel;
        ui = panel.ui;
        look = panel.look;
        body = panel.body;
        timers = panel.s.timers;
    }

    void render(boolean focus) {
        boolean watch = !focus && panel.state.stopwatch;
        if (focus) {
            boolean allowed = Access.allowed(ui.c, Access.DND);
            boolean quiet = Access.focus(ui.c);
            LinearLayout header = ui.row();
            header.addView(ui.text("Не беспокоить", 20, look.ink, true), ui.weight(FIT));
            header.addView(ui.key(R.drawable.ic_moon, quiet ? "Выключить" : "Включить",
                    quiet ? look.onAccent : look.ink, quiet ? look.accent : look.card,
                    21, 46, () -> {
                        if (allowed) Access.toggleQuiet(ui.c);
                        else panel.host.action(Panel.PERMISSION, Access.DND);
                    }));
            body.addView(header);
            ui.space(body, 8);
            if (!allowed) {
                panel.require(Access.DND, "Разрешите Island переключать системный режим «Не беспокоить».",
                        "Настроить доступ");
                return;
            }
            panel.explanation(quiet ? "Включено. Исключения задаются в Android." : Access.quiet(ui.c)
                    ? "Сейчас действует другой режим Android. Луна включает фокус Island отдельно." :
                    "Нажмите на луну, чтобы приглушить уведомления. Таймер работает независимо.");
        } else {
            body.addView(ui.choices(new String[]{"Таймер", "Секундомер"}, watch ? 1 : 0, look.card,
                    look.accent, look.sub, look.onAccent, index -> {
                        panel.state.stopwatch = index == 1;
                        panel.page(Panel.TIMER);
                    }));
            ui.space(body, 12);
        }
        String key = watch ? WATCH : TIMER;
        TimerState state = timers.read(key);
        long defaultDuration = panel.p.data.getLong("lastTimer", 25 * 60_000L);
        FrameLayout frame = new FrameLayout(ui.c);
        int size = focus ? 138 : 164;
        Dial ring = new Dial(ui.c, look.accent, look.stroke, 6);
        frame.addView(ring, ui.at(size, size, Gravity.CENTER));
        LinearLayout inside = ui.col();
        inside.setGravity(Gravity.CENTER);
        TextView amount = ui.digits("", 32, look.ink, look.font);
        amount.setGravity(Gravity.CENTER);
        amount.setAutoSizeTextTypeUniformWithConfiguration(16, focus ? 30 : 35, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        inside.addView(amount, ui.lp(size - 24, 44));
        TextView caption = ui.line("", 12, look.sub, true);
        inside.addView(caption, ui.lp(FIT, FIT));
        frame.addView(inside, ui.at(FIT, FIT, Gravity.CENTER));
        body.addView(frame, ui.lp(FILL, size));
        if (state != null && state.running) panel.delay = watch && look.animate ? 100 : 500;
        panel.updates.add(() -> {
            TimerState.Now now = timers.now();
            long ms;
            if (watch) ms = state == null ? 0 : state.activeMillis(now);
            else ms = state == null ? defaultDuration : state.remaining(now);
            Ui.update(amount, TimeText.display(ms, !watch));
            ring.setProgress(watch ? (ms % 60_000) / 60_000f : state == null ? 1 :
                    (float) ms / Math.max(1, state.limit));
            if (watch) Ui.update(caption, String.format(Locale.ROOT, "%02d", ms / 10 % 100));
            else Ui.update(caption, state == null ? "До сигнала" : state.running ? "Осталось" : "Пауза");
        });
        ui.space(body, 14);

        if (state == null && !watch) {
            LinearLayout presets = ui.row();
            for (int minutes : new int[]{5, 25, 45}) {
                TextView keyView = panel.secondary(minutes + " мин", () -> start(minutes * 60_000L));
                ui.pad(keyView, 2, 8);
                presets.addView(keyView, ui.weight(FIT));
                ui.space(presets, 6);
            }
            presets.addView(ui.key(R.drawable.ic_plus, "Задать время", look.ink, look.card, 20, 46,
                    () -> panel.host.action(Panel.CUSTOM_TIME, 0)));
            body.addView(presets);
            ui.space(body, 9);
        }

        LinearLayout buttons = ui.row();
        if (state != null) {
            buttons.addView(panel.secondary("Сброс", () -> {
                timers.write(key, null);
                panel.host.refresh();
            }), ui.weight(FIT));
            ui.space(buttons, 8);
        }
        TextView toggle = panel.action(state == null ? "Старт" :
                state.running ? "Пауза" : "Дальше", () -> {
            if (state == null) {
                if (!watch) { start(defaultDuration); return; }
                timers.write(WATCH, TimerState.start(0, timers.now()));
            } else timers.toggle(key);
            panel.host.refresh();
        });
        buttons.addView(toggle, ui.weight(FIT));
        if (watch && state != null && state.running && timers.laps().size() < 50) {
            ui.space(buttons, 8);
            buttons.addView(panel.secondary("Круг", () -> {
                timers.lap();
                panel.host.refresh();
            }), ui.weight(FIT));
        }
        body.addView(buttons, ui.lp(FILL, FIT));
        if (watch) {
            List<String> laps = timers.laps();
            for (int i = 0; i < laps.size(); i++) {
                ui.space(body, 10);
                LinearLayout lap = ui.row();
                lap.addView(ui.line("Круг " + (laps.size() - i), 13, look.sub, true), ui.weight(FIT));
                lap.addView(ui.digits(laps.get(i), 14, look.ink, look.font));
                body.addView(lap);
            }
        } else if (!AlarmReceiver.exact(ui.c) || !Alerts.permitted(ui.c)) {
            boolean exact = AlarmReceiver.exact(ui.c);
            ui.space(body, 7);
            TextView warning = ui.text(exact ? "Разрешить системные уведомления о завершении" :
                    "Во сне сигнал может опоздать. Разрешить точные будильники", 12, look.sub, false);
            ui.click(warning, CLEAR, 8, () -> panel.host.action(Panel.PERMISSION,
                    exact ? Access.NOTIFY : Access.ALARMS));
            ui.pad(warning, 3, 5);
            body.addView(warning);
        }
    }

    private void start(long limit) {
        panel.p.data.edit().putLong("lastTimer", limit).apply();
        timers.write(TIMER, TimerState.start(limit, timers.now()));
        panel.host.collapse();
    }
}
