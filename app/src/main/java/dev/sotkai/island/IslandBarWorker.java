package dev.sotkai.island;

import android.os.Binder;
import android.os.IBinder;
import android.os.Process;
import android.os.RemoteException;

import java.lang.reflect.Method;

/**
 * Runs only as an explicitly authorized, non-daemon Shizuku UserService.
 * The system tracks our own token separately from any disables set by the OS or other apps.
 * The worker exposes no shell, command, mask or arbitrary binder API to the client.
 */
public final class IslandBarWorker extends IIslandBar.Stub {
    private final IBinder token = new Binder();
    private IBinder owner;
    private IBinder.DeathRecipient death;
    private Object service;
    private Method disable;
    private int icons;
    private boolean closed;

    public IslandBarWorker() {}

    // Resolve public platform symbol names at runtime in the Shizuku process, since the
    // platform contract isn't part of the normal app SDK. Fail closed on incompatible ROMs.
    @android.annotation.SuppressLint("PrivateApi")
    private void resolve() throws ReflectiveOperationException {
        if (service != null) return;
        Class<?> status = Class.forName("android.app.StatusBarManager");
        int clock = status.getField("DISABLE_CLOCK").getInt(null);
        int system = status.getField("DISABLE_SYSTEM_INFO").getInt(null);
        int notifications = status.getField("DISABLE_NOTIFICATION_ICONS").getInt(null);
        icons = clock | system | notifications;
        if (Integer.bitCount(icons) != 3) throw new IllegalStateException("Unknown status flags");

        Object binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, "statusbar");
        Class<?> api = Class.forName("com.android.internal.statusbar.IStatusBarService");
        disable = api.getMethod("disableForUser", int.class, IBinder.class, String.class, int.class);
        service = Class.forName("com.android.internal.statusbar.IStatusBarService$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
        if (service == null) throw new IllegalStateException("No status bar service");
    }

    private boolean apply(boolean hide) {
        try {
            resolve();
            // Only the primary owner profile. Never expand, quick settings, call chip,
            // notification alerts, navigation controls or the separate disable2 flags.
            disable.invoke(service, hide ? icons : 0, token, BuildConfig.APPLICATION_ID, 0);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    @Override public synchronized boolean hide(IBinder client) {
        if (closed || client == null || !privilegedProcess()) return false;
        if (owner != null) return owner.equals(client) && owner.isBinderAlive();
        IBinder.DeathRecipient watch = () -> ownerDied(client);
        try {
            client.linkToDeath(watch, 0);
        } catch (RemoteException | RuntimeException dead) {
            return false;
        }
        owner = client;
        death = watch;
        if (client.isBinderAlive() && apply(true) && client.isBinderAlive()) return true;
        restore();
        return false;
    }

    private synchronized void ownerDied(IBinder expected) {
        if (owner == expected) destroy();
    }

    @Override public synchronized boolean restore() {
        if (owner == null) return true;
        boolean ok = apply(false);
        try { owner.unlinkToDeath(death, 0); }
        catch (RuntimeException alreadyDead) { /* The application has already exited. */ }
        owner = null;
        death = null;
        // Even if a vendor API fails during restore, ending the worker drops its token.
        if (!ok && privilegedProcess()) System.exit(0);
        return ok;
    }

    private static boolean privilegedProcess() {
        return Process.myUid() == 2000 || Process.myUid() == 0;
    }

    @Override public synchronized void destroy() {
        closed = true;
        restore();
        if (privilegedProcess()) System.exit(0);
    }
}
