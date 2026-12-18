package dev.sotkai.island;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;
import android.os.UserHandle;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

import static dev.sotkai.island.BarPolicy.State;

/** One optional connection for the lifetime of a running Island overlay. */
final class GlobalBars {
    private static final int FIRST_REQUEST = 7210;
    private final Context app;
    private final Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService calls = Executors.newSingleThreadExecutor();
    private final boolean primary = android.os.Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0));
    private boolean running;
    private int pending = -1, sequence = FIRST_REQUEST;
    private volatile Connection current;
    private State state = State.OFF;
    private Runnable listener;

    GlobalBars(Context app, Prefs prefs) {
        this.app = app;
        this.prefs = prefs;
        Shizuku.addBinderReceivedListenerSticky(() -> main.post(() -> reconcile(false)));
        Shizuku.addBinderDeadListener(() -> main.post(() -> {
            cancelRequest();
            disconnect();
            reconcile(false);
        }));
        Shizuku.addRequestPermissionResultListener((code, result) -> main.post(() -> {
            if (code != pending || pending == -1) return;
            cancelRequest();
            if (result != PackageManager.PERMISSION_GRANTED) {
                prefs.set(Prefs.GLOBAL_BAR, false);
                setState(State.OFF);
                Ui.toast(app, "Доступ не выдан. Системные значки остались на месте.");
            } else reconcile(false);
        }));
    }

    void observe(Runnable observer) { listener = observer; }
    void forget(Runnable observer) { if (listener == observer) listener = null; }

    private void setState(State next) {
        if (state == next) return;
        state = next;
        if (listener != null) listener.run();
    }

    State state() { return state; }
    boolean supported() { return primary; }

    boolean available() {
        try { return Shizuku.pingBinder() && Shizuku.getVersion() >= 13; }
        catch (RuntimeException unavailable) { return false; }
    }

    private boolean granted() {
        try { return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (RuntimeException unavailable) { return false; }
    }

    void overlay(boolean on) {
        if (on == running) return;
        running = on;
        reconcile(false);
    }

    void refresh() {
        if (state != State.FAILED) reconcile(false);
    }

    // Only from an explicit tap after explaining Shizuku's access.
    void enable() {
        if (!primary || !prefs.has(Prefs.ON)) return;
        prefs.set(Prefs.GLOBAL_BAR, true);
        reconcile(true);
    }

    void disable() {
        prefs.set(Prefs.GLOBAL_BAR, false);
        reconcile(false);
    }

    private final Runnable permissionTimeout = () -> {
        if (pending != -1) {
            pending = -1;
            reconcile(false);
        }
    };

    private void cancelRequest() {
        main.removeCallbacks(permissionTimeout);
        pending = -1;
    }

    private void reconcile(boolean request) {
        boolean wanted = prefs.has(Prefs.GLOBAL_BAR);
        boolean on = running && prefs.has(Prefs.ON);
        boolean ready = wanted && on && primary && available();
        State next = BarPolicy.decide(wanted, on, primary, ready, ready && granted(),
                request, pending != -1, current != null && current.active);
        if (next != State.REQUESTING) cancelRequest();
        if (next != State.CONNECTING && next != State.ACTIVE) disconnect();
        setState(next);
        if (next == State.REQUESTING && pending == -1 && request) {
            pending = ++sequence;
            try {
                Shizuku.requestPermission(pending);
                main.postDelayed(permissionTimeout, 60_000);
            } catch (RuntimeException unavailable) {
                cancelRequest();
                setState(State.NO_PERMISSION);
            }
        } else if (next == State.CONNECTING && current == null) {
            current = new Connection();
            current.start();
        }
    }

    private void disconnect() {
        Connection connection = current;
        current = null;
        if (connection != null) connection.close();
    }

    // Each attempt has a distinct identity. Late callbacks cannot activate a new session.
    private final class Connection implements ServiceConnection {
        private final IBinder owner = new Binder();
        private final Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(
                new ComponentName(app, IslandBarWorker.class))
                .tag("island_bar").processNameSuffix("island_bar")
                .daemon(false).debuggable(false).version(BuildConfig.VERSION_CODE);
        private final Runnable timeout = this::fail;
        private final IBinder.DeathRecipient died = () -> main.post(this::fail);
        private volatile IIslandBar api;
        private boolean active;

        void start() {
            main.postDelayed(timeout, 25_000);
            calls.execute(() -> {
                if (current != this) return;
                try { Shizuku.bindUserService(args, this); }
                catch (RuntimeException unavailable) { main.post(this::fail); }
            });
        }

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            main.post(() -> {
                if (current != this || api != null) return;
                if (binder == null) { fail(); return; }
                api = IIslandBar.Stub.asInterface(binder);
                calls.execute(() -> {
                    if (current != this) return;
                    try {
                        binder.linkToDeath(died, 0);
                        if (api.hide(owner)) {
                            main.post(() -> {
                                if (current != this) return;
                                main.removeCallbacks(timeout);
                                active = true;
                                reconcile(false);
                            });
                            return;
                        }
                    } catch (RemoteException | RuntimeException unavailable) { /* Report below. */ }
                    main.post(this::fail);
                });
            });
        }

        @Override public void onServiceDisconnected(ComponentName name) { main.post(this::fail); }
        @Override public void onBindingDied(ComponentName name) { main.post(this::fail); }
        @Override public void onNullBinding(ComponentName name) { main.post(this::fail); }

        void fail() {
            if (current != this) return;
            disconnect();
            setState(available() ? State.FAILED : State.NO_BINDER);
        }

        void close() {
            main.removeCallbacks(timeout);
            // Ordered after any in-flight hide(), before another bind().
            calls.execute(() -> {
                IIslandBar service = api;
                if (service != null) {
                    try { service.asBinder().unlinkToDeath(died, 0); }
                    catch (RuntimeException ignored) { }
                    try { service.restore(); }
                    catch (RemoteException | RuntimeException ignored) { /* Worker death clears its token. */ }
                }
                try { Shizuku.unbindUserService(args, this, true); }
                catch (RuntimeException unavailable) {
                    if (service != null) {
                        try { service.destroy(); }
                        catch (RemoteException | RuntimeException ignored) { }
                    }
                }
            });
        }
    }
}
