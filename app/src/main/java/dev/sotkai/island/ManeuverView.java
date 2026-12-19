package dev.sotkai.island;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

@android.annotation.SuppressLint("ViewConstructor")
final class ManeuverView extends View {
    private final NavigationHint.Turn turn;
    private final int color;
    private final Paint paint;
    private final Path path;

    public ManeuverView(Context c, NavigationHint.Turn turn, int color) {
        super(c);
        this.turn = turn;
        this.color = color;
        this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.paint.setStyle(Paint.Style.STROKE);
        this.paint.setStrokeCap(Paint.Cap.ROUND);
        this.paint.setStrokeJoin(Paint.Join.ROUND);
        this.path = new Path();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = (int) (24 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        float cx = w / 2f;
        float cy = h / 2f;
        float scale = Math.min(w, h) / 24f;

        paint.setColor(color);
        paint.setStrokeWidth(2.4f * scale);

        path.rewind();

        switch (turn) {
            case LEFT:
                drawLeftTurn(path, cx, cy, scale);
                break;
            case RIGHT:
                drawRightTurn(path, cx, cy, scale);
                break;
            case KEEP_LEFT:
                drawKeepLeft(path, cx, cy, scale);
                break;
            case KEEP_RIGHT:
                drawKeepRight(path, cx, cy, scale);
                break;
            case UTURN:
                drawUTurn(path, cx, cy, scale);
                break;
            case ROUNDABOUT:
                drawRoundabout(path, cx, cy, scale);
                break;
            case STRAIGHT:
                drawStraight(path, cx, cy, scale);
                break;
            case UNKNOWN:
            default:
                drawUnknown(path, cx, cy, scale);
                break;
        }

        canvas.drawPath(path, paint);
    }

    private void drawLeftTurn(Path p, float cx, float cy, float s) {
        p.moveTo(cx, cy + 7 * s);
        p.lineTo(cx, cy);
        p.lineTo(cx - 6 * s, cy);
        p.moveTo(cx - 6 * s, cy);
        p.lineTo(cx - 2.5f * s, cy - 3 * s);
        p.moveTo(cx - 6 * s, cy);
        p.lineTo(cx - 2.5f * s, cy + 3 * s);
    }

    private void drawRightTurn(Path p, float cx, float cy, float s) {
        p.moveTo(cx, cy + 7 * s);
        p.lineTo(cx, cy);
        p.lineTo(cx + 6 * s, cy);
        p.moveTo(cx + 6 * s, cy);
        p.lineTo(cx + 2.5f * s, cy - 3 * s);
        p.moveTo(cx + 6 * s, cy);
        p.lineTo(cx + 2.5f * s, cy + 3 * s);
    }

    private void drawKeepLeft(Path p, float cx, float cy, float s) {
        p.moveTo(cx + 2 * s, cy + 7 * s);
        p.lineTo(cx + 2 * s, cy + 2 * s);
        p.lineTo(cx - 4 * s, cy - 4 * s);
        p.moveTo(cx - 4 * s, cy - 4 * s);
        p.lineTo(cx - 1.5f * s, cy - 6 * s);
        p.moveTo(cx - 4 * s, cy - 4 * s);
        p.lineTo(cx, cy - 1.5f * s);
    }

    private void drawKeepRight(Path p, float cx, float cy, float s) {
        p.moveTo(cx - 2 * s, cy + 7 * s);
        p.lineTo(cx - 2 * s, cy + 2 * s);
        p.lineTo(cx + 4 * s, cy - 4 * s);
        p.moveTo(cx + 4 * s, cy - 4 * s);
        p.lineTo(cx + 1.5f * s, cy - 6 * s);
        p.moveTo(cx + 4 * s, cy - 4 * s);
        p.lineTo(cx, cy - 1.5f * s);
    }

    private void drawUTurn(Path p, float cx, float cy, float s) {
        p.moveTo(cx - 3 * s, cy + 7 * s);
        p.lineTo(cx - 3 * s, cy + 1 * s);
        p.arcTo(cx - 3 * s, cy - 5 * s, cx + 3 * s, cy + 1 * s, 180, 180, false);
        p.lineTo(cx + 3 * s, cy + 7 * s);
        p.moveTo(cx + 3 * s, cy + 7 * s);
        p.lineTo(cx, cy + 4 * s);
        p.moveTo(cx + 3 * s, cy + 7 * s);
        p.lineTo(cx + 6 * s, cy + 4 * s);
    }

    private void drawRoundabout(Path p, float cx, float cy, float s) {
        p.addCircle(cx, cy, 4 * s, Path.Direction.CW);
        p.moveTo(cx + 4 * s, cy);
        p.lineTo(cx + 7 * s, cy);
        p.moveTo(cx + 7 * s, cy);
        p.lineTo(cx + 4.5f * s, cy - 2.5f * s);
        p.moveTo(cx + 7 * s, cy);
        p.lineTo(cx + 4.5f * s, cy + 2.5f * s);
    }

    private void drawStraight(Path p, float cx, float cy, float s) {
        p.moveTo(cx, cy + 7 * s);
        p.lineTo(cx, cy - 7 * s);
        p.moveTo(cx, cy - 7 * s);
        p.lineTo(cx - 3 * s, cy - 3.5f * s);
        p.moveTo(cx, cy - 7 * s);
        p.lineTo(cx + 3 * s, cy - 3.5f * s);
    }

    private void drawUnknown(Path p, float cx, float cy, float s) {
        p.moveTo(cx, cy + 9 * s);
        p.cubicTo(cx - 12 * s, cy - 5 * s, cx - 5 * s, cy - 9 * s, cx, cy - 9 * s);
        p.cubicTo(cx + 5 * s, cy - 9 * s, cx + 12 * s, cy - 5 * s, cx, cy + 9 * s);
        p.close();
        p.addCircle(cx, cy - 2 * s, 2 * s, Path.Direction.CW);
    }

    public static String label(NavigationHint.Turn turn) {
        switch (turn) {
            case LEFT:
                return "Поворот налево";
            case RIGHT:
                return "Поворот направо";
            case KEEP_LEFT:
                return "Держитесь левее";
            case KEEP_RIGHT:
                return "Держитесь правее";
            case UTURN:
                return "Разворот";
            case ROUNDABOUT:
                return "Круговое движение";
            case STRAIGHT:
                return "Прямо";
            case UNKNOWN:
            default:
                return "Маршрут";
        }
    }
}
