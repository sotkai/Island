package dev.sotkai.island;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import static dev.sotkai.island.Ui.*;

final class LensSetup {
    private final MainActivity a;
    private final Ui ui;
    private final Prefs p;
    private final Dialog dialog;
    private final FrameLayout previewContainer;
    private final LinearLayout controls;
    private final FrameLayout root;
    private LinearLayout adjustments;
    private int mode, offsetDp, gapDp, scenario;
    private TextView info;
    private Control vertical, spacing;
    private CameraArea area;

    static void open(MainActivity a) {
        if (a.lensSetup == null) a.lensSetup = new LensSetup(a);
        a.lensSetup.show();
    }

    private LensSetup(MainActivity a) {
        this.a = a;
        ui = a.ui;
        p = a.p;
        mode = p.lensMode();
        offsetDp = p.number(Prefs.LENS_Y, 0);
        gapDp = p.number(Prefs.LENS_GAP, 32);

        dialog = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
        dialog.setOnDismissListener(unused -> {
            if (a.lensSetup == this) a.lensSetup = null;
        });
        root = new FrameLayout(a);
        root.setBackgroundColor(BG);
        previewContainer = new FrameLayout(a);
        FrameLayout hero = new FrameLayout(a);
        hero.addView(new Vista(a, false), ui.at(FILL, FILL, Gravity.CENTER));
        hero.addView(previewContainer, ui.at(FILL, FILL, Gravity.TOP));
        controls = ui.col();
        FrameLayout controlsWrapper = new FrameLayout(a);
        FrameLayout.LayoutParams form = ui.at(FILL, FIT, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        controlsWrapper.addView(controls, form);
        ScrollView scroll = ui.scroll(controlsWrapper);
        LinearLayout content = ui.col();
        content.addView(hero, ui.lp(FILL, 164));
        content.addView(scroll, new LinearLayout.LayoutParams(FILL, 0, 1));
        root.addView(content, ui.at(FILL, FILL, Gravity.CENTER));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            StatusBars.inset(scroll, insets, true);
            scroll.setPadding(scroll.getPaddingLeft(), 0, scroll.getPaddingRight(), scroll.getPaddingBottom());
            root.post(this::layout);
            return insets;
        });
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) layout();
        });
        ui.pad(controls, 20, 18, 20, 12);
        buildControls();
        dialog.setContentView(root);
    }

    void close() { dialog.dismiss(); }

    private void show() {
        Window w = dialog.getWindow();
        StatusBars.layout(w);
        dialog.show();
        w.setLayout(FILL, FILL);
        StatusBars.configure(w, true);
        root.post(this::layout);
    }

    private void layout() {
        if (!dialog.isShowing() || root.getWidth() == 0) return;
        area = CameraArea.read(a, a.getWindowManager(), root);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) controls.getLayoutParams();
        params.width = Math.min(ui.dp(520), Math.max(1, root.getWidth() - area.safe.left -
                (area.width - area.safe.right)));
        controls.setLayoutParams(params);
        View hero = (View) previewContainer.getParent();
        LinearLayout.LayoutParams heroParams = (LinearLayout.LayoutParams) hero.getLayoutParams();
        heroParams.height = Math.min(Math.max(ui.dp(164), area.safe.top + ui.dp(75)),
                Math.max(ui.dp(72), Math.round(root.getHeight() * .35f)));
        hero.setLayoutParams(heroParams);
        updatePreview();
    }

    private void buildControls() {
        controls.removeAllViews();
        LinearLayout heading = ui.row();
        heading.addView(ui.text("Камера и остров", 23, WHITE, true), ui.weight(FIT));
        heading.addView(ui.key(R.drawable.ic_x, "Закрыть без сохранения", WHITE, SURFACE,
                19, 42, dialog::dismiss));
        controls.addView(heading);
        ui.space(controls, 14);
        controls.addView(ui.choices(new String[]{"Ниже", "Авто", "По центру"}, mode,
                SURFACE, RAISED, MUTED, LIME, this::onModeChanged));
        ui.space(controls, 12);
        info = ui.text("", 14, MUTED, false);
        controls.addView(info);
        ui.space(controls, 22);
        adjustments = ui.col();
        adjustments.setBackground(ui.box(SURFACE, 20));
        ui.pad(adjustments, 16, 16);
        vertical = new Control("Смещение по вертикали", 16, true);
        ui.space(adjustments, 16);
        spacing = new Control("Зазор для камеры", 60, false);
        controls.addView(adjustments);
        ui.space(controls, 20);
        TextView hints = ui.text("Для открытия нажмите на нижнюю часть острова. Верхний край может перехватывать шторка. Если Android сдвинет остров, он появится под камерой.", 13, QUIET, false);
        controls.addView(hints);
        ui.space(controls, 24);
        LinearLayout actions = ui.row();
        actions.addView(ui.button("Сброс", RAISED, WHITE, this::reset), ui.lp(105, FIT));
        ui.space(actions, 10);
        actions.addView(ui.button("Применить", LIME, INK, this::apply), ui.weight(FIT));
        controls.addView(actions);
        ui.space(controls, 16);
    }

    private void onModeChanged(int newMode) {
        mode = newMode;
        buildControls();
        updatePreview();
    }

    private final class Control implements SeekBar.OnSeekBarChangeListener {
        final TextView label, minus, plus;
        final SeekBar slider;
        final boolean offset;

        Control(String title, int max, boolean offset) {
            this.offset = offset;
            LinearLayout header = ui.row();
            header.addView(ui.line(title, 14, WHITE, true), ui.weight(FIT));
            label = ui.line("", 13, LIME, true);
            header.addView(label);
            adjustments.addView(header);
            ui.space(adjustments, 8);
            LinearLayout row = ui.row();
            slider = new SeekBar(a);
            slider.setContentDescription(title);
            slider.setMax(max);
            slider.setProgressTintList(ColorStateList.valueOf(LIME));
            slider.setThumbTintList(ColorStateList.valueOf(LIME));
            slider.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));
            slider.setOnSeekBarChangeListener(this);
            minus = ui.button("−", RAISED, WHITE, () -> change(slider.getProgress() - 1));
            plus = ui.button("+", RAISED, WHITE, () -> change(slider.getProgress() + 1));
            minus.setContentDescription("Уменьшить · " + title);
            plus.setContentDescription("Увеличить · " + title);
            row.addView(minus, ui.lp(46, 46));
            row.addView(slider, ui.weight(48));
            row.addView(plus, ui.lp(46, 46));
            adjustments.addView(row);
        }

        private void change(int value) {
            if (offset) offsetDp = Look.clamp(value, slider.getMin(), slider.getMax());
            else gapDp = Look.clamp(value, slider.getMin(), slider.getMax());
            updatePreview();
        }

        void set(int min, int value, int display) {
            slider.setMin(min);
            slider.setProgress(value);
            String text = (offset && display > 0 ? "+" : "") + display + " dp";
            label.setText(text);
            minus.setEnabled(value > min);
            plus.setEnabled(value < slider.getMax());
            minus.setAlpha(minus.isEnabled() ? 1 : .4f);
            plus.setAlpha(plus.isEnabled() ? 1 : .4f);
            slider.setEnabled(min < slider.getMax());
        }

        @Override public void onStartTrackingTouch(SeekBar view) {}
        @Override public void onStopTrackingTouch(SeekBar view) {}
        @Override public void onProgressChanged(SeekBar view, int progress, boolean user) {
            if (user) change(progress);
        }
    }

    @android.annotation.SuppressLint("RtlHardcoded")
    private void updatePreview() {
        if (area == null) return;
        previewContainer.removeAllViews();
        Look look = new Look(p);
        LensGeometry base = area.lens(mode, 0, 18, look.scale);
        if (base.active) {
            int minOffset = Math.max(-16, -Math.round(base.anchorY() / ui.density));
            int minGap = Look.clamp(Math.round(base.gapPx / ui.density), 18, 60);
            offsetDp = Math.max(minOffset, offsetDp);
            gapDp = Math.max(minGap, gapDp);
            vertical.set(minOffset, offsetDp, offsetDp);
            spacing.set(minGap, gapDp, Math.max(gapDp, Math.round(base.gapPx / ui.density)));
        }
        LensGeometry geom = area.lens(mode, offsetDp, gapDp, look.scale);
        boolean fullWidth = Math.abs(root.getWidth() - area.width) < ui.dp(4);
        boolean active = fullWidth && geom.active;
        int limit = Math.max(1, Math.min(area.safe.width(), root.getWidth()) - ui.dp(20));
        View compact = new Compact(ui, a.s, look, scenario, null, limit, active ? geom : null).view;
        compact.measure(View.MeasureSpec.makeMeasureSpec(limit, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int width = compact.getMeasuredWidth();
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, compact.getMeasuredHeight(),
                Gravity.TOP | Gravity.LEFT);
        params.leftMargin = active ? geom.anchorX(width) : Math.max(0, (root.getWidth() - width) / 2);
        params.topMargin = active ? geom.anchorY() : area.safe.top + ui.dp(6);
        compact.setContentDescription("Показать следующий пример");
        ui.tap(compact, () -> {
            scenario = (scenario + 1) % 3;
            updatePreview();
        });
        previewContainer.addView(compact, params);
        adjustments.setVisibility(active ? View.VISIBLE : View.GONE);
        if (mode == 0) info.setText(R.string.lens_below);
        else if (!fullWidth || area.width >= area.height) {
            info.setText(R.string.lens_portrait);
        } else if (!active) {
            info.setText(area.cutout == null
                    ? "Android не сообщил о вырезе. Если камера посередине, выберите «По центру»."
                    : "Для этого выреза остров разместится ниже, чтобы камера не закрыла текст.");
        } else {
            String position = mode == 1 ? "Камера найдена автоматически." : "Остров выровнен по центру экрана.";
            info.setText(a.getString(R.string.lens_preview, position));
        }
    }

    private void reset() {
        mode = Prefs.defaultLensMode();
        gapDp = 32;
        offsetDp = 0;
        buildControls();
        updatePreview();
    }

    private void apply() {
        p.calibrate(mode, offsetDp, gapDp);
        dialog.dismiss();
        a.rebuild();
    }
}
