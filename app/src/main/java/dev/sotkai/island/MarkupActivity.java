package dev.sotkai.island;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

import static dev.sotkai.island.Ui.*;

public final class MarkupActivity extends Activity {
    private static final int PICK_IMAGE = 1001, SAVE_IMAGE = 1002;
    private static final String TRANSFER = "frame";
    private static final int[] TOOLS = {R.drawable.ic_arrow_up_right, R.drawable.ic_pen_line,
            R.drawable.ic_square_square, R.drawable.ic_square, R.drawable.ic_grid_3x3, R.drawable.ic_type,
            R.drawable.ic_crop};
    private static final String[] NAMES = {"Стрелка", "Перо", "Рамка", "Закрасить", "Мозаика", "Текст", "Обрезка"};
    private static final String[] TIPS = {"Проведите к нужной точке", "Рисуйте пальцем", "Обведите область",
            "Закройте личные данные чёрным", "Для секретных данных используйте заливку",
            "Коснитесь места для подписи", "Выделите область, которую хотите оставить"};
    private static final int[] COLORS = {0xffff4c53, 0xffffa44b, 0xffb9f468, 0xff53dcff,
            0xff9084ff, 0xffffffff, 0xff101114};

    // One in-process handoff. Never marshal an entire screenshot through a Binder transaction.
    private static Bitmap pending;
    private static String transferId;
    private Ui ui;
    private MarkupCanvas canvas;
    private ImageView undoButton, redoButton;
    private LinearLayout toolBar, colorBar;
    private TextView hint;
    private int activeColor = COLORS[0];
    private boolean modified, ready, exporting;

    static void edit(Activity caller, Bitmap image) {
        String id = UUID.randomUUID().toString();
        transferId = id;
        pending = image;
        Apps.MAIN.postDelayed(() -> {
            if (id.equals(transferId)) { pending = null; transferId = null; }
        }, 30_000);
        if (!Access.launch(caller, new Intent(caller, MarkupActivity.class).putExtra(TRANSFER, id))) {
            pending = null;
            transferId = null;
            toast(caller, "Не удалось открыть редактор");
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new Ui(this);
        StatusBars.layout(getWindow());
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::close);

        canvas = new MarkupCanvas(this);
        canvas.setBackgroundColor(0xff06070a);
        canvas.setContentDescription("Изображение");
        canvas.onChange = () -> { modified = true; updateUndoRedo(); };
        canvas.requestText = this::requestText;
        LinearLayout root = ui.col();
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            StatusBars.inset(v, insets, Signals.get(this).prefs.has(Prefs.HIDE_STATUS_BAR));
            return insets;
        });
        root.addView(buildTopBar(), ui.lp(FILL, FIT));
        root.addView(canvas, new LinearLayout.LayoutParams(FILL, 0, 1));
        hint = ui.text("", 12.5f, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        ui.pad(hint, 12, 8);
        root.addView(hint, ui.lp(FILL, FIT));
        toolBar = ui.row();
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        toolBar.setGravity(Gravity.CENTER);
        scroll.addView(toolBar, ui.at(FIT, FIT, Gravity.CENTER_VERTICAL));
        root.addView(scroll, ui.lp(FILL, FIT));
        colorBar = ui.row();
        colorBar.setGravity(Gravity.CENTER);
        ui.pad(colorBar, 10, 4);
        root.addView(colorBar, ui.lp(FILL, FIT));
        LinearLayout actions = ui.row();
        ui.pad(actions, 12, 6, 12, 10);
        actions.addView(ui.key(R.drawable.ic_copy, "Копировать", WHITE, RAISED, 21, 46,
                () -> export(null, true)));
        ui.space(actions, 10);
        actions.addView(ui.key(R.drawable.ic_share_2, "Поделиться", WHITE, RAISED, 21, 46,
                () -> export(null, false)));
        ui.space(actions, 10);
        actions.addView(ui.button("Сохранить PNG", LIME, INK, this::save), ui.weight(FIT));
        root.addView(actions, ui.lp(FILL, FIT));
        setContentView(root);
        selectTool(MarkupCanvas.ARROW);
        selectColor(activeColor);
        updateUndoRedo();

        String id = getIntent().getStringExtra(TRANSFER);
        if (id != null && id.equals(transferId) && pending != null) {
            setImage(pending);
            pending = null;
            transferId = null;
        } else if (id != null || state != null) {
            toast(this, "Снимок больше не доступен. Откройте его заново.");
            finish();
        } else pickImage();
    }

    @Override protected void onStart() {
        super.onStart();
        Signals.get(this).editing = true;
        Signals.get(this).changed();
    }

    @Override protected void onStop() {
        Signals.get(this).editing = false;
        Signals.get(this).changed();
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) StatusBars.configure(getWindow(), Signals.get(this).prefs.has(Prefs.HIDE_STATUS_BAR));
    }

    private void setImage(Bitmap image) {
        if (isFinishing() || isDestroyed()) { image.recycle(); return; }
        canvas.setImage(image);
        ready = true;
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = ui.row();
        ui.pad(bar, 8, 4);
        bar.addView(ui.key(R.drawable.ic_x, "Закрыть", WHITE, CLEAR, 22, 46, this::close));
        ui.space(bar, 6);
        bar.addView(ui.line("Снимок", 18, WHITE, true), ui.weight(FIT));
        undoButton = ui.key(R.drawable.ic_undo_2, "Отменить", WHITE, CLEAR, 22, 46, canvas::undo);
        redoButton = ui.key(R.drawable.ic_redo_2, "Повторить", WHITE, CLEAR, 22, 46, canvas::redo);
        bar.addView(undoButton);
        bar.addView(redoButton);
        return bar;
    }

    private void updateUndoRedo() {
        undoButton.setEnabled(!exporting && canvas.canUndo());
        redoButton.setEnabled(!exporting && canvas.canRedo());
        undoButton.setAlpha(undoButton.isEnabled() ? 1 : .32f);
        redoButton.setAlpha(redoButton.isEnabled() ? 1 : .32f);
    }

    private void selectTool(int tool) {
        canvas.tool(tool);
        toolBar.removeAllViews();
        for (int i = 0; i < TOOLS.length; i++) {
            final int id = i;
            boolean chosen = i == tool;
            ImageView icon = ui.key(TOOLS[i], NAMES[i], chosen ? INK : WHITE,
                    chosen ? LIME : CLEAR, 21, 45, () -> selectTool(id));
            icon.setSelected(chosen);
            icon.setTooltipText(NAMES[i]);
            toolBar.addView(icon);
        }
        String text = NAMES[tool] + " · " + TIPS[tool];
        hint.setText(text);
        colorBar.setVisibility(tool <= MarkupCanvas.BOX || tool == MarkupCanvas.TEXT ? View.VISIBLE : View.GONE);
    }

    private void selectColor(int argb) {
        canvas.color(argb);
        activeColor = argb;
        colorBar.removeAllViews();
        String[] names = {"Красный", "Оранжевый", "Лайм", "Голубой", "Сиреневый", "Белый", "Чёрный"};
        for (int i = 0; i < COLORS.length; i++) {
            int color = COLORS[i];
            FrameLayout key = new FrameLayout(this);
            key.setContentDescription(names[i]);
            key.setSelected(color == activeColor);
            View swatch = new View(this);
            swatch.setBackground(ui.outline(color, 16, color == activeColor ? LIME : LINE));
            key.addView(swatch, ui.at(27, 27, Gravity.CENTER));
            if (color == activeColor) key.addView(ui.icon(R.drawable.ic_check,
                    android.graphics.Color.luminance(color) < .26 ? WHITE : INK), ui.at(17, 17, Gravity.CENTER));
            ui.tap(key, () -> selectColor(color));
            colorBar.addView(key, ui.weight(40));
        }
    }

    private void requestText() {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle("Текст");

        android.widget.EditText input = ui.input("Введите текст", "");
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        FrameLayout container = new FrameLayout(this);
        ui.pad(container, 20, 8, 20, 8);
        container.addView(input);
        builder.setView(container);

        builder.setPositiveButton("Добавить", (d, w) -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) canvas.insertText(text);
        });
        builder.setNegativeButton("Отмена", null);
        builder.show();

        input.requestFocus();
        input.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager imm =
                    getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (imm != null) imm.showSoftInput(input, 0);
        }, 200);
    }

    private void pickImage() {
        document(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*"), PICK_IMAGE);
    }

    private void save() {
        if (!ready || exporting) return;
        document(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/png").putExtra(Intent.EXTRA_TITLE, "Island-" + System.currentTimeMillis()
                        + ".png"), SAVE_IMAGE);
    }

    @SuppressWarnings("deprecation")
    private void document(Intent intent, int code) {
        try { startActivityForResult(intent, code); }
        catch (RuntimeException unavailable) {
            toast(this, "Выбор файла недоступен");
            if (code == PICK_IMAGE) finish();
        }
    }

    @Override @SuppressWarnings("deprecation")
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = data == null ? null : data.getData();
        if (result != RESULT_OK || uri == null || !"content".equals(uri.getScheme())) {
            if (request == PICK_IMAGE) finish();
            return;
        }
        if (request == PICK_IMAGE) loadImage(uri);
        else if (request == SAVE_IMAGE) export(uri, false);
    }

    private void loadImage(Uri uri) {
        Apps.IO.execute(() -> {
            try {
                Bitmap bitmap;
                if (Build.VERSION.SDK_INT >= 28) {
                    android.graphics.ImageDecoder.Source src = android.graphics.ImageDecoder
                            .createSource(getContentResolver(), uri);
                    bitmap = android.graphics.ImageDecoder.decodeBitmap(src, (decoder, info, unused) -> {
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        double scale = Math.min(1, Math.min(6144d / Math.max(w, h),
                                Math.sqrt(5_000_000d / ((long) w * h))));
                        decoder.setTargetSize(Math.max(1, (int) (w * scale)), Math.max(1, (int) (h * scale)));
                        decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                } else {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inJustDecodeBounds = true;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        BitmapFactory.decodeStream(in, null, opts);
                    }
                    opts.inJustDecodeBounds = false;
                    int scale = 1;
                    while (Math.max(opts.outWidth, opts.outHeight) / scale > 6144
                            || (long) (opts.outWidth / scale) * (opts.outHeight / scale) > 5_000_000) {
                        scale *= 2;
                    }
                    opts.inSampleSize = scale;
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        bitmap = BitmapFactory.decodeStream(in, null, opts);
                    }
                }
                if (bitmap == null) throw new java.io.IOException();
                Apps.MAIN.post(() -> setImage(bitmap));
            } catch (Exception | OutOfMemoryError unavailable) {
                Apps.MAIN.post(() -> { toast(this, "Не удалось открыть изображение"); finish(); });
            }
        });
    }

    private void export(Uri destination, boolean copy) {
        if (!ready || exporting) return;
        Bitmap image = canvas.exportBitmap();
        if (image == null) { toast(this, "Недостаточно памяти для экспорта"); return; }
        exporting = true;
        canvas.setEnabled(false);
        updateUndoRedo();
        Apps.IO.execute(() -> {
            try {
                if (destination != null) {
                    try (OutputStream stream = getContentResolver().openOutputStream(destination, "wt")) {
                        if (stream == null || !image.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                            throw new java.io.IOException();
                        }
                    }
                    Apps.MAIN.post(() -> {
                        modified = false;
                        toast(this, "Снимок сохранён");
                    });
                } else {
                    Uri uri = ExportProvider.write(this, image);
                    Apps.MAIN.post(() -> deliver(uri, copy));
                }
            } catch (Exception | OutOfMemoryError unavailable) {
                Apps.MAIN.post(() -> toast(this, "Не удалось сохранить изображение"));
            } finally {
                image.recycle();
                Apps.MAIN.post(() -> {
                    exporting = false;
                    canvas.setEnabled(true);
                    updateUndoRedo();
                });
            }
        });
    }

    private void deliver(Uri uri, boolean copy) {
        if (isFinishing() || isDestroyed() || !hasWindowFocus() || !Signals.get(this).unlocked()) return;
        try {
            ClipData clip = ClipData.newUri(getContentResolver(), "Снимок", uri);
            if (copy) {
                PersistableBundle privacy = new PersistableBundle();
                privacy.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(privacy);
                getSystemService(ClipboardManager.class).setPrimaryClip(clip);
                if (Build.VERSION.SDK_INT < 33) toast(this, "Скопировано");
            } else {
                Intent share = new Intent(Intent.ACTION_SEND).setType("image/png")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                share.setClipData(clip);
                startActivity(Intent.createChooser(share, "Поделиться снимком"));
            }
        } catch (RuntimeException unavailable) {
            toast(this, "Изображение недоступно");
        }
    }

    private void close() {
        if (!modified || !canvas.canUndo()) finish();
        else new AlertDialog.Builder(this).setTitle("Закрыть редактор?")
                .setMessage("Изменения, которые вы не сохранили, будут потеряны.")
                .setNegativeButton("Продолжить", null)
                .setPositiveButton("Закрыть", (dialog, which) -> finish()).show();
    }

    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override @SuppressWarnings("deprecation")
    public void onBackPressed() { close(); }
}
