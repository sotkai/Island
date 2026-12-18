package dev.sotkai.island;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.ByteBuffer;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class MarkupTest {

    private <T> T runOnMain(java.util.concurrent.Callable<T> action) {
        FutureTask<T> task = new FutureTask<>(action);
        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(task);
            return task.get();
        } catch (Throwable t) {
            throw new AssertionError("Операция на главном потоке не выполнена", t);
        }
    }

    private MarkupCanvas createCanvas(int viewWidth, int viewHeight) {
        return runOnMain(() -> {
            MarkupCanvas c = new MarkupCanvas(InstrumentationRegistry.getInstrumentation().getTargetContext());
            c.measure(View.MeasureSpec.makeMeasureSpec(viewWidth, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewHeight, View.MeasureSpec.EXACTLY));
            c.layout(0, 0, viewWidth, viewHeight);
            return c;
        });
    }

    private Bitmap createTestBitmap(int w, int h, int color) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        return b;
    }

    private MotionEvent touch(int action, float x, float y) {
        return MotionEvent.obtain(0, 0, action, x, y, 0);
    }

    private void touch(MarkupCanvas canvas, int action, float x, float y) {
        MotionEvent event = touch(action, x, y);
        try { canvas.onTouchEvent(event); }
        finally { event.recycle(); }
    }

    @Test
    public void reversedCropUndoRedoExportDimensions() {
        MarkupCanvas canvas = createCanvas(800, 800);

        runOnMain(() -> {
            Bitmap img = createTestBitmap(400, 300, Color.WHITE);
            canvas.setImage(img);
            canvas.tool(MarkupCanvas.CROP);

            touch(canvas, MotionEvent.ACTION_DOWN, 600, 600);
            touch(canvas, MotionEvent.ACTION_MOVE, 200, 200);
            touch(canvas, MotionEvent.ACTION_UP, 200, 200);

            Bitmap cropped = canvas.exportBitmap();
            assertNotNull("Обрезанное изображение экспортировано", cropped);
            assertEquals(200, cropped.getWidth());
            assertEquals(200, cropped.getHeight());

            int cropW = cropped.getWidth(), cropH = cropped.getHeight();

            assertTrue("Операция обрезки в истории", canvas.canUndo());
            canvas.undo();
            assertFalse("История пуста после отмены", canvas.canUndo());

            Bitmap restored = canvas.exportBitmap();
            assertEquals("Ширина восстановлена", 400, restored.getWidth());
            assertEquals("Высота восстановлена", 300, restored.getHeight());

            assertTrue("Обрезку можно повторить", canvas.canRedo());
            canvas.redo();
            assertFalse("Нет операций для повтора", canvas.canRedo());

            Bitmap redone = canvas.exportBitmap();
            assertEquals("Ширина после повтора", cropW, redone.getWidth());
            assertEquals("Высота после повтора", cropH, redone.getHeight());

            return null;
        });
    }

    @Test
    public void cancellationDoesNotCommit() {
        MarkupCanvas canvas = createCanvas(500, 500);

        runOnMain(() -> {
            Bitmap img = createTestBitmap(250, 250, Color.CYAN);
            canvas.setImage(img);
            canvas.tool(MarkupCanvas.BOX);
            canvas.color(Color.BLACK);

            assertFalse("Нет операций до рисования", canvas.canUndo());

            touch(canvas, MotionEvent.ACTION_DOWN, 100, 100);
            touch(canvas, MotionEvent.ACTION_MOVE, 200, 200);
            touch(canvas, MotionEvent.ACTION_CANCEL, 200, 200);

            assertFalse("Отмененная операция не сохранена", canvas.canUndo());

            return null;
        });
    }

    @Test
    public void editAfterCrop() {
        MarkupCanvas canvas = createCanvas(600, 600);

        runOnMain(() -> {
            Bitmap img = createTestBitmap(300, 300, Color.WHITE);
            canvas.setImage(img);

            canvas.tool(MarkupCanvas.CROP);
            touch(canvas, MotionEvent.ACTION_DOWN, 200, 200);
            touch(canvas, MotionEvent.ACTION_UP, 400, 400);

            assertTrue("Обрезка выполнена", canvas.canUndo());

            canvas.tool(MarkupCanvas.ARROW);
            canvas.color(Color.BLUE);
            touch(canvas, MotionEvent.ACTION_DOWN, 250, 250);
            touch(canvas, MotionEvent.ACTION_UP, 350, 350);

            assertTrue("Стрелка добавлена после обрезки", canvas.canUndo());
            canvas.undo();
            assertTrue("Обрезка все еще в истории", canvas.canUndo());

            Bitmap exported = canvas.exportBitmap();
            assertNotNull("Экспорт после обрезки и редактирования", exported);
            assertTrue("Размер соответствует обрезке", exported.getWidth() < 300);

            return null;
        });
    }

    @Test
    public void maskingOpaqueUnderPixelation() {
        MarkupCanvas canvas = createCanvas(500, 500);

        runOnMain(() -> {
            Bitmap img = createTestBitmap(250, 250, 0xFFFFFFFF);
            for (int y = 40; y < 70; y++) {
                for (int x = 40; x < 70; x++) {
                    img.setPixel(x, y, Color.rgb((x * 7) % 256, (y * 11) % 256, 128));
                }
            }
            canvas.setImage(img);

            canvas.tool(MarkupCanvas.REDACT);
            touch(canvas, MotionEvent.ACTION_DOWN, 100, 100);
            touch(canvas, MotionEvent.ACTION_UP, 200, 200);

            canvas.tool(MarkupCanvas.PIXELATE);
            touch(canvas, MotionEvent.ACTION_DOWN, 100, 100);
            touch(canvas, MotionEvent.ACTION_UP, 200, 200);

            Bitmap exported = canvas.exportBitmap();
            assertNotNull("Экспорт с редакцией под пикселизацией", exported);

            for (int y = 54; y < 96; y++) {
                for (int x = 54; x < 96; x++) {
                    assertEquals(Color.BLACK, exported.getPixel(x, y));
                }
            }

            return null;
        });
    }

    @Test
    public void textInsertion() {
        MarkupCanvas canvas = createCanvas(600, 600);
        AtomicBoolean textRequested = new AtomicBoolean(false);

        runOnMain(() -> {
            Bitmap img = createTestBitmap(300, 300, Color.WHITE);
            canvas.setImage(img);
            canvas.tool(MarkupCanvas.TEXT);
            canvas.color(Color.RED);

            canvas.requestText = () -> textRequested.set(true);

            touch(canvas, MotionEvent.ACTION_DOWN, 300, 300);
            touch(canvas, MotionEvent.ACTION_UP, 300, 300);

            assertTrue("Запрошен текстовый ввод", textRequested.get());
            assertFalse("Операция не добавлена до ввода текста", canvas.canUndo());

            canvas.insertText("Тест");

            assertTrue("Текст добавлен в историю", canvas.canUndo());

            Bitmap exported = canvas.exportBitmap();
            assertNotNull("Экспорт с текстом", exported);

            int nonWhiteCount = 0;
            for (int y = 100; y < 200; y++) {
                for (int x = 100; x < 200; x++) {
                    if (exported.getPixel(x, y) != Color.WHITE) nonWhiteCount++;
                }
            }
            assertTrue("Текст отрисован на изображении", nonWhiteCount > 50);

            return null;
        });
    }

    @Test
    public void letterboxingInteraction() {
        MarkupCanvas canvas = createCanvas(1200, 1200);

        runOnMain(() -> {
            Bitmap img = createTestBitmap(100, 200, Color.YELLOW);
            canvas.setImage(img);
            canvas.tool(MarkupCanvas.INK);
            canvas.color(Color.BLACK);

            assertFalse(canvas.onTouchEvent(touch(MotionEvent.ACTION_DOWN, 100, 600)));
            assertFalse(canvas.canUndo());
            touch(canvas, MotionEvent.ACTION_DOWN, 600, 600);
            touch(canvas, MotionEvent.ACTION_MOVE, 650, 700);
            touch(canvas, MotionEvent.ACTION_UP, 650, 700);

            assertTrue("Операция зарегистрирована с letterbox", canvas.canUndo());

            Bitmap exported = canvas.exportBitmap();
            assertNotNull("Экспорт при letterbox", exported);
            assertEquals("Размер не изменился", 100, exported.getWidth());
            assertEquals("Размер не изменился", 200, exported.getHeight());

            return null;
        });
    }

    @Test
    public void captureUnpackNormalStride() {
        int w = 120, h = 80;
        int rowStride = w * 4;
        ByteBuffer buf = ByteBuffer.allocateDirect(rowStride * h);

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                rgba(buf, (x * 2) % 256, (y * 3) % 256, 100);
            }
        }
        buf.flip();

        Bitmap result = CaptureService.unpack(buf, w, h, rowStride, 4);
        assertNotNull("Распаковка с обычным stride", result);
        assertEquals("Ширина совпадает", w, result.getWidth());
        assertEquals("Высота совпадает", h, result.getHeight());

        int pixel = result.getPixel(60, 40);
        assertEquals("Данные пикселя корректны", Color.argb(255, 120, 120, 100), pixel);
    }

    @Test
    public void captureUnpackPaddedRowStride() {
        int w = 93, h = 50;
        int rowStride = 400;
        ByteBuffer buf = ByteBuffer.allocateDirect(rowStride * h);

        for (int y = 0; y < h; y++) {
            buf.position(y * rowStride);
            for (int x = 0; x < w; x++) {
                rgba(buf, x % 256, y % 256, 150);
            }
        }
        buf.position(0);

        Bitmap result = CaptureService.unpack(buf, w, h, rowStride, 4);
        assertNotNull("Распаковка с padding в stride", result);
        assertEquals("Ширина", w, result.getWidth());
        assertEquals("Высота", h, result.getHeight());

        int pixel = result.getPixel(50, 25);
        assertEquals("Пиксель учитывает padding", Color.argb(255, 50, 25, 150), pixel);
    }

    @Test
    public void captureUnpackLastRowMissingPadding() {
        int w = 75, h = 60;
        int rowStride = 320;
        int bufferSize = rowStride * (h - 1) + w * 4;
        ByteBuffer buf = ByteBuffer.allocateDirect(bufferSize);

        for (int y = 0; y < h; y++) {
            int rowOffset = (y < h - 1) ? y * rowStride : rowStride * (h - 1);
            for (int x = 0; x < w; x++) {
                buf.position(rowOffset + x * 4);
                rgba(buf, 200, x % 256, y % 256);
            }
        }
        buf.position(0);

        Bitmap result = CaptureService.unpack(buf, w, h, rowStride, 4);
        assertNotNull("Распаковка без padding в последней строке", result);
        assertEquals("Ширина", w, result.getWidth());
        assertEquals("Высота", h, result.getHeight());

        int lastPixel = result.getPixel(74, 59);
        assertEquals("Последняя строка корректна", Color.argb(255, 200, 74, 59), lastPixel);
        assertEquals(Color.rgb(200, 0, 0), result.getPixel(0, 0));
    }

    @Test public void invalidPlaneIsRejected() {
        assertNull(CaptureService.unpack(ByteBuffer.allocate(32), 2, 2, 8, 3));
        assertNull(CaptureService.unpack(ByteBuffer.allocate(15), 2, 2, 8, 4));
        assertNull(CaptureService.unpack(ByteBuffer.allocate(16), 2, 2, 6, 4));
    }

    private static void rgba(ByteBuffer buf, int r, int g, int b) {
        buf.put((byte) r).put((byte) g).put((byte) b).put((byte) 255);
    }
}
