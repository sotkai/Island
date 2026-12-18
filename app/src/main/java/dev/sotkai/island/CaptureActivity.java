package dev.sotkai.island;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.UUID;

/** Only a tap on the screenshot tab launches this transparent, non-exported activity. */
public final class CaptureActivity extends Activity {
    private static final int REQUEST = 1;
    private static WeakReference<CaptureActivity> active = new WeakReference<>(null);
    private final String ticket = UUID.randomUUID().toString();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Intent consent;
    private boolean started, done;

    static boolean waiting(String ticket) {
        CaptureActivity a = active.get();
        return a != null && a.ticket.equals(ticket) && a.started && !a.done
                && !a.isFinishing() && !a.isDestroyed();
    }

    // All transitions and the one-shot bitmap handoff are local to the application main thread.
    static void deliver(String ticket, Bitmap bitmap) {
        CaptureActivity a = active.get();
        if (a == null || !waiting(ticket)) {
            if (bitmap != null) bitmap.recycle();
            return;
        }
        a.done = true;
        a.main.removeCallbacksAndMessages(null);
        if (bitmap == null) Ui.toast(a, "Не удалось получить снимок. Попробуйте ещё раз.");
        else if (!Signals.get(a).unlocked()) bitmap.recycle();
        else MarkupActivity.edit(a, bitmap);
        a.finish();
    }

    @Override @SuppressWarnings("deprecation")
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null || active.get() != null || !Signals.get(this).unlocked()) {
            finish();
            return;
        }
        active = new WeakReference<>(this);
        Signals signals = Signals.get(this);
        signals.capturing = true;
        signals.changed();
        setContentView(new View(this));
        try {
            MediaProjectionManager mgr = getSystemService(MediaProjectionManager.class);
            startActivityForResult(mgr.createScreenCaptureIntent(), REQUEST);
        } catch (RuntimeException unavailable) {
            Ui.toast(this, "Системный захват экрана недоступен");
            finish();
        }
    }

    @Override @SuppressWarnings("deprecation")
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQUEST || started || isFinishing()) return;
        if (result != RESULT_OK || data == null) finish();
        else consent = data;
    }

    @Override protected void onResume() {
        super.onResume();
        if (consent == null || started || isFinishing()) return;
        started = true;
        // Give the consent dialog and (on return from another app) its transition time to leave.
        main.postDelayed(() -> {
            if (!waiting(ticket) || !Signals.get(this).unlocked()) { finish(); return; }
            Intent service = new Intent(this, CaptureService.class)
                    .putExtra(CaptureService.TICKET, ticket).putExtra(CaptureService.DATA, consent);
            consent = null;
            try {
                startForegroundService(service);
                main.postDelayed(() -> deliver(ticket, null), 12000);
            } catch (RuntimeException unavailable) {
                deliver(ticket, null);
            }
        }, 350);
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (active.get() == this) {
            active.clear();
            if (started && !done) stopService(new Intent(this, CaptureService.class));
            Signals signals = Signals.get(this);
            signals.capturing = false;
            signals.changed();
        }
        super.onDestroy();
    }
}
