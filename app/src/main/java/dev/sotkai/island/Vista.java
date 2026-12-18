package dev.sotkai.island;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

import java.util.Random;

/** A small, locally rendered alpine landscape behind the interactive preview. */
// Constructed in code with live configuration, never inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
final class Vista extends View {
    private final boolean sleeve;
    private Bitmap scene;

    Vista(Context context, boolean sleeve) {
        super(context);
        this.sleeve = sleeve;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        if (w == 0 || h == 0) return;
        scene = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(scene);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (sleeve) {
            p.setShader(new LinearGradient(0, 0, w * .8f, h,
                    new int[]{0xff5d3c9e, 0xffd65479, 0xfffe995b}, null, Shader.TileMode.CLAMP));
            canvas.drawPaint(p);
            p.setShader(null);
            p.setColor(0xffffd89a);
            canvas.drawCircle(w * .52f, h * .48f, w * .27f, p);
            for (int i = 0; i < 3; i++) {
                p.setColor(new int[]{0xff973f74, 0xff54285e, 0xff1e163d}[i]);
                ridge(canvas, p, w, h, .60f + .09f * i, .10f, i + 2, false);
            }
            return;
        }
        Random random = new Random(3284);
        float sunX = w * .72f, sunY = h * .535f;
        p.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xff252956, 0xff57598a, 0xffa487b2, 0xffefad9c, 0xffffcc95, 0xff675987, 0xff16172e},
                new float[]{0, .22f, .40f, .52f, .64f, .74f, 1}, Shader.TileMode.CLAMP));
        canvas.drawPaint(p);
        p.setShader(new RadialGradient(sunX, sunY, w * .32f,
                new int[]{0xfffdd997, 0x77ffbd91, 0x00ff9d6f}, null, Shader.TileMode.CLAMP));
        canvas.drawPaint(p);
        p.setShader(null);
        for (int i = 0; i < 160; i++) {
            float x = random.nextFloat() * w, y = random.nextFloat() * h * .45f;
            p.setColor(Look.alpha(0xfffff9f4, random.nextInt(155) + 25));
            canvas.drawCircle(x, y, (.0005f + .0013f * random.nextFloat()) * w, p);
        }
        p.setColor(0xffffebc4);
        canvas.drawCircle(sunX, sunY, h * .067f, p);
        for (int i = 0; i < 50; i++) {
            float x = random.nextFloat() * w, y = h * (.35f + random.nextFloat() * .24f);
            p.setColor(Look.alpha(0xffffebc7, 10 + random.nextInt(35)));
            canvas.drawOval(x, y, x + w * random.nextFloat() * .23f, y + h * .007f, p);
        }
        p.setColor(0xffa17c98);
        ridge(canvas, p, w, h, .53f, .07f, 13, false);
        p.setColor(0xff715d88);
        ridge(canvas, p, w, h, .565f, .092f, 4, false);
        p.setColor(0xff4d496e);
        ridge(canvas, p, w, h, .6f, .061f, 19, true);
        p.setColor(0xff313557);
        ridge(canvas, p, w, h, .665f, .064f, 5, true);
        p.setShader(new LinearGradient(0, h * .695f, 0, h, new int[]{0xffb38c9a, 0xff70648a, 0xff282e50},
                null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, h * .695f, w, h, p);
        p.setShader(null);
        for (int i = 0; i < 490; i++) {
            float x = random.nextFloat() * w, y = h * (.696f + .304f * random.nextFloat());
            float glint = Math.abs(x - sunX) / w;
            p.setColor(Look.alpha(glint < .075f ? 0xffffdcad : 0xff252b54,
                    random.nextInt(glint < .08f ? 165 : 50) + 14));
            canvas.drawRect(x, y, x + random.nextFloat() * .05f * w, y + 1, p);
        }
        for (int side = 0; side < 2; side++) {
            if (side == 1) { canvas.translate(w, 0); canvas.scale(-1, 1); }
            float edge = side == 0 ? .50f : .31f;
            for (int x = 0; x < edge * w; x++) {
                float k = x / (edge * w);
                float y = h * ((side == 0 ? .53f : .47f) + k * (side == 0 ? .24f : .36f)
                        + (float) Math.sin(k * 12) * .012f);
                p.setColor(0xff1d2342);
                canvas.drawRect(x, y, x + 1, h * (.78f + side * .06f), p);
                if (random.nextFloat() < .25f) {
                    fir(canvas, p, x, y + 1, h * (1 - k) * (.04f + random.nextFloat() * .15f));
                }
            }
        }
        p.setShader(new LinearGradient(0, h * .54f, 0, h, 0x00101222, 0xc9111022, Shader.TileMode.CLAMP));
        canvas.drawPaint(p);
    }

    private static void ridge(Canvas canvas, Paint p, int w, int h,
                              float base, float amplitude, int seed, boolean trees) {
        Path path = new Path();
        path.moveTo(0, h);
        Random r = new Random(seed);
        double offset = r.nextDouble() * 10 + seed;
        double drift = 0;
        for (int x = 0; x <= w; x++) {
            double k = x / (double) w;
            drift = drift * .95 + (r.nextDouble() - .5) * .052;
            double line = Math.sin(k * 9 + offset) * .5 + Math.sin(k * 21 + seed) * .31
                    + Math.sin(k * 56 + offset) * .1 + Math.sin(k * 97 + seed) * .04 + drift;
            float y = h * (base + (float) line * amplitude + .065f * (float) Math.sin(k * Math.PI));
            path.lineTo(x, y);
            if (trees && r.nextFloat() > .5) fir(canvas, p, x, y + 2, h * (.01f + .038f * r.nextFloat()));
        }
        path.lineTo(w, h);
        path.close();
        canvas.drawPath(path, p);
    }

    private static void fir(Canvas c, Paint p, float x, float y, float height) {
        Path tree = new Path();
        float w = height * .13f;
        tree.moveTo(x, y - height);
        tree.lineTo(x - w * .7f, y - height * .42f);
        tree.lineTo(x - w * .36f, y - height * .45f);
        tree.lineTo(x - w, y);
        tree.lineTo(x + w, y);
        tree.lineTo(x + w * .36f, y - height * .45f);
        tree.lineTo(x + w * .7f, y - height * .42f);
        tree.close();
        c.drawPath(tree, p);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (scene != null) canvas.drawBitmap(scene, 0, 0, null);
    }
}
