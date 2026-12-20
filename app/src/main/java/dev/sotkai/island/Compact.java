package dev.sotkai.island;

import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static dev.sotkai.island.Ui.*;

final class Compact {
    static final int LIVE = -1, CLOCK = 0, MUSIC = 1, TIMER = 2, MESSAGE = 3;
    static final int ROUTE = LiveActivities.ROUTE, DOWNLOAD = LiveActivities.DOWNLOAD;
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private final Ui ui;
    private final Signals s;
    private final Prefs p;
    private final Look look;
    final Shell view;
    private final int mode;
    private final boolean preview;
    private final int height;
    private final TimerState timer;
    private final NavigationHint route;
    private final boolean stopwatch;
    private final int controlsVersion, charge, download;
    private int playerVersion;
    private TrackCover artwork;
    private AlbumWave wave;
    private TextView track;
    private final boolean plugged, camera;
    private TextView clock, amount;
    private Dial ring;

    Compact(Ui ui, Signals signals, Look style, int scenario, Signals.Alert alert, int maxWidth) {
        this(ui, signals, style, scenario, alert, maxWidth, null);
    }

    Compact(Ui ui, Signals signals, Look style, int scenario, Signals.Alert alert, int maxWidth,
            LensGeometry lens) {
        this(ui, signals, style, scenario, alert, maxWidth, lens, LIVE);
    }

    Compact(Ui ui, Signals signals, Look style, int scenario, Signals.Alert alert, int maxWidth,
            LensGeometry lens, int activity) {
        this.ui = ui;
        s = signals;
        p = s.prefs;
        camera = lens != null && lens.active;
        playerVersion = s.player.revision;
        controlsVersion = s.controlsVersion;
        charge = s.charge;
        plugged = s.plugged;
        download = s.downloads.percent();
        look = style;
        view = new Shell(ui.c, look, true);
        preview = scenario != LIVE;
        TimerState countdown = s.timers.read(Timers.TIMER);
        TimerState watch = s.timers.read(Timers.WATCH);
        stopwatch = !preview && countdown == null && watch != null && watch.running;
        timer = preview ? null : stopwatch ? watch : countdown;
        route = p.has(Prefs.ROUTE) ? s.route.hint : null;
        if (alert != null) mode = MESSAGE;
        else if (preview) mode = scenario;
        else if (activity == ROUTE && route != null) mode = ROUTE;
        else if (activity == DOWNLOAD && s.downloads.percent() >= 0) mode = DOWNLOAD;
        else if (activity == CLOCK) mode = CLOCK;
        else if (activity == MUSIC && s.player.present()) mode = MUSIC;
        else mode = automaticMode(activity == LIVE && route != null, timer != null);

        height = Math.round((mode == MESSAGE ? 66 : 42) * look.scale);
        if (lens != null && lens.active && mode != MESSAGE) lensContent(lens, maxWidth);
        else ordinaryContent(alert, maxWidth);
        view.setContentDescription(switch (mode) {
            case TIMER -> "Открыть " + (stopwatch ? "секундомер" : "таймер");
            case MUSIC -> "Открыть плеер";
            case ROUTE -> ManeuverView.label(route.turn) + " · " + route.distance;
            case DOWNLOAD -> "Загрузка " + s.downloads.percent() + "%";
            case MESSAGE -> alert == null ? "Пример сообщения" : alert.title + ", " + alert.body;
            default -> "Открыть остров";
        });
        tick();
    }

    private void ordinaryContent(Signals.Alert alert, int maxWidth) {
        LinearLayout row = ui.row();
        row.setGravity(Gravity.CENTER);
        int side = Math.round(15 * look.scale);
        int left = switch (mode) {
            case MUSIC -> Math.round(6 * look.scale);
            case MESSAGE -> 12;
            default -> side;
        };
        ui.pad(row, left, 0, side, 0);
        int width = FIT;
        switch (mode) {
            case ROUTE -> {
                row.addView(new ManeuverView(ui.c, route.turn, look.accent), ui.lp(24, 24));
                ui.space(row, 7);
                row.addView(ui.line(route.distance, 15 * look.scale, look.ink, true));
                if (p.has(Prefs.SHOW_CLOCK)) {
                    divider(row);
                    addClock(row, 13);
                }
            }
            case MUSIC -> {
                boolean demo = preview && !s.player.present();
                int artSize = Math.round(30 * look.scale);
                row.addView(cover(demo, artSize), ui.lp(artSize, artSize));
                ui.space(row, 9);
                String title = demo ? "Ночной город" : s.player.title;
                track = ui.line(title, 13 * look.scale, look.ink, true);
                track.setMaxWidth(ui.dp(Math.round(127 * look.scale)));
                row.addView(track, ui.weight(FIT));
                ui.space(row, 10);
                row.addView(wave,
                        ui.lp(Math.round(19 * look.scale), Math.round(20 * look.scale)));
                if (p.has(Prefs.SHOW_CLOCK) && maxWidth >= ui.dp(182)) {
                    divider(row);
                    addClock(row, 13);
                }
                width = Math.min(maxWidth, ui.dp(Math.round(259 * look.scale)));
            }
            case TIMER -> {
                int size = Math.round(21 * look.scale);
                ring = new Dial(ui.c, look.accent, look.stroke, 2.5f);
                if (timer != null && !timer.running) {
                    row.addView(ui.icon(R.drawable.ic_pause, look.accent), ui.lp(15, 15));
                } else row.addView(ring, ui.lp(size, size));
                ui.space(row, 9);
                amount = ui.digits("", 15 * look.scale, look.accent, look.font);
                row.addView(amount);
                if (p.has(Prefs.SHOW_CLOCK)) {
                    divider(row);
                    addClock(row, 13);
                }
            }
            case MESSAGE -> {
                Drawable photo = alert == null ? null : alert.picture;
                ImageView icon;
                if (photo == null) {
                    icon = ui.icon(alert == null ? R.drawable.ic_message_circle : alert.icon, look.onAccent);
                    icon.setBackground(ui.box(look.accent, 24));
                    ui.pad(icon, 8, 8);
                } else {
                    icon = new ImageView(ui.c);
                    icon.setImageDrawable(photo);
                    icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    icon.setBackground(ui.box(look.card, 24));
                    icon.setClipToOutline(true);
                }
                row.addView(icon, ui.lp(36, 36));
                ui.space(row, 11);
                LinearLayout lines = ui.col();
                lines.addView(ui.line(alert == null ? "Новое сообщение" : alert.title, 14, look.ink, true));
                ui.space(lines, 2);
                lines.addView(ui.line(alert == null ? "Увидимся вечером?" : alert.body, 12.5f, look.sub, false));
                row.addView(lines, ui.weight(FIT));
                width = Math.min(maxWidth, ui.dp(Math.round(303 * look.scale)));
            }
            default -> {
                int percent = s.downloads.percent();
                if (mode == DOWNLOAD && percent >= 0 && p.has(Prefs.DOWNLOADS)) {
                    Dial d = new Dial(ui.c, look.accent, look.stroke, 2);
                    d.setProgress(percent / 100f);
                    row.addView(d, ui.lp(16, 16));
                    ui.space(row, 7);
                    row.addView(ui.line(percent + "%", 12, look.accent, true));
                    divider(row);
                } else if (Access.quiet(ui.c)) {
                    row.addView(ui.icon(R.drawable.ic_moon, look.accent), ui.lp(15, 15));
                    ui.space(row, 7);
                }
                addClock(row, 16);
                if (p.has(Prefs.SHOW_BATTERY) && s.charge >= 0) {
                    divider(row);
                    row.addView(ui.icon(s.plugged ? R.drawable.ic_battery_charging :
                                    R.drawable.ic_battery_full, s.charge <= 20 && !s.plugged ? RED : look.accent),
                            ui.lp(Math.round(20 * look.scale), Math.round(20 * look.scale)));
                    ui.space(row, 4);
                    row.addView(ui.line(s.charge + "%", 12.5f * look.scale, look.ink, true));
                }
            }
        }
        view.addView(row, new FrameLayout.LayoutParams(width, ui.dp(height), Gravity.CENTER));
        view.setMinimumWidth(Math.min(maxWidth, ui.dp(Math.round(100 * look.scale))));
    }

    /** Fixed, equal wings ensure changing digits and long titles never enter the lens gap. */
    private void lensContent(LensGeometry lens, int maxWidth) {
        LinearLayout row = ui.row();
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout left = ui.row(), right = ui.row();
        left.setGravity(Gravity.CENTER);
        right.setGravity(Gravity.CENTER);
        float scale = look.scale;
        int requested = Math.round((mode == MUSIC ? 84 : mode == TIMER ? 82 : 68) * scale);
        int wing = Math.min(ui.dp(Math.max(56, requested)), (maxWidth - lens.gapPx) / 2);
        int width = lens.centeredPillWidth(wing);
        wing = (width - lens.gapPx) / 2;
        row.addView(left, new LinearLayout.LayoutParams(wing, FILL));
        row.addView(new View(ui.c), new LinearLayout.LayoutParams(lens.gapPx, FILL));
        row.addView(right, new LinearLayout.LayoutParams(wing, FILL));
        ui.pad(left, 7, 0, 1, 0);
        ui.pad(right, 1, 0, 7, 0);
        switch (mode) {
            case ROUTE -> {
                left.addView(new ManeuverView(ui.c, route.turn, look.accent), ui.lp(24, 24));
                right.addView(ui.line(route.distance, 14 * scale, look.ink, true));
            }
            case MUSIC -> {
                boolean demo = preview && !s.player.present();
                int art = Math.round(24 * scale);
                left.addView(cover(demo, art), ui.lp(art, art));
                ui.space(left, 7);
                left.addView(wave,
                        ui.lp(Math.round(17 * scale), Math.round(17 * scale)));
                if (p.has(Prefs.SHOW_CLOCK)) addClock(right, 14);
                else {
                    track = ui.line(demo ? "Ночной город" : s.player.title, 12 * scale, look.ink, true);
                    right.addView(track);
                }
            }
            case TIMER -> {
                ring = new Dial(ui.c, look.accent, look.stroke, 2f);
                int size = Math.round(19 * scale);
                View indicator = timer != null && !timer.running
                        ? ui.icon(R.drawable.ic_pause, look.accent) : ring;
                left.addView(indicator, ui.lp(size, size));
                if (p.has(Prefs.SHOW_CLOCK)) {
                    ui.space(left, 6);
                    addClock(left, 12);
                }
                amount = ui.digits("", 14 * scale, look.accent, look.font);
                right.addView(amount);
            }
            default -> {
                addClock(left, 15);
                int percent = s.downloads.percent();
                if (mode == DOWNLOAD && percent >= 0 && p.has(Prefs.DOWNLOADS)) {
                    Dial progress = new Dial(ui.c, look.accent, look.stroke, 1.6f);
                    progress.setProgress(percent / 100f);
                    right.addView(progress, ui.lp(14, 14));
                    ui.space(right, 4);
                    right.addView(ui.line(percent + "%", 11 * scale, look.ink, true));
                } else if (p.has(Prefs.SHOW_BATTERY) && s.charge >= 0) {
                    int bat = Math.round(18 * scale);
                    right.addView(ui.icon(s.plugged ? R.drawable.ic_battery_charging :
                            R.drawable.ic_battery_full, s.charge <= 20 && !s.plugged ? RED : look.accent),
                            ui.lp(bat, bat));
                    ui.space(right, 4);
                    right.addView(ui.line(s.charge + "%", 11 * scale, look.ink, true));
                } else {
                    right.addView(ui.icon(Access.quiet(ui.c) ? R.drawable.ic_moon : R.drawable.ic_island,
                            look.accent), ui.lp(22, 18));
                }
            }
        }
        for (LinearLayout side : new LinearLayout[]{left, right}) {
            for (int i = 0; i < side.getChildCount(); i++) {
                if (side.getChildAt(i) instanceof TextView text) {
                    text.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1, ui.dp(8)),
                            Math.max(ui.dp(8) + 1, Math.round(text.getTextSize())), 1,
                            android.util.TypedValue.COMPLEX_UNIT_PX);
                    text.setSingleLine(true);
                    text.setHorizontallyScrolling(false);
                    text.setGravity(Gravity.CENTER);
                    text.setLayoutParams(ui.weight(FILL));
                }
            }
        }
        view.protectLens(lens.gapPx);
        view.addView(row, new FrameLayout.LayoutParams(width, lens.pillHeight, Gravity.CENTER));
    }

    private View cover(boolean demo, int size) {
        wave = new AlbumWave(ui.c, look, demo ? null : s.player.art,
                demo || s.player.playing, p.has(Prefs.ART_TINT));
        if (!demo) {
            artwork = new TrackCover(ui, look, size, s.player.art);
            return artwork;
        }
        View sample = new Vista(ui.c, true);
        sample.setBackground(ui.box(look.stroke, size * .28f));
        sample.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        sample.setClipToOutline(true);
        return sample;
    }

    private int automaticMode(boolean navigating, boolean timing) {
        if (navigating) return ROUTE;
        if (timing) return TIMER;
        if (s.player.present() && p.has(Prefs.MUSIC)) return MUSIC;
        if (s.downloads.percent() >= 0 && p.has(Prefs.DOWNLOADS)) return DOWNLOAD;
        return CLOCK;
    }

    boolean canTickPreview() {
        if (preview) {
            if (mode == MUSIC) return (artwork != null) == s.player.present();
            return mode != CLOCK || matchesMode(CLOCK);
        }
        if (mode == TIMER) return false; // A timer preference may have replaced the snapshot.
        TimerState watch = s.timers.read(Timers.WATCH);
        boolean timing = s.timers.read(Timers.TIMER) != null || (watch != null && watch.running);
        return matchesMode(automaticMode(p.has(Prefs.ROUTE) && s.route.hint != null, timing));
    }

    boolean matches(int next, LensGeometry lens) {
        return camera == (lens != null && lens.active) && matchesMode(next);
    }

    private boolean matchesMode(int next) {
        if (mode != next) return false;
        return switch (mode) {
            case MUSIC -> s.player.present();
            case ROUTE -> route != null && s.route.hint != null && route.turn == s.route.hint.turn
                    && route.distance.equals(s.route.hint.distance);
            case DOWNLOAD -> download == s.downloads.percent() && charge == s.charge && plugged == s.plugged;
            case CLOCK -> charge == s.charge && plugged == s.plugged && controlsVersion == s.controlsVersion;
            // The service invalidates timer snapshots on every timer preference change.
            case TIMER -> true;
            default -> false;
        };
    }

    int tab() { return mode == TIMER ? Panel.TIMER : Panel.HOME; }
    int mode() { return mode; }
    boolean stopwatch() { return stopwatch; }

    private void addClock(LinearLayout row, float size) {
        clock = ui.digits("", size * look.scale, look.accent, look.font);
        row.addView(clock, ui.lp(FIT, FIT));
    }

    private void divider(LinearLayout row) {
        int space = Math.round(10 * look.scale);
        ui.space(row, space);
        View line = new View(ui.c);
        line.setBackgroundColor(look.stroke);
        row.addView(line, ui.lp(1, 15));
        ui.space(row, space);
    }

    void tick() {
        if (clock != null) Ui.update(clock, LocalTime.now().format(TIME));
        if (mode == TIMER) {
            TimerState.Now now = s.timers.now();
            long value = timer == null ? 1499000 : stopwatch ? timer.activeMillis(now) : timer.remaining(now);
            Ui.update(amount, TimeText.display(value, !stopwatch));
            ring.setProgress(stopwatch ? value % 60000 / 60000f :
                    timer == null ? .76f : (float) value / Math.max(timer.limit, 1));
        }
        if (mode == MUSIC && artwork != null && playerVersion != s.player.revision) {
            playerVersion = s.player.revision;
            artwork.bind(s.player.art);
            wave.bind(s.player.art, s.player.playing);
            if (track != null) Ui.update(track, s.player.title);
        }
        if (mode == MUSIC && p.has(Prefs.PROGRESS)) {
            Player player = s.player;
            view.progress(player.duration > 0 ? (float) player.position() / player.duration : preview ? .43f : -1);
        }
    }

    long delay() {
        return mode == TIMER || (mode == MUSIC && s.player.playing && p.has(Prefs.PROGRESS))
                ? 1000 : 60_000 - System.currentTimeMillis() % 60_000;
    }
}
