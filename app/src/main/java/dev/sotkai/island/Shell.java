package dev.sotkai.island;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Random;
import java.util.function.Consumer;

// Constructed in code with live configuration, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class Shell extends FrameLayout {
    private static volatile Bitmap background;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds = new RectF();
    private final Rect crop = new Rect();
    private final Look look;
    private final float density;
    private final boolean compact;
    private float progress = -1;
    private int lensGap;
    private View pullHeader;
    private static final float[] noise = new float[200];
    static {
        Random random = new Random(843);
        for (int i = 0; i < noise.length; i++) noise[i] = random.nextFloat();
    }

    Shell(Context context, Look style, boolean small) {
        super(context);
        look = style;
        density = getResources().getDisplayMetrics().density;
        compact = small;
        setWillNotDraw(false);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius());
            }
        });
        setClipToOutline(true);
        if (style.shadow) setElevation((small ? 7 : 14) * density);
        if (look.photo && background == null) {
            Apps.IO.execute(() -> {
                background = BitmapFactory.decodeFile(photoFile(context).getPath());
                postInvalidate();
            });
        }
    }

    private float radius() {
        return Math.min(look.radius * density, Math.min(getWidth(), getHeight()) * .5f);
    }

    // The compositor clips a window's shadow at its rectangular boundaries.
    // Keep the falloff inside the existing margin without enlarging the touch target.
    void fitOverlayShadow(int margin) {
        if (look.shadow) setElevation(Math.max(0, margin) * .4f);
    }

    private static File photoFile(Context c) { return new File(c.getFilesDir(), "wallpaper.jpg"); }

    static void savePhoto(Prefs prefs, Uri uri, Consumer<Boolean> done) {
        Apps.IO.execute(() -> {
            boolean success = false;
            try {
                Context c = prefs.app;
                Bitmap result;
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    android.graphics.ImageDecoder.Source source =
                            android.graphics.ImageDecoder.createSource(c.getContentResolver(), uri);
                    result = android.graphics.ImageDecoder.decodeBitmap(source, (decoder, info, unused) -> {
                        int max = Math.max(info.getSize().getHeight(), info.getSize().getWidth());
                        decoder.setTargetSampleSize(Math.max(1, (max + 1199) / 1200));
                        decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                } else {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 1;
                    options.inJustDecodeBounds = true;
                    try (InputStream input = c.getContentResolver().openInputStream(uri)) {
                        BitmapFactory.decodeStream(input, null, options);
                    }
                    while (Math.max(options.outHeight, options.outWidth) / options.inSampleSize > 1200) {
                        options.inSampleSize *= 2;
                    }
                    options.inJustDecodeBounds = false;
                    try (InputStream input = c.getContentResolver().openInputStream(uri)) {
                        result = BitmapFactory.decodeStream(input, null, options);
                    }
                }
                if (result == null) throw new java.io.IOException("No image");
                File temp = new File(c.getFilesDir(), "wallpaper.tmp");
                try (FileOutputStream output = new FileOutputStream(temp)) {
                    if (!result.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                        throw new java.io.IOException("Image encode failed");
                    }
                }
                if (!temp.renameTo(photoFile(c))) throw new java.io.IOException("Cannot save image");
                background = result;
                success = true;
            } catch (Exception ignored) { }
            boolean saved = success;
            Apps.MAIN.post(() -> {
                if (saved) prefs.set(Prefs.PHOTO, true);
                done.accept(saved);
            });
        });
    }

    static void forgetPhoto(Prefs p) {
        p.set(Prefs.PHOTO, false);
        background = null;
        Apps.IO.execute(() -> {
            File photo = photoFile(p.app);
            if (photo.exists() && !photo.delete()) {
                Apps.MAIN.post(() -> Ui.toast(p.app, "Не удалось удалить копию фона"));
            }
        });
    }

    void progress(float value) {
        if (progress == value) return;
        progress = value;
        invalidate();
    }

    void protectLens(int pixels) { lensGap = pixels; }

    void pullHeader(View header) { pullHeader = header; }

    boolean inPullHeader(float y) {
        return pullHeader != null && y >= 0 && y < pullHeader.getBottom();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        Bitmap photo = background;
        paint.setStyle(Paint.Style.FILL);
        if (look.photo && photo != null && w > 0 && h > 0) {
            float scale = Math.min((float) photo.getWidth() / w, (float) photo.getHeight() / h);
            int dx = Math.round((photo.getWidth() - w * scale) / 2);
            int dy = Math.round((photo.getHeight() - h * scale) / 2);
            crop.set(dx, dy, photo.getWidth() - dx, photo.getHeight() - dy);
            bounds.set(0, 0, w, h);
            paint.setAlpha(255);
            canvas.drawBitmap(photo, crop, bounds, paint);
            canvas.drawColor(Look.alpha(look.base, (int) (160 * look.opacity)));
        } else canvas.drawColor(Look.alpha(look.base, (int) (255 * look.opacity)));
        if (look.effect != 0 && (compact || look.effect != 1)) drawEffect(canvas, w, h);
        if (lensGap > 0) {
            paint.setColor(0xff000000);
            float radius = Math.min(lensGap, h) * .5f;
            canvas.drawRoundRect((w - lensGap) * .5f, (h * .5f) - radius,
                    (w + lensGap) * .5f, (h * .5f) + radius, radius, radius, paint);
        }
    }

    private void drawEffect(Canvas canvas, int w, int h) {
        float time = look.animate && isShown() ? (SystemClock.uptimeMillis() % 60000) / 1000f : 0;
        int effect = look.effect;
        paint.setStyle(Paint.Style.FILL);
        if (effect == 1) {
            paint.setColor(Look.alpha(look.accent, 90));
            for (int i = 0; i < 40; i++) {
                float x = w * i / 40f;
                float size = (float) (4 + 2 * Math.sin(i * .56 + time * 3.2)
                        + 1.8 * Math.sin(i * .3 - time * 4.6)) * density;
                canvas.drawRoundRect(x, h - size, x + w / 62f, h + 2, density, density, paint);
            }
        } else if (effect == 2) {
            for (int i = 0; i < 85; i++) {
                float x = w * i / 85f;
                float blade = density * (2 + 7 * noise[i]);
                float tilt = density * (float) (Math.sin(i * .1 + time * 1.6) + (noise[i+1] - .4) * 4);
                paint.setColor(i % 2 == 0 ? 0xb04aa063 : 0xb0a6dd68);
                paint.setStrokeWidth(density * 1.25f);
                canvas.drawLine(x, h, x + tilt, h - blade, paint);
            }
        } else if (effect == 3) {
            for (int i = 0; i < (compact ? 16 : 50); i++) {
                float x = w * noise[i] + density * 5 * (float) Math.sin(time + i * .8);
                float y = h * ((noise[i + 60] + time * (.07f + noise[i] * .05f)) % 1);
                paint.setColor(Look.alpha(look.ink, (int) (45 + 130 * noise[i + 1])));
                canvas.drawCircle(x, y, (.55f + noise[i] * 1.05f) * density, paint);
            }
        }
        if (look.animate && isShown() && getWindowVisibility() == VISIBLE) postInvalidateDelayed(65);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (pullHeader != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Look.alpha(look.ink, 78));
            float center = getWidth() * .5f;
            canvas.drawRoundRect(center - density * 16, density * 3.5f, center + density * 16,
                    density * 6.5f, density * 1.5f, density * 1.5f, paint);
        }
        if (progress >= 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(look.accent);
            float pad = Math.min(radius() * .72f, getWidth() * .15f);
            canvas.drawRect(pad, getHeight() - 1.8f * density,
                    pad + Math.min(progress, 1) * (getWidth() - 2 * pad), getHeight(), paint);
        }
        if (look.border) {
            paint.setColor(Look.alpha(look.accent, 205));
            paint.setStrokeWidth(density * 1.15f);
            paint.setStyle(Paint.Style.STROKE);
            float half = paint.getStrokeWidth() / 2;
            bounds.set(half, half, getWidth() - half, getHeight() - half);
            canvas.drawRoundRect(bounds, radius() - half, radius() - half, paint);
        }
    }
}
