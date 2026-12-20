package dev.sotkai.island;

import android.content.res.ColorStateList;
import android.view.MotionEvent;
import android.widget.SeekBar;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** A drag belongs to the visible track (seek) or session (volume) that started it. */
@android.annotation.SuppressLint("ViewConstructor")
final class MediaSlider extends SeekBar implements SeekBar.OnSeekBarChangeListener {
    private final Panel panel;
    private final IntSupplier revision;
    private final IntConsumer preview, commit;
    private int binding, original, startBinding;
    private boolean tracking, cancelling, touched;

    MediaSlider(Panel panel, String label, int max, IntSupplier revision,
                IntConsumer preview, IntConsumer commit) {
        super(panel.ui.c);
        this.panel = panel;
        this.revision = revision;
        this.preview = preview;
        this.commit = commit;
        setContentDescription(label);
        setMax(max);
        setProgressTintList(ColorStateList.valueOf(panel.look.accent));
        setThumbTintList(ColorStateList.valueOf(panel.look.accent));
        setProgressBackgroundTintList(ColorStateList.valueOf(panel.look.stroke));
        setSplitTrack(false);
        setOnSeekBarChangeListener(this);
        bind();
    }

    void bind() { binding = revision.getAsInt(); }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            original = getProgress();
            startBinding = binding;
            touched = true;
        }
        // Android calls onStopTrackingTouch on cancellation too, including when
        // a ScrollView intercepts a vertical scroll across a slider.
        cancelling = action == MotionEvent.ACTION_CANCEL;
        boolean handled = super.dispatchTouchEvent(event);
        if (cancelling || action == MotionEvent.ACTION_UP || !handled) touched = false;
        cancelling = false;
        return handled;
    }

    @Override public void onStartTrackingTouch(SeekBar bar) {
        if (!touched) {
            original = getProgress();
            startBinding = binding;
        }
        tracking = true;
        panel.interacting = true;
    }

    @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
        if (!user || cancelling) return;
        if (tracking) {
            if (preview != null && startBinding == revision.getAsInt()) preview.accept(value);
        } else if (binding == revision.getAsInt()) {
            // Keyboard and accessibility actions do not start a touch gesture.
            commit.accept(value);
        }
    }

    @Override public void onStopTrackingTouch(SeekBar bar) {
        if (!tracking) return;
        tracking = false;
        panel.interacting = false;
        if (cancelling || startBinding != revision.getAsInt()) {
            setProgress(original);
            panel.tick();
        } else commit.accept(getProgress());
    }

    @Override protected void onDetachedFromWindow() {
        if (tracking) {
            panel.interacting = false;
            tracking = false;
        }
        touched = false;
        super.onDetachedFromWindow();
    }
}
