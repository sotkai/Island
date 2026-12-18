package dev.sotkai.island;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Undoable operations in bitmap space. Preview and PNG export share the same operations. */
@android.annotation.SuppressLint("ViewConstructor")
final class MarkupCanvas extends View {
    public static final int ARROW = 0, INK = 1, BOX = 2, REDACT = 3, PIXELATE = 4, TEXT = 5, CROP = 6;

    private Bitmap image;
    private final Matrix imgMatrix = new Matrix();
    private final Matrix invMatrix = new Matrix();
    private final RectF imgRect = new RectF();
    private final List<Op> ops = new ArrayList<>();
    private int undoPos = 0;
    private int tool = INK;
    private int drawColor = Color.RED;
    private Op current;
    private PointF textPos;
    private final RectF cropRect = new RectF();
    public Runnable onChange;
    public Runnable requestText;

    public MarkupCanvas(Context c) {
        super(c);
    }

    public void setImage(Bitmap src) {
        image = src;
        image.setDensity(Bitmap.DENSITY_NONE);
        ops.clear();
        undoPos = 0;
        cropRect.set(0, 0, src.getWidth(), src.getHeight());
        updateMatrix();
        invalidate();
    }

    public void tool(int value) { tool = value; }
    public void color(int argb) { drawColor = argb; }

    public void undo() {
        if (canUndo()) {
            if (ops.get(undoPos - 1) instanceof CropOp) {
                CropOp prev = findPreviousCrop(undoPos - 1);
                if (prev != null) {
                    cropRect.set(prev.x1, prev.y1, prev.x2, prev.y2);
                    cropRect.sort();
                } else {
                    cropRect.set(0, 0, image.getWidth(), image.getHeight());
                }
                updateMatrix();
            }
            undoPos--;
            invalidate();
            if (onChange != null) onChange.run();
        }
    }

    public void redo() {
        if (canRedo()) {
            undoPos++;
            if (ops.get(undoPos - 1) instanceof CropOp) {
                CropOp crop = (CropOp) ops.get(undoPos - 1);
                cropRect.set(crop.x1, crop.y1, crop.x2, crop.y2);
                cropRect.sort();
                updateMatrix();
            }
            invalidate();
            if (onChange != null) onChange.run();
        }
    }

    private CropOp findPreviousCrop(int before) {
        for (int i = before - 1; i >= 0; i--) {
            if (ops.get(i) instanceof CropOp) return (CropOp) ops.get(i);
        }
        return null;
    }

    public boolean canUndo() { return undoPos > 0; }
    public boolean canRedo() { return undoPos < ops.size(); }

    public void insertText(String value) {
        if (textPos != null && value != null && !value.isEmpty()) {
            addOp(new TextOp(textPos.x, textPos.y, value, drawColor, cropRect));
            textPos = null;
            invalidate();
        }
    }

    public Bitmap exportBitmap() {
        if (image == null) return null;
        try {
            int l = Math.max(0, (int) cropRect.left), t = Math.max(0, (int) cropRect.top);
            int r = Math.min(image.getWidth(), (int) Math.ceil(cropRect.right));
            int b = Math.min(image.getHeight(), (int) Math.ceil(cropRect.bottom));
            Bitmap out = Bitmap.createBitmap(r - l, b - t, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            c.translate(-l, -t);
            drawArtwork(c);
            return out;
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        updateMatrix();
    }

    private void updateMatrix() {
        if (image == null || getWidth() == 0 || getHeight() == 0) return;
        imgMatrix.reset();
        imgRect.set(cropRect);
        RectF viewRect = new RectF(0, 0, getWidth(), getHeight());
        imgMatrix.setRectToRect(imgRect, viewRect, Matrix.ScaleToFit.CENTER);
        imgMatrix.invert(invMatrix);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (image == null) return;
        c.save();
        c.concat(imgMatrix);
        c.clipRect(cropRect);
        drawArtwork(c);
        if (current != null) current.draw(c, image);
        c.restore();
    }

    private void drawArtwork(Canvas c) {
        c.drawBitmap(image, 0, 0, null);
        for (int i = 0; i < undoPos; i++) {
            Op op = ops.get(i);
            if (!(op instanceof CropOp)) op.draw(c, image);
        }
    }

    @Override
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    public boolean onTouchEvent(MotionEvent e) {
        if (image == null || !isEnabled()) return false;

        if (e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN && current != null) {
            current = null;
            invalidate();
            return true;
        }

        float[] pt = {e.getX(), e.getY()};
        invMatrix.mapPoints(pt);
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !cropRect.contains(pt[0], pt[1])) return false;
        float x = Math.max(cropRect.left, Math.min(cropRect.right, pt[0]));
        float y = Math.max(cropRect.top, Math.min(cropRect.bottom, pt[1]));

        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (undoPos >= 180) {
                    Ui.toast(getContext(), "Сохраните изображение перед следующей правкой");
                    return false;
                }
                if (tool == TEXT) {
                    textPos = new PointF(x, y);
                    if (requestText != null) requestText.run();
                } else {
                    try { current = createOp(x, y); }
                    catch (OutOfMemoryError unavailable) {
                        Ui.toast(getContext(), "Недостаточно памяти для этого эффекта");
                        return false;
                    }
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (current != null) current.update(x, y);
                break;
            case MotionEvent.ACTION_UP:
                if (current != null) {
                    current.update(x, y);
                    if (current instanceof CropOp) {
                        CropOp crop = (CropOp) current;
                        RectF r = new RectF(crop.x1, crop.y1, crop.x2, crop.y2);
                        r.sort();
                        if (r.width() >= 10 && r.height() >= 10) {
                            addOp(crop);
                            cropRect.set(r);
                            updateMatrix();
                        }
                    } else {
                        addOp(current);
                    }
                    current = null;
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                current = null;
                break;
        }
        invalidate();
        return true;
    }

    private Op createOp(float x, float y) {
        float scale = Math.min(cropRect.width(), cropRect.height()) / 500f;
        switch (tool) {
            case ARROW: return new ArrowOp(x, y, x, y, drawColor, scale);
            case INK: return new InkOp(x, y, drawColor, scale);
            case BOX: return new BoxOp(x, y, x, y, drawColor, scale);
            case REDACT: return new RedactOp(x, y, x, y);
            case PIXELATE: return new PixelateOp(x, y, x, y, createSnapshot());
            case CROP: return new CropOp(x, y, x, y);
            default: return null;
        }
    }

    private Bitmap createSnapshot() {
        int w = image.getWidth(), h = image.getHeight();
        float scale = Math.min(1f, 96f / Math.max(w, h));
        int sw = Math.max(1, Math.round(w * scale)), sh = Math.max(1, Math.round(h * scale));
        Bitmap snap = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(snap);
        c.scale(sw / (float) w, sh / (float) h);
        drawArtwork(c);
        return snap;
    }

    private void addOp(Op op) {
        while (ops.size() > undoPos) ops.remove(ops.size() - 1);
        ops.add(op);
        undoPos++;
        if (onChange != null) onChange.run();
    }

    abstract static class Op {
        abstract void draw(Canvas c, Bitmap img);
        void update(float x, float y) {}
    }

    static class ArrowOp extends Op {
        float x1, y1, x2, y2;
        int color;
        final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float scale;

        ArrowOp(float x1, float y1, float x2, float y2, int color, float scale) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2; this.color = color; this.scale = scale;
            linePaint.setColor(color);
            linePaint.setStrokeWidth(Math.max(2, 5 * scale));
            linePaint.setStyle(Paint.Style.STROKE);
            headPaint.setColor(color);
            headPaint.setStyle(Paint.Style.FILL);
        }

        void update(float x, float y) { x2 = x; y2 = y; }

        void draw(Canvas c, Bitmap img) {
            float dx = x2 - x1, dy = y2 - y1;
            float dist = (float) Math.hypot(dx, dy);
            if (dist < 1) return;
            c.drawLine(x1, y1, x2, y2, linePaint);
            double ang = Math.atan2(dy, dx);
            float len = Math.min(dist * .75f, Math.max(8, 25 * scale)), spread = 0.48f;
            float ax1 = (float) (x2 - len * Math.cos(ang - spread));
            float ay1 = (float) (y2 - len * Math.sin(ang - spread));
            float ax2 = (float) (x2 - len * Math.cos(ang + spread));
            float ay2 = (float) (y2 - len * Math.sin(ang + spread));
            Path p = new Path();
            p.moveTo(x2, y2);
            p.lineTo(ax1, ay1);
            p.lineTo(ax2, ay2);
            p.close();
            c.drawPath(p, headPaint);
        }
    }

    static class InkOp extends Op {
        final Path path = new Path();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        InkOp(float x, float y, int color, float scale) {
            path.moveTo(x, y);
            paint.setColor(color);
            paint.setStrokeWidth(Math.max(2, 4 * scale));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        void update(float x, float y) { path.lineTo(x, y); }
        void draw(Canvas c, Bitmap img) { c.drawPath(path, paint); }
    }

    static class BoxOp extends Op {
        float x1, y1, x2, y2;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BoxOp(float x1, float y1, float x2, float y2, int color, float scale) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
            paint.setColor(color);
            paint.setStrokeWidth(Math.max(2, 4 * scale));
            paint.setStyle(Paint.Style.STROKE);
        }

        void update(float x, float y) { x2 = x; y2 = y; }

        void draw(Canvas c, Bitmap img) {
            RectF r = new RectF(x1, y1, x2, y2);
            r.sort();
            c.drawRect(r, paint);
        }
    }

    static class RedactOp extends Op {
        float x1, y1, x2, y2;
        final Paint paint = new Paint();

        RedactOp(float x1, float y1, float x2, float y2) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
            paint.setColor(Color.BLACK);
            paint.setStyle(Paint.Style.FILL);
        }

        void update(float x, float y) { x2 = x; y2 = y; }

        void draw(Canvas c, Bitmap img) {
            RectF r = new RectF(x1, y1, x2, y2);
            r.sort();
            c.drawRect(r, paint);
        }
    }

    static class PixelateOp extends Op {
        float x1, y1, x2, y2;
        final Bitmap snapshot;
        final Paint paint = new Paint();

        PixelateOp(float x1, float y1, float x2, float y2, Bitmap snapshot) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
            this.snapshot = snapshot;
            paint.setFilterBitmap(false);
        }

        void update(float x, float y) { x2 = x; y2 = y; }

        void draw(Canvas c, Bitmap img) {
            if (snapshot == null) return;
            RectF r = new RectF(x1, y1, x2, y2);
            r.sort();
            if (r.width() < 1 || r.height() < 1) return;
            c.save();
            c.clipRect(r);
            c.drawBitmap(snapshot, null, new Rect(0, 0, img.getWidth(), img.getHeight()), paint);
            c.restore();
        }
    }

    static class TextOp extends Op {
        float x, y;
        String text;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        TextOp(float x, float y, String text, int color, RectF bounds) {
            this.x = x; this.y = y; this.text = text;
            paint.setColor(color);
            paint.setTextSize(Math.max(10, Math.min(bounds.width(), bounds.height()) / 18f));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            float width = paint.measureText(text);
            if (width > bounds.width()) paint.setTextSize(paint.getTextSize() * bounds.width() / width);
            this.x = Math.max(bounds.left, Math.min(x, bounds.right - paint.measureText(text)));
            this.y = Math.max(bounds.top - paint.ascent(), Math.min(y, bounds.bottom - paint.descent()));
            paint.setShadowLayer(2f, 0, 1, 0x90000000);
        }

        void draw(Canvas c, Bitmap img) { c.drawText(text, x, y, paint); }
    }

    static class CropOp extends Op {
        float x1, y1, x2, y2;
        final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint dimPaint = new Paint();

        CropOp(float x1, float y1, float x2, float y2) {
            this.x1 = x1; this.y1 = y1; this.x2 = x2; this.y2 = y2;
            strokePaint.setColor(Color.WHITE);
            strokePaint.setStrokeWidth(3);
            strokePaint.setStyle(Paint.Style.STROKE);
            dimPaint.setColor(0x88000000);
            dimPaint.setStyle(Paint.Style.FILL);
        }

        void update(float x, float y) { x2 = x; y2 = y; }

        void draw(Canvas c, Bitmap img) {
            RectF r = new RectF(x1, y1, x2, y2);
            r.sort();
            c.drawRect(0, 0, img.getWidth(), r.top, dimPaint);
            c.drawRect(0, r.bottom, img.getWidth(), img.getHeight(), dimPaint);
            c.drawRect(0, r.top, r.left, r.bottom, dimPaint);
            c.drawRect(r.right, r.top, img.getWidth(), r.bottom, dimPaint);
            c.drawRect(r, strokePaint);
        }
    }
}
