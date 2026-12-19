package dev.sotkai.island;

import android.media.session.PlaybackState;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static dev.sotkai.island.Ui.*;

final class HomePage {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", new Locale("ru"));
    private final Panel panel;
    private final Ui ui;
    private final Look look;
    private final Signals s;
    private final LinearLayout body;

    HomePage(Panel panel) {
        this.panel = panel;
        ui = panel.ui;
        look = panel.look;
        s = panel.s;
        body = panel.body;
    }

    void render() {
        java.util.Set<Integer> visible = Widgets.visible(panel.p);
        int previous = -1;
        for (int widget : Widgets.order(panel.p)) {
            if (!visible.contains(widget)) continue;
            if (previous >= 0) ui.space(body, previous == Widgets.TIME ? 16 : 12);
            switch (widget) {
                case Widgets.TIME -> header();
                case Widgets.APP -> currentApp();
                case Widgets.PLAYER -> {
                    if (s.player.present() && panel.p.has(Prefs.MUSIC)) media(s.player);
                    else empty();
                }
                case Widgets.QUICK -> actions();
                default -> { }
            }
            previous = widget;
        }
    }

    private void header() {
        String greeting = panel.p.value(Prefs.HINT);
        if (!greeting.trim().isEmpty()) {
            body.addView(ui.line(greeting, 13, look.sub, true));
            ui.space(body, 2);
        }

        LinearLayout header = ui.row();
        LinearLayout date = ui.col();
        TextView clock = ui.digits("", 43, look.ink, look.font);
        clock.setAutoSizeTextTypeUniformWithConfiguration(26, 44, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        date.addView(clock, ui.lp(FILL, 55));
        TextView day = ui.line("", 13, look.sub, false);
        date.addView(day);
        header.addView(date, ui.weight(FIT));
        panel.updates.add(() -> {
            Ui.update(clock, LocalTime.now().format(Compact.TIME));
            Ui.update(day, LocalDate.now().format(DAY));
        });

        LinearLayout right = ui.col();
        right.setGravity(Gravity.END);
        boolean weather = Weather.fresh(panel.p);
        LinearLayout status = ui.row();
        if (weather) {
            status.addView(ui.icon(Weather.icon(panel.p.number(Weather.CODE, 0)), look.accent), ui.lp(24, 24));
            ui.space(status, 6);
            status.addView(ui.digits(Weather.reading(panel.p), 24, look.ink, look.font));
        } else {
            status.addView(ui.icon(s.plugged ? R.drawable.ic_battery_charging : R.drawable.ic_battery_full,
                    look.accent), ui.lp(25, 25));
            ui.space(status, 5);
            status.addView(ui.digits(s.charge >= 0 ? s.charge + "%" : "—", 22, look.ink, look.font));
        }
        right.addView(status, ui.lp(FIT, FIT));
        ui.space(right, 3);
        String label = weather ? panel.p.value(Weather.LABEL) + (s.charge < 0 ? "" : " · " + s.charge + "%")
                : s.plugged ? "Заряжается" : "Батарея";
        TextView subtitle = ui.line(label, 12, look.sub, false);
        subtitle.setMaxWidth(ui.dp(120));
        right.addView(subtitle, ui.lp(FIT, FIT));
        right.setContentDescription(label + ". Настроить погоду");
        ui.tap(right, () -> panel.host.action(Panel.WEATHER, 0));
        header.addView(right, ui.lp(weather ? 118 : 103, FIT));
        body.addView(header, ui.lp(FILL, FIT));
    }

    private void currentApp() {
        if (!Access.usage(ui.c)) {
            body.addView(panel.secondary("Подключить статистику",
                    () -> panel.host.action(Panel.PERMISSION, Access.USAGE)), ui.lp(FILL, FIT));
            return;
        }
        LinearLayout row = ui.row();
        ui.click(row, look.card, 16, () -> panel.page(Panel.USAGE));
        ui.pad(row, 12, 11);
        ImageView icon = ui.icon(R.drawable.ic_grid_2x2, look.accent);
        row.addView(icon, ui.lp(32, 32));
        ui.space(row, 10);
        TextView title = ui.line("Текущее приложение", 14, look.ink, true);
        row.addView(title, ui.weight(FIT));
        ui.space(row, 8);
        TextView time = ui.line("…", 13, look.sub, false);
        row.addView(time);
        body.addView(row, ui.lp(FILL, FIT));
        Apps.today(ui.c, summary -> {
            if (!row.isAttachedToWindow()) return;
            Apps.Entry current = summary.foreground;
            if (current != null) {
                title.setText(current.name);
                if (current.icon != null) {
                    icon.clearColorFilter();
                    icon.setImageDrawable(current.icon);
                }
            }
            time.setText(current == null ? "—" : TimeText.duration(current.millis));
        });
    }

    private void actions() {
        LinearLayout quick = ui.row();
        TimerState t = s.timers.read(Timers.TIMER);
        TextView start = panel.secondary("Таймер", () -> {
            panel.state.stopwatch = false;
            panel.page(Panel.TIMER);
        });
        if (t != null) {
            panel.updates.add(() -> Ui.update(start, TimeText.display(t.remaining(s.timers.now()), true)));
            panel.delay = 1000;
        }
        quick.addView(start, ui.weight(FIT));
        ui.space(quick, 8);
        quick.addView(panel.secondary("Заметка", () -> panel.host.action(Panel.EDIT_NOTE, 0)), ui.weight(FIT));
        ui.space(quick, 8);
        boolean quiet = Access.focus(ui.c);
        quick.addView(ui.key(R.drawable.ic_moon, quiet ? "Выключить режим фокуса" : "Не беспокоить",
                quiet ? look.onAccent : look.ink, quiet ? look.accent : look.card, 22, 48, () -> {
                    if (Access.allowed(ui.c, Access.DND)) Access.toggleQuiet(ui.c);
                    else panel.page(Panel.FOCUS);
                }));
        body.addView(quick);
    }

    private void empty() {
        boolean access = Access.listener(ui.c) && panel.p.has(Prefs.MUSIC);
        LinearLayout box = ui.row();
        ui.click(box, look.card, 18, () -> {
            if (access) {
                android.content.Intent intent = android.content.Intent.makeMainSelectorActivity(
                        android.content.Intent.ACTION_MAIN, android.content.Intent.CATEGORY_APP_MUSIC);
                if (!Access.launch(ui.c, intent)) panel.page(Panel.APPS);
            } else {
                panel.p.set(Prefs.MUSIC, true);
                panel.host.action(Panel.PERMISSION, Access.MEDIA);
            }
        });
        ui.pad(box, 13, 15);
        ImageView symbol = ui.icon(R.drawable.ic_music_2, look.accent);
        symbol.setBackground(ui.box(look.stroke, 14));
        ui.pad(symbol, 12, 12);
        box.addView(symbol, ui.lp(48, 48));
        ui.space(box, 12);
        LinearLayout copy = ui.col();
        copy.addView(ui.line(access ? "Музыка" : "Подключить плеер", 15, look.ink, true));
        ui.space(copy, 3);
        copy.addView(ui.text(access ? "Включите трек в своём плеере" :
                "Управляйте музыкой на острове", 12, look.sub, false));
        box.addView(copy, ui.weight(FIT));
        box.addView(ui.icon(R.drawable.ic_chevron_right, look.sub), ui.lp(18, 18));
        body.addView(box);
    }

    private void media(Player player) {
        LinearLayout card = ui.col();
        card.setBackground(ui.box(look.card, 20));
        ui.pad(card, 12, 12, 12, 6);
        LinearLayout song = ui.row();
        song.addView(Compact.cover(ui, look, player.art, false, 54), ui.lp(54, 54));
        ui.space(song, 12);
        LinearLayout description = ui.col();
        description.addView(ui.line(player.title, 15, look.ink, true));
        ui.space(description, 3);
        description.addView(ui.line(player.artist, 12, look.sub, false));
        song.addView(description, ui.weight(FIT));
        ui.space(song, 10);
        song.addView(new AlbumWave(ui.c, look, player.art, player.playing, s.prefs.has(Prefs.ART_TINT)), ui.lp(20, 22));
        ui.tap(song, () -> { panel.host.collapse(); player.open(); });
        card.addView(song);
        if (player.duration > 0) {
            LinearLayout timeline = ui.row();
            TextView elapsed = ui.line("", 11, look.sub, false);
            elapsed.setFontFeatureSettings("tnum");
            elapsed.setMinWidth(ui.dp(34));
            TextView total = ui.line(TimeText.display(player.duration, false), 11, look.sub, false);
            SeekBar seek = panel.slider("Перемотка", 1000, 0, value -> player.seek(player.duration * value / 1000));
            if (!player.supports(PlaybackState.ACTION_SEEK_TO)) {
                seek.setEnabled(false);
                seek.setThumb(null);
            }
            timeline.addView(elapsed);
            timeline.addView(seek, ui.weight(38));
            timeline.addView(total);
            card.addView(timeline);
            panel.updates.add(() -> {
                if (panel.interacting) return;
                long position = player.position();
                Ui.update(elapsed, TimeText.display(position, false));
                seek.setProgress((int) (position * 1000 / Math.max(1, player.duration)));
            });
            panel.delay = 1000;
        } else ui.space(card, 10);

        LinearLayout controls = ui.row();
        controls.setGravity(Gravity.CENTER);
        SeekBar volume = panel.slider("Громкость", 100, 0, player::volume);
        volume.setVisibility(panel.state.volumeVisible ? View.VISIBLE : View.GONE);
        int[] lastVolume = {-1};
        Runnable updateVolume = () -> {
            if (!panel.state.volumeVisible || panel.interacting || lastVolume[0] == player.volumeRevision) return;
            lastVolume[0] = player.volumeRevision;
            volume.setProgress(player.volume());
        };
        panel.updates.add(updateVolume);
        ImageView volumeKey = ui.key(R.drawable.ic_volume_2, "Громкость", look.sub, CLEAR, 20, 44, () -> {
            panel.state.volumeVisible = !panel.state.volumeVisible;
            volume.setVisibility(panel.state.volumeVisible ? View.VISIBLE : View.GONE);
            lastVolume[0] = -1;
            updateVolume.run();
            panel.host.resize();
        });
        controls.addView(volumeKey);
        controls.addView(new View(ui.c), ui.weight(1));
        controls.addView(transport(R.drawable.ic_skip_back, "Предыдущий трек", player::previous,
                player.supports(PlaybackState.ACTION_SKIP_TO_PREVIOUS)));
        ui.space(controls, 6);
        controls.addView(ui.key(player.playing ? R.drawable.ic_pause : R.drawable.ic_play,
                player.playing ? "Пауза" : "Воспроизвести", look.onAccent, look.accent, 20, 46, player::toggle));
        ui.space(controls, 6);
        controls.addView(transport(R.drawable.ic_skip_forward, "Следующий трек", player::next,
                player.supports(PlaybackState.ACTION_SKIP_TO_NEXT)));
        controls.addView(new View(ui.c), ui.weight(1));
        controls.addView(ui.key(R.drawable.ic_arrow_up_right, "Открыть плеер", look.sub, CLEAR, 20, 44,
                () -> { panel.host.collapse(); player.open(); }));
        card.addView(controls);
        card.addView(volume, ui.lp(FILL, 40));
        body.addView(card);
    }

    private View transport(int icon, String name, Runnable action, boolean available) {
        View v = ui.key(icon, name, look.ink, CLEAR, 20, 42, action);
        v.setEnabled(available);
        v.setAlpha(available ? 1f : .35f);
        return v;
    }
}
