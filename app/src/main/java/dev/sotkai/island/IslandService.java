package dev.sotkai.island;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import static dev.sotkai.island.Prefs.*;

public final class IslandService extends Service implements Signals.Observer, Panel.Host, OverlayWindow.Events {
    static final String STOP = "dev.sotkai.island.STOP";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable shrink = this::collapse;
    private final Runnable dismiss = this::dismissAlert;
    private final Runnable redraw = this::redrawData;
    private final Runnable updateClock = () -> tick(true);
    private final Runnable warm = this::preparePanel;
    private final Runnable deliver = this::deliverAlert;
    private final Runnable inspect = this::checkForeground;
    private final Runnable idleRefresh = () -> render(true);
    private final LiveActivities activities = new LiveActivities();
    private final IdleCamera idle = new IdleCamera();
    private boolean cameraOnly;
    private long minimizedUntil, pendingUntil;
    private Signals s;
    private Prefs p;
    private Ui ui;
    private OverlayWindow window;
    private Compact compact, cachedCompact;
    private Panel panel, prepared;
    private Panel.State state;
    private Signals.Alert alert;
    private Signals.Alert shownAlert, pendingAlert;
    private boolean panelDirty, redrawPosted, warmPosted;
    private boolean gone, pausedForApp, destroyed, dirty;
    private int foregroundCheck;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (prefs, key) -> {
        invalidateViews();
        if (key == null) { onData(); return; }
        if (MUSIC.equals(key)) s.player.connect(p.has(MUSIC));
        if (MUTED.equals(key) || (DOWNLOADS.equals(key) && !p.has(DOWNLOADS))) s.downloads.clear();
        if (MUTED.equals(key) || (ROUTE.equals(key) && !p.has(ROUTE))) s.route.clear();
        if (LENS.equals(key) || LENS_GAP.equals(key) || LENS_Y.equals(key)) window.recomputeBounds();
        if (HIDE_GAMES.equals(key) || HIDE_APPS.equals(key)) checkForeground();
        if (AUTO_COLLAPSE.equals(key)) scheduleCollapse();
        onData();
    };

    static boolean enable(Context c) {
        if (!Settings.canDrawOverlays(c)) return false;
        Prefs prefs = new Prefs(c);
        prefs.set(ON, true);
        try {
            c.startForegroundService(new Intent(c, IslandService.class));
            IslandTile.update(c);
            return true;
        } catch (RuntimeException denied) {
            prefs.set(ON, false);
            Ui.toast(c, "Не удалось запустить остров. Откройте Island и попробуйте снова.");
            return false;
        }
    }

    static void disable(Context c) {
        new Prefs(c).set(ON, false);
        IslandApp.bars(c).overlay(false);
        c.stopService(new Intent(c, IslandService.class));
        IslandTile.update(c);
        Signals.get(c).changed();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            disable(this);
            return START_NOT_STICKY;
        }
        if (!new Prefs(this).has(ON) || !Settings.canDrawOverlays(this)) {
            failure();
            return START_NOT_STICKY;
        }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Alerts.FOREGROUND_ID, Alerts.ongoing(this),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else startForeground(Alerts.FOREGROUND_ID, Alerts.ongoing(this));
        } catch (RuntimeException unavailable) {
            failure();
            return START_NOT_STICKY;
        }
        if (window == null) {
            Context context = overlayContext();
            ui = new Ui(context);
            s = Signals.get(this);
            p = s.prefs;
            window = new OverlayWindow(context, p, this);
            p.data.registerOnSharedPreferenceChangeListener(changes);
            s.observe(this);
        }
        // Also recheck after the user returns from the usage access settings.
        checkForeground();
        render(false);
        if (p.has(ON)) IslandApp.bars(this).overlay(true);
        return START_STICKY;
    }

    private Context overlayContext() {
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.Display display = getSystemService(android.hardware.display.DisplayManager.class)
                    .getDisplay(android.view.Display.DEFAULT_DISPLAY);
            if (display != null) {
                try {
                    return createDisplayContext(display).createWindowContext(
                            android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
                } catch (IllegalArgumentException | UnsupportedOperationException unavailable) {
                    // The display was just disconnected or has no corresponding window area.
                }
            }
        }
        return this;
    }

    @Override public void onData() {
        if (destroyed || window == null) return;
        if (!gone && hidden()) {
            render(false);
            return;
        }
        if (window.busy() || window.transitioning() || (panel != null && panel.interacting)) {
            dirty = true;
            return;
        }
        if (redrawPosted) return;
        redrawPosted = true;
        main.postDelayed(redraw, 24);
    }

    private void redrawData() {
        redrawPosted = false;
        if (destroyed || window == null) return;
        if (window.busy() || window.transitioning() || (panel != null && panel.interacting)) {
            dirty = true;
            return;
        }
        render(false);
    }

    private void invalidateViews() {
        panelDirty = true;
        prepared = null;
        cachedCompact = null;
        shownAlert = null;
        main.removeCallbacks(warm);
        warmPosted = false;
    }

    private void scheduleWarm() {
        if (warmPosted || gone || state != null || alert != null || p.has(EDGE)
                || p.has(ECONOMY) || readyPanel()) return;
        warmPosted = true;
        main.postDelayed(warm, 300);
    }

    private boolean readyPanel() {
        return prepared != null && prepared.state.tab == (compact == null ? Panel.HOME : compact.tab())
                && prepared.state.stopwatch == (compact != null && compact.stopwatch())
                && prepared.matches(prepared.state);
    }

    private Panel.State initialState() {
        Panel.State initial = new Panel.State(compact == null ? Panel.HOME : compact.tab());
        initial.stopwatch = compact != null && compact.stopwatch();
        return initial;
    }

    private void preparePanel() {
        warmPosted = false;
        if (destroyed || !p.has(ON) || state != null || alert != null || hidden()
                || p.has(EDGE) || p.has(ECONOMY) || window.busy() || window.transitioning()
                || readyPanel()
                || Widgets.visible(p).contains(Widgets.APP)) return;
        Look look = new Look(p);
        prepared = new Panel(ui, look, initialState(), s, this);
        window.preparePanel(prepared.view, look);
    }

    @Override public View preview(boolean opening) {
        if (destroyed || alert != null || hidden() || p.has(EDGE) || cameraOnly) return null;
        if (!opening) {
            if (cachedCompact == null) return null;
            cachedCompact.tick();
            return cachedCompact.view;
        }
        if (!readyPanel()) prepared = new Panel(ui, new Look(p), initialState(), s, this);
        else prepared.tick();
        return prepared.view;
    }

    private boolean hidden() {
        return s.activityVisible || s.capturing || s.editing || s.replying || pausedForApp
                || (window.fullscreen() && p.has(HIDE_FULLSCREEN)) || !s.unlocked();
    }

    private void render(boolean move) {
        if (destroyed || window == null || !p.has(ON)) return;
        if (!move && !Settings.canDrawOverlays(this)) { failure(); return; }
        boolean hide = hidden();
        if (!hide && window.busy()) { dirty = true; return; }
        main.removeCallbacks(redraw);
        redrawPosted = false;
        main.removeCallbacks(updateClock);
        main.removeCallbacks(idleRefresh);
        dirty = false;
        gone = hide;
        if (gone) {
            window.clear();
            invalidateViews();
            activities.reset();
            wakeCamera();
            // Start the grace period when the user can actually see the island again.
            idle.pause();
            panel = null;
            state = null;
            compact = null;
            alert = null;
            pendingAlert = null;
            main.removeCallbacks(deliver);
            main.removeCallbacks(shrink);
            main.removeCallbacks(dismiss);
            return;
        }
        window.visible(true);
        if (!move) Weather.refreshIfNeeded(p);
        long now = SystemClock.elapsedRealtime();
        s.route.expire(now);
        Look look = new Look(p);
        boolean wasDot = cameraOnly;
        if (state != null || p.has(EDGE) || alert != null) {
            minimizedUntil = 0;
            cameraOnly = false;
            idle.pause();
        }
        if (state != null) {
            compact = null;
            if (panel == null || panelDirty || !panel.matches(state)) {
                panel = new Panel(ui, look, state, s, this);
                panelDirty = false;
            }
            if (window.surface().child != panel.view)
                window.show(panel.view, true, false, look, move);
        } else if (p.has(EDGE) && alert == null) {
            compact = null;
            panel = null;
            FrameLayout dock = new FrameLayout(ui.c);
            View strip = new View(ui.c);
            strip.setBackground(ui.box(look.accent, 6));
            strip.setAlpha(.87f);
            dock.addView(strip, ui.at(5, 53, Gravity.CENTER_VERTICAL |
                    (p.has(LEFT) ? Gravity.START : Gravity.END)));
            dock.setContentDescription("Вернуть остров");
            window.show(dock, false, true, look, move);
        } else {
            panel = null;
            LensGeometry placement = alert == null ? window.lens(look) : null;
            int mode = updateActivities();
            boolean centered = placement != null && !getSystemService(
                    android.view.accessibility.AccessibilityManager.class).isTouchExplorationEnabled();
            boolean auto = centered && p.has(CAMERA_IDLE) && activities.count() == 1;
            long next = idle.update(now, auto, false);
            if (next != Long.MAX_VALUE) main.postDelayed(idleRefresh, Math.max(1, next - now));
            cameraOnly = centered && (idle.collapsed() || now < minimizedUntil);
            if (cameraOnly) {
                compact = null;
                if (!wasDot || !window.surface().dot || window.surface().child == null || panelDirty)
                    window.showDot(look, placement, !wasDot);
                panelDirty = false;
                if (minimizedUntil > now) main.postDelayed(idleRefresh, minimizedUntil - now);
                scheduleWarm();
                tick(false);
                return;
            }
            boolean changedMode = compact != null && compact.mode() != mode && alert == null;
            move |= wasDot || changedMode;
            if (alert == null) {
                shownAlert = null;
                if (cachedCompact == null || !cachedCompact.matches(mode, placement))
                    cachedCompact = new Compact(ui, s, look, Compact.LIVE, null,
                            window.contentWidth(), placement, mode);
                compact = cachedCompact;
                if (window.surface().child != compact.view)
                    window.show(compact.view, false, false, look, move, placement);
                scheduleWarm();
            } else if (shownAlert != alert) {
                shownAlert = alert;
                compact = new Compact(ui, s, look, Compact.LIVE, alert,
                        window.contentWidth(), null, mode);
                if (alert.key != null) window.show(message(look), true, false, look, move);
                else window.show(compact.view, false, false, look, move);
            }
        }
        tick(false);
    }

    private int updateActivities() {
        TimerState watch = s.timers.read(Timers.WATCH);
        return activities.update(s.timers.read(Timers.TIMER) != null || (watch != null && watch.running),
                p.has(MUSIC) && s.player.present(), p.has(ROUTE) && s.route.hint != null,
                p.has(DOWNLOADS) && s.downloads.percent() >= 0);
    }

    private void wakeCamera() {
        minimizedUntil = 0;
        cameraOnly = false;
        idle.wake(SystemClock.elapsedRealtime());
    }

    private void postponeIdle() {
        if (gone || cameraOnly || state != null || alert != null || compact == null) return;
        long now = SystemClock.elapsedRealtime();
        long next = idle.visibleAgain(now);
        if (next == Long.MAX_VALUE) return;
        main.removeCallbacks(idleRefresh);
        main.postDelayed(idleRefresh, next - now);
    }

    private Shell message(Look look) {
        Shell card = new Shell(ui.c, look, false);
        android.widget.LinearLayout content = ui.col();
        ui.pad(content, 8, 3, 8, 10);
        ui.tap(compact.view, this::tapped);
        compact.view.setElevation(0);
        content.addView(compact.view, ui.lp(Ui.FILL, Ui.FIT));
        android.widget.LinearLayout actions = ui.row();
        if (alert.reply != null) {
            android.widget.TextView respond = ui.button("Ответить", look.accent, look.onAccent, this::reply);
            android.graphics.drawable.Drawable icon = ui.c.getDrawable(R.drawable.ic_reply);
            if (icon != null) {
                icon.setTint(look.onAccent);
                icon.setBounds(0, 0, ui.dp(18), ui.dp(18));
                respond.setCompoundDrawablesRelative(icon, null, null, null);
            }
            actions.addView(respond, ui.weight(Ui.FIT));
            ui.space(actions, 8);
        }
        actions.addView(ui.button("Скрыть", look.card, look.ink, this::dismissAlert), ui.weight(Ui.FIT));
        content.addView(actions, ui.lp(Ui.FILL, Ui.FIT));
        card.addView(content, ui.at(Ui.FILL, Ui.FIT, Gravity.CENTER));
        return card;
    }

    private void reply() {
        if (alert == null || alert.reply == null || hidden()) return;
        QuickReply response = alert.reply;
        dismissAlert();
        s.reply = response;
        if (!response.valid(s) || !Access.launch(this, ReplyActivity.create(this, response))) {
            s.reply = null;
            Ui.toast(this, "Ответ уже недоступен");
            return;
        }
        Signals signals = s;
        String token = response.token;
        Apps.MAIN.postDelayed(() -> {
            if (signals.reply != null && signals.reply.token.equals(token)) signals.reply = null;
        }, QuickReply.TTL_MS);
    }

    private void tick(boolean recheck) {
        if (destroyed || gone || window == null) return;
        if (recheck && !s.unlocked()) { render(false); return; }
        if (recheck && !Settings.canDrawOverlays(this)) { failure(); return; }
        s.timers.finishIfDue();
        long elapsed = SystemClock.elapsedRealtime();
        if (s.route.expire(elapsed)) { onData(); return; }
        long delay = 60_000;
        if (compact != null) { compact.tick(); delay = compact.delay(); }
        if (panel != null) { panel.tick(); delay = panel.delay; }
        if (s.timers.read(Timers.TIMER) != null) delay = Math.min(delay, 1000);
        if (delay >= 60_000) delay = 60_000 - System.currentTimeMillis() % 60_000;
        if (s.route.hint != null) delay = Math.min(delay, s.route.expires - elapsed);
        main.removeCallbacks(updateClock);
        main.postDelayed(updateClock, Math.max(80, delay));
    }

    private void checkForeground() {
        main.removeCallbacks(inspect);
        if (destroyed) return;
        int generation = ++foregroundCheck;
        if ((!p.has(HIDE_GAMES) && p.list(HIDE_APPS).isEmpty()) || !Access.usage(this)) {
            if (pausedForApp) {
                pausedForApp = false;
                onData();
            }
            return;
        }
        if (!s.unlocked() || s.activityVisible) {
            main.postDelayed(inspect, 3000);
            return;
        }
        Apps.hideForApp(p, hide -> {
            if (destroyed || generation != foregroundCheck) return;
            if (pausedForApp != hide) {
                pausedForApp = hide;
                onData();
            }
            main.removeCallbacks(inspect);
            main.postDelayed(inspect, p.has(ECONOMY) ? 5000 : 1800);
        });
    }

    private int alertDuration(Signals.Alert event) {
        int duration = event.key == null ? 3400 : 7500;
        if (Build.VERSION.SDK_INT < 29) return duration;
        android.view.accessibility.AccessibilityManager a =
                getSystemService(android.view.accessibility.AccessibilityManager.class);
        return a.getRecommendedTimeoutMillis(duration,
                android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS |
                        android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
    }

    @Override public void onAlert(Signals.Alert event) {
        if (destroyed || window == null || hidden() || state != null) return;
        // Until the card is visible, a touch must still target the island on screen.
        main.removeCallbacks(deliver);
        pendingAlert = null;
        if (window.transitioning() || window.busy()) {
            pendingAlert = event;
            pendingUntil = SystemClock.uptimeMillis() + alertDuration(event);
            main.postAtTime(deliver, pendingUntil);
            return;
        }
        if (event.key != null && shownAlert != null && event.key.equals(shownAlert.key)
                && event.title.equals(shownAlert.title) && event.body.equals(shownAlert.body)
                && event.icon == shownAlert.icon && (event.reply != null) == (shownAlert.reply != null)) {
            // An identical replacement can carry a new PendingIntent. Keep the live
            // buttons, but have their handlers use the current notification only.
            shownAlert = event;
        }
        alert = event;
        main.removeCallbacks(dismiss);
        main.postDelayed(dismiss, alertDuration(event));
        render(true);
    }

    private void deliverAlert() {
        Signals.Alert next = pendingAlert;
        if (next == null || destroyed) return;
        if (state != null || SystemClock.uptimeMillis() >= pendingUntil) {
            pendingAlert = null;
        } else if (!window.transitioning() && !window.busy()) {
            pendingAlert = null;
            onAlert(next);
        } else main.postAtTime(deliver, pendingUntil);
    }

    private void resumeAlerts() {
        if (pendingAlert == null) return;
        main.removeCallbacks(deliver);
        main.post(deliver);
    }

    @Override public void onRemoved(String key) {
        if (pendingAlert != null && (key == null || key.equals(pendingAlert.key))) {
            main.removeCallbacks(deliver);
            pendingAlert = null;
        }
        if (alert == null || alert.key == null || (key != null && !key.equals(alert.key))) return;
        alert = null;
        main.removeCallbacks(dismiss);
        // A replacement may arrive in this same callback. Avoid collapsing between cards.
        onData();
    }

    private void dismissAlert() {
        if (alert == null) return;
        alert = null;
        main.removeCallbacks(dismiss);
        render(true);
    }

    @Override public void tapped() {
        if (destroyed || hidden()) return;
        if (alert == null && compact != null && compact.mode() == Compact.MESSAGE) {
            // The notification was removed between DOWN and UP.
            onData();
            return;
        }
        if (cameraOnly) {
            wakeCamera();
            render(true);
        } else if (alert != null) {
            Signals.Alert event = alert;
            dismissAlert();
            if (event.open != null && !Access.send(this, event.open)) {
                Ui.toast(this, "Уведомление уже недоступно");
            }
        } else if (p.has(EDGE)) {
            p.position(p.has(LEFT) ? 40 : 960, p.number(Y, 0), false);
            render(true);
        } else if (compact != null && compact.mode() == Compact.ROUTE && s.route.open != null
                && !s.route.expire(SystemClock.elapsedRealtime())) {
            if (!Access.send(this, s.route.open)) {
                s.route.clear();
                Ui.toast(this, "Маршрут больше недоступен");
                render(false);
            }
        } else openPanel();
    }

    private void openPanel() {
        if (readyPanel()) {
            panel = prepared;
            state = panel.state;
            panelDirty = false;
        } else state = initialState();
        prepared = null;
        render(true);
        scheduleCollapse();
    }

    @Override public void settled() {
        if (destroyed) return;
        postponeIdle();
        resumeAlerts();
        if (dirty) onData();
        else scheduleWarm();
    }

    @Override public void gesture(IslandGesture.Action action) {
        if (destroyed || hidden()) return;
        if (alert != null) { dismissAlert(); return; }
        switch (action) {
            case DOWN -> openPanel();
            case HOLD -> {
                if (!cameraOnly && compact != null && compact.mode() == Compact.MUSIC) s.player.open();
                else if (compact != null && compact.mode() == Compact.ROUTE) tapped();
                else Access.launch(this, MainActivity.intent(this, -1));
            }
            case LEFT, RIGHT -> {
                wakeCamera();
                updateActivities();
                if (activities.count() > 1) {
                    activities.cycle(action == IslandGesture.Action.LEFT ? 1 : -1);
                    window.surface().performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
                render(true);
            }
            case UP -> {
                if (window.lens(new Look(p)) != null) {
                    minimizedUntil = SystemClock.elapsedRealtime() + 10_000;
                    render(true);
                } else if (!p.has(LOCKED)) {
                    moved(p.number(X, 500) < 500 ? 0 : 1000, p.number(Y, 0), true);
                }
            }
            default -> { }
        }
    }

    @Override public void outside() {
        if (alert != null) dismissAlert();
        else if (state != null) collapse();
    }

    @Override public void moved(int x, int y, boolean atEdge) {
        p.position(x, y, atEdge);
        render(atEdge);
    }

    @Override public void touched(boolean down) {
        main.removeCallbacks(shrink);
        if (alert != null) {
            main.removeCallbacks(dismiss);
            if (!down) main.postDelayed(dismiss, alertDuration(alert));
        }
        if (!down) {
            postponeIdle();
            resumeAlerts();
            if (dirty) onData();
            scheduleCollapse();
        }
    }

    private void scheduleCollapse() {
        main.removeCallbacks(shrink);
        if (state == null || !p.has(AUTO_COLLAPSE) || window.busy()) return;
        android.view.accessibility.AccessibilityManager a =
                getSystemService(android.view.accessibility.AccessibilityManager.class);
        int delay = 18_000;
        if (Build.VERSION.SDK_INT >= 29) {
            delay = a.getRecommendedTimeoutMillis(delay,
                    android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS |
                            android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT);
        } else if (a.isTouchExplorationEnabled()) return;
        main.postDelayed(shrink, delay);
    }

    @Override public void visibilityChanged() { onData(); }

    @Override public void failure() {
        if (destroyed) return;
        IslandApp.bars(this).overlay(false);
        new Prefs(this).set(ON, false);
        IslandTile.update(this);
        Signals.get(this).changed();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void refresh() {
        panelDirty = true;
        render(true);
    }

    @Override public void collapse() {
        if (state != null && panel != null && !panelDirty && panel.matches(state)
                && (state.tab == Panel.HOME || state.tab == Panel.TIMER)
                && state.scroll == 0 && state.tabScroll == 0 && !state.volumeVisible
                && !p.has(ECONOMY) && !Widgets.visible(p).contains(Widgets.APP)) prepared = panel;
        state = null;
        main.removeCallbacks(shrink);
        render(true);
    }

    @Override public void resize() {
        if (!destroyed && panel != null) window.resize();
    }

    @Override public void action(int type, int value) {
        int tab = state == null ? Panel.HOME : state.tab;
        collapse();
        if (!Access.launch(this, MainActivity.command(this, tab, type, value))) {
            Ui.toast(this, "Откройте Island для настройки");
        }
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (window != null) {
            invalidateViews();
            window.recomputeBounds();
            render(false);
            scheduleCollapse();
        }
    }

    @Override public void onDestroy() {
        destroyed = true;
        IslandApp.bars(this).overlay(false);
        main.removeCallbacksAndMessages(null);
        if (window != null) window.remove();
        if (p != null) p.data.unregisterOnSharedPreferenceChangeListener(changes);
        if (s != null) {
            s.downloads.clear();
            s.route.clear();
            s.release(this);
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
