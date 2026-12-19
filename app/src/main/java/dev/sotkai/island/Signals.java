package dev.sotkai.island;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Drawable;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Process-local, main-thread signals. No message text, contact images or titles go to disk. */
final class Signals {
    static final class Alert {
        final int icon;
        final String title, body;
        final Drawable picture;
        final PendingIntent open;
        final String key;
        final QuickReply reply;
        Alert(int icon, String title, String body, Drawable picture, PendingIntent open, String key) {
            this(icon, title, body, picture, open, key, null);
        }
        Alert(int icon, String title, String body, Drawable picture, PendingIntent open, String key,
              QuickReply reply) {
            this.icon = icon;
            this.title = title;
            this.body = body;
            this.picture = picture;
            this.open = open;
            this.key = key;
            this.reply = reply;
        }
    }

    interface Observer {
        void onData();
        default void onAlert(Alert alert) {}
        default void onRemoved(String key) {}
    }

    static Signals get(Context c) {
        return ((IslandApp) c.getApplicationContext()).signals;
    }

    void send(Alert a) {
        if (unlocked()) for (Observer o : copy()) o.onAlert(a);
    }

    /** A null key invalidates all notification actions when the listener disconnects. */
    void removed(String key) {
        if (reply != null && (key == null || reply.key.equals(key))) reply = null;
        for (Observer o : copy()) o.onRemoved(key);
    }

    final Context c;
    final Prefs prefs;
    final Timers timers;
    final Player player;
    private final Set<Observer> observers = new HashSet<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean queued;
    private final Runnable notifyChange = () -> {
        queued = false;
        for (Observer o : copy()) o.onData();
    };
    int controlsVersion;
    int charge = -1;
    boolean plugged;
    boolean activityVisible;
    boolean capturing, editing;
    QuickReply reply;
    boolean replying;
    final DownloadProgress downloads = new DownloadProgress();
    final LiveRoute route = new LiveRoute();
    private boolean audioReady;

    Signals(Context context) {
        c = context;
        prefs = new Prefs(c);
        timers = new Timers(prefs);
        player = new Player(c, this::changed);
    }

    boolean unlocked() {
        return c.getSystemService(PowerManager.class).isInteractive()
                && !c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private List<Observer> copy() { return new ArrayList<>(observers); }

    void changed() {
        if (queued || observers.isEmpty()) return;
        queued = true;
        handler.postDelayed(notifyChange, 32);
    }

    void controlsChanged() {
        controlsVersion++;
        changed();
    }

    void observe(Observer observer) {
        if (!observers.add(observer) || observers.size() > 1) return;
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        filter.addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(broadcast, filter, Context.RECEIVER_NOT_EXPORTED);
        else c.registerReceiver(broadcast, filter);
        c.getSystemService(AudioManager.class).registerAudioDeviceCallback(audio, handler);
        player.connect(prefs.has(Prefs.MUSIC));
    }

    void release(Observer observer) {
        if (!observers.remove(observer) || !observers.isEmpty()) return;
        c.unregisterReceiver(broadcast);
        c.getSystemService(AudioManager.class).unregisterAudioDeviceCallback(audio);
        player.disconnect();
        handler.removeCallbacks(notifyChange);
        queued = false;
        audioReady = false;
        charge = -1;
        downloads.clear();
        route.clear();
    }

    boolean isObserved() { return !observers.isEmpty(); }

    private final BroadcastReceiver broadcast = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED.equals(intent.getAction())
                    || NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED.equals(intent.getAction()))
                controlsVersion++;
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                reply = null;
                downloads.clear();
                route.clear();
            }
            if (Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int next = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, scale);
                boolean connected = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                boolean first = charge < 0;
                boolean low = !connected && next <= 20 && charge > 20;
                boolean different = plugged != connected;
                if (!different && next == charge) return;
                plugged = connected;
                charge = next;
                if (!first && prefs.has(Prefs.POWER) && (different || low)) {
                    String status = low ? "Низкий заряд" : plugged ? "Зарядка подключена" : "Зарядка отключена";
                    send(new Alert(plugged ? R.drawable.ic_battery_charging : R.drawable.ic_battery,
                            status, "Батарея · " + charge + "%", null, null, null));
                }
            }
            changed();
        }
    };

    private final AudioDeviceCallback audio = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices) {
            if (audioReady) headset(devices, true);
            audioReady = true;
        }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices) {
            if (audioReady) headset(devices, false);
        }
        private void headset(AudioDeviceInfo[] devices, boolean added) {
            if (!prefs.has(Prefs.HEADPHONES)) return;
            for (AudioDeviceInfo device : devices) {
                if (!device.isSink()) continue;
                switch (device.getType()) {
                    case AudioDeviceInfo.TYPE_WIRED_HEADSET:
                    case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                    case AudioDeviceInfo.TYPE_USB_HEADSET:
                    case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                    case AudioDeviceInfo.TYPE_BLE_HEADSET:
                        send(new Alert(R.drawable.ic_headphones,
                                added ? "Наушники подключены" : "Наушники отключены",
                                device.getProductName().toString(), null, null, null));
                        return;
                    default: break;
                }
            }
        }
    };
}
