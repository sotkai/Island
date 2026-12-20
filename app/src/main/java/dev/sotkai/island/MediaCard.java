package dev.sotkai.island;

import android.media.session.PlaybackState;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import static dev.sotkai.island.Ui.*;

/** Fixed-size controls. A session update changes values without replacing any touch targets. */
final class MediaCard {
    private final Panel panel;
    private final Player player;
    private final TextView title, artist, elapsed, total;
    private final ImageView previous, next, play, volumeKey;
    private final TrackCover cover;
    private final AlbumWave wave;
    private final MediaSlider seek, volume;
    private int displayed = -1, session = -1, volumeRevision = -1;

    MediaCard(Panel panel) {
        this.panel = panel;
        player = panel.s.player;
        Ui ui = panel.ui;
        Look look = panel.look;
        LinearLayout card = ui.col();
        card.setBackground(ui.box(look.card, 20));
        ui.pad(card, 12, 12, 12, 6);
        LinearLayout song = ui.row();
        cover = new TrackCover(ui, look, 54, player.art);
        song.addView(cover, ui.lp(54, 54));
        ui.space(song, 12);
        LinearLayout description = ui.col();
        title = ui.line("", 15, look.ink, true);
        artist = ui.line("", 12, look.sub, false);
        description.addView(title);
        ui.space(description, 3);
        description.addView(artist);
        song.addView(description, ui.weight(FIT));
        ui.space(song, 10);
        wave = new AlbumWave(ui.c, look, player.art, player.playing, panel.p.has(Prefs.ART_TINT));
        song.addView(wave, ui.lp(20, 22));
        ui.tap(song, this::open);
        card.addView(song);

        LinearLayout timeline = ui.row();
        elapsed = ui.line("", 11, look.sub, false);
        total = ui.line("", 11, look.sub, false);
        for (TextView time : new TextView[]{elapsed, total}) {
            time.setFontFeatureSettings("tnum");
            time.setMinWidth(ui.dp(34));
            time.setMaxWidth(ui.dp(64));
        }
        total.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        seek = new MediaSlider(panel, "Перемотка", 1000, () -> player.trackRevision,
                value -> Ui.update(elapsed, TimeText.display(position(value), false)),
                value -> {
                    if (seekable()) player.seek(position(value));
                });
        timeline.addView(elapsed);
        timeline.addView(seek, ui.weight(40));
        timeline.addView(total);
        card.addView(timeline);

        LinearLayout controls = ui.row();
        controls.setGravity(Gravity.CENTER);
        volume = new MediaSlider(panel, "Громкость", 100, () -> player.sessionRevision, null, player::volume);
        volumeKey = ui.key(R.drawable.ic_volume_2, "Громкость", look.sub, CLEAR, 20, 44, () -> {
            panel.state.volumeVisible = !panel.state.volumeVisible;
            toggleVolume();
            updateVolume();
            panel.host.resize();
        });
        toggleVolume();
        previous = ui.key(R.drawable.ic_skip_back, "Предыдущий трек", look.ink, CLEAR, 20, 42,
                () -> { if (sameSession()) player.previous(); });
        play = ui.key(R.drawable.ic_play, "Воспроизвести", look.onAccent, look.accent, 20, 46,
                () -> { if (sameSession()) player.toggle(); });
        next = ui.key(R.drawable.ic_skip_forward, "Следующий трек", look.ink, CLEAR, 20, 42,
                () -> { if (sameSession()) player.next(); });
        controls.addView(volumeKey);
        controls.addView(new View(ui.c), ui.weight(1));
        controls.addView(previous);
        ui.space(controls, 6);
        controls.addView(play);
        ui.space(controls, 6);
        controls.addView(next);
        controls.addView(new View(ui.c), ui.weight(1));
        controls.addView(ui.key(R.drawable.ic_arrow_up_right, "Открыть плеер", look.sub, CLEAR, 20, 44,
                this::open));
        card.addView(controls);
        card.addView(volume, ui.lp(FILL, 40));
        panel.body.addView(card);
        panel.updates.add(this::tick);
        panel.delay = 1000;
    }

    private boolean sameSession() {
        return player.present() && session == player.sessionRevision;
    }

    private void open() {
        if (!sameSession()) return;
        panel.host.collapse();
        player.open();
    }

    private void toggleVolume() {
        boolean visible = panel.state.volumeVisible;
        volume.setVisibility(visible ? View.VISIBLE : View.GONE);
        volumeKey.setSelected(visible);
        volumeKey.setColorFilter(visible ? panel.look.accent : panel.look.sub);
        volumeRevision = -1;
    }

    private void updateVolume() {
        if (!panel.state.volumeVisible || panel.interacting || !sameSession()
                || volumeRevision == player.volumeRevision) return;
        volumeRevision = player.volumeRevision;
        volume.setProgress(player.volume());
    }

    private long position(int value) {
        return Math.round(player.duration * (value / 1000.0));
    }

    private boolean seekable() {
        return player.duration > 0 && player.supports(PlaybackState.ACTION_SEEK_TO);
    }

    private static void enable(View button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : .35f);
    }

    private void tick() {
        if (panel.interacting || !player.present()) return;
        if (displayed != player.revision) {
            displayed = player.revision;
            session = player.sessionRevision;
            Ui.update(title, player.title);
            Ui.update(artist, player.artist);
            cover.bind(player.art);
            wave.bind(player.art, player.playing);
            play.setImageResource(player.playing ? R.drawable.ic_pause : R.drawable.ic_play);
            play.setContentDescription(player.playing ? "Пауза" : "Воспроизвести");
            enable(previous, player.supports(PlaybackState.ACTION_SKIP_TO_PREVIOUS));
            enable(next, player.supports(PlaybackState.ACTION_SKIP_TO_NEXT));
            seek.bind();
            volume.bind();
            seek.setEnabled(seekable());
            if (seek.getThumb() != null) seek.getThumb().setAlpha(seekable() ? 255 : 0);
            Ui.update(total, player.duration > 0 ? TimeText.display(player.duration, false) : "—:—");
        }
        long position = player.position();
        Ui.update(elapsed, TimeText.display(position, false));
        seek.setProgress(player.duration > 0 ? (int) (position * 1000.0 / player.duration) : 0);
        updateVolume();
    }
}
