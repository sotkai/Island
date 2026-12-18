package dev.sotkai.island;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.util.DisplayMetrics;
import java.nio.ByteBuffer;

public final class CaptureService extends Service {
    static final String TICKET = "ticket", DATA = "data";
    private static final String CHANNEL = "capture";
    private static final int NOTE_ID = 0x43415054;

    private MediaProjection mProjection;
    private MediaProjection.Callback mCallback;
    private VirtualDisplay mDisplay;
    private ImageReader mReader;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());
    private String ticket;
    private boolean finished;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override @SuppressWarnings("deprecation")
    public int onStartCommand(Intent intent, int flags, int id) {
        if (ticket != null || intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        ticket = intent.getStringExtra(TICKET);
        Intent consent = Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra(DATA, Intent.class)
                : intent.getParcelableExtra(DATA);
        if (consent == null || !CaptureActivity.waiting(ticket) || !Signals.get(this).unlocked()) {
            complete(null);
            return START_NOT_STICKY;
        }
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Снимок экрана",
                    NotificationManager.IMPORTANCE_LOW));
            Notification note = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_island)
                    .setContentTitle("Снимок экрана")
                    .setContentText("Island получает один кадр")
                    .setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTE_ID, note,
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else startForeground(NOTE_ID, note);
            MediaProjectionManager mgr = getSystemService(MediaProjectionManager.class);
            mProjection = mgr.getMediaProjection(android.app.Activity.RESULT_OK, consent);
            if (mProjection == null) { complete(null); return START_NOT_STICKY; }
            mCallback = new MediaProjection.Callback() {
                @Override public void onStop() { complete(null); }
                @Override public void onCapturedContentResize(int width, int height) {
                    if (!finished && mDisplay != null && width > 0 && height > 0) {
                        try { configure(width, height); }
                        catch (RuntimeException | OutOfMemoryError failed) { complete(null); }
                    }
                }
            };
            mProjection.registerCallback(mCallback, main);
            DisplayMetrics metrics = new DisplayMetrics();
            getSystemService(DisplayManager.class).getDisplay(android.view.Display.DEFAULT_DISPLAY)
                    .getRealMetrics(metrics);
            configure(metrics.widthPixels, metrics.heightPixels);
            main.postDelayed(() -> complete(null), 8500);
        } catch (RuntimeException | OutOfMemoryError failed) {
            complete(null);
        }
        return START_NOT_STICKY;
    }

    private void configure(int w, int h) {
        double scale = Math.min(1, Math.sqrt(5_000_000d / ((long) w * h)));
        int width = Math.max(1, (int) (w * scale)), height = Math.max(1, (int) (h * scale));
        int density = getResources().getDisplayMetrics().densityDpi;
        if (mReader != null) {
            if (mReader.getWidth() == width && mReader.getHeight() == height) return;
            mDisplay.setSurface(null);
            mReader.close();
        }
        mReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        mReader.setOnImageAvailableListener(this::onImage, main);
        if (mDisplay == null) {
            mDisplay = mProjection.createVirtualDisplay("Island · Снимок", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, mReader.getSurface(), null, main);
            if (mDisplay == null) complete(null);
        } else {
            mDisplay.resize(width, height, density);
            mDisplay.setSurface(mReader.getSurface());
        }
    }

    private void onImage(ImageReader reader) {
        if (finished || reader != mReader) return;
        if (!CaptureActivity.waiting(ticket) || !Signals.get(this).unlocked()) {
            complete(null);
            return;
        }
        Bitmap frame;
        try (Image image = reader.acquireLatestImage()) {
            if (image == null) return;
            Image.Plane plane = image.getPlanes()[0];
            frame = unpack(plane.getBuffer(), image.getWidth(), image.getHeight(),
                    plane.getRowStride(), plane.getPixelStride());
        } catch (RuntimeException | OutOfMemoryError unavailable) {
            frame = null;
        }
        complete(frame);
    }

    /** Some devices omit the padding after the final row. Copy only the visible pixels. */
    static Bitmap unpack(ByteBuffer buffer, int w, int h, int rowStride, int pixelStride) {
        if (w <= 0 || h <= 0 || pixelStride != 4 || rowStride < 4L * w
                || (long) rowStride * (h - 1) + w * 4L > buffer.remaining()) return null;
        Bitmap frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        ByteBuffer input = buffer.slice();
        if (rowStride == w * 4) {
            frame.copyPixelsFromBuffer(input);
        } else {
            ByteBuffer pixels = ByteBuffer.allocateDirect(w * h * 4);
            for (int y = 0; y < h; y++) {
                input.limit(y * rowStride + w * 4).position(y * rowStride);
                pixels.put(input);
            }
            pixels.flip();
            frame.copyPixelsFromBuffer(pixels);
        }
        return frame;
    }

    private void complete(Bitmap result) {
        if (finished) return;
        finished = true;
        main.removeCallbacksAndMessages(null);
        if (mDisplay != null) mDisplay.release();
        if (mReader != null) mReader.close();
        if (mProjection != null) {
            if (mCallback != null) mProjection.unregisterCallback(mCallback);
            try { mProjection.stop(); } catch (RuntimeException ignored) { }
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        CaptureActivity.deliver(ticket, result);
    }

    @Override public void onDestroy() {
        if (!finished) complete(null);
        super.onDestroy();
    }
}
