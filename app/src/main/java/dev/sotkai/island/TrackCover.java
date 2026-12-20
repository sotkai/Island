package dev.sotkai.island;

import android.graphics.Bitmap;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

/** Holds its size and clipping when late artwork arrives or a session loses its cover. */
@android.annotation.SuppressLint("ViewConstructor")
final class TrackCover extends ImageView {
    private final int padding, tint;
    private boolean bound;
    private Bitmap current;

    TrackCover(Ui ui, Look look, int size, Bitmap artwork) {
        super(ui.c);
        padding = ui.dp(size / 5f);
        tint = look.accent;
        setBackground(ui.box(look.stroke, size * .28f));
        setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        setClipToOutline(true);
        bind(artwork);
    }

    void bind(Bitmap artwork) {
        if (artwork != null && artwork.isRecycled()) artwork = null;
        if (bound && current == artwork) return;
        bound = true;
        current = artwork;
        if (current != null) {
            clearColorFilter();
            setPadding(0, 0, 0, 0);
            setScaleType(ScaleType.CENTER_CROP);
            setImageBitmap(current);
        } else {
            setImageResource(R.drawable.ic_music_2);
            setColorFilter(tint);
            setScaleType(ScaleType.FIT_CENTER);
            setPadding(padding, padding, padding, padding);
        }
    }
}
