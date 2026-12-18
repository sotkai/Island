package dev.sotkai.island;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One callback per active session so a second player taking over is detected immediately. */
final class Player {
    private final Context c;
    private final MediaSessionManager sessions;
    private final ComponentName component;
    private final Runnable changed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<MediaSession.Token, MediaController> players = new HashMap<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener observer = this::reconcile;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onSessionDestroyed() { reload(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { choose(); }
        @Override public void onPlaybackStateChanged(PlaybackState state) { choose(); }
        @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info) { changed.run(); }
    };

    private MediaController active;
    private boolean listening;
    private PlaybackState state;
    private MediaMetadata metadata;
    String title = "", artist = "";
    Bitmap art;
    long duration;
    boolean playing;

    Player(Context context, Runnable onChange) {
        c = context.getApplicationContext();
        sessions = c.getSystemService(MediaSessionManager.class);
        component = new ComponentName(c, IslandListener.class);
        changed = onChange;
    }

    void connect(boolean enabled) {
        if (!enabled || !Access.listener(c)) {
            disconnect();
            return;
        }
        try {
            if (!listening) sessions.addOnActiveSessionsChangedListener(observer, component, main);
            listening = true;
            reload();
        } catch (SecurityException denied) {
            disconnect();
        }
    }

    private void reload() {
        if (!listening) return;
        try {
            reconcile(sessions.getActiveSessions(component));
        } catch (SecurityException revoked) {
            disconnect();
        }
    }

    private void reconcile(List<MediaController> now) {
        if (!listening || now == null) return;
        Map<MediaSession.Token, MediaController> replacement = new HashMap<>();
        for (MediaController controller : now) {
            MediaSession.Token token = controller.getSessionToken();
            MediaController known = players.remove(token);
            if (known == null) controller.registerCallback(callback, main);
            replacement.put(token, known == null ? controller : known);
        }
        for (MediaController old : players.values()) old.unregisterCallback(callback);
        players.clear();
        players.putAll(replacement);
        choose();
    }

    void disconnect() {
        if (listening) {
            try { sessions.removeOnActiveSessionsChangedListener(observer); }
            catch (SecurityException ignored) { }
        }
        listening = false;
        for (MediaController entry : players.values()) entry.unregisterCallback(callback);
        players.clear();
        if (active != null) choose();
    }

    boolean present() { return active != null; }

    private static int rank(PlaybackState playback) {
        if (playback == null) return 0;
        return switch (playback.getState()) {
            case PlaybackState.STATE_PLAYING, PlaybackState.STATE_FAST_FORWARDING,
                    PlaybackState.STATE_REWINDING -> 3;
            case PlaybackState.STATE_CONNECTING, PlaybackState.STATE_BUFFERING -> 2;
            case PlaybackState.STATE_PAUSED -> 1;
            case PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
                    PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> 2;
            case PlaybackState.STATE_NONE, PlaybackState.STATE_STOPPED, PlaybackState.STATE_ERROR -> 0;
            default -> 0;
        };
    }

    private void choose() {
        MediaController winner = null;
        PlaybackState selected = null;
        for (MediaController player : players.values()) {
            PlaybackState s = player.getPlaybackState();
            if (rank(s) == 0) continue;
            if (rank(s) > rank(selected) || (selected != null &&
                    rank(s) == rank(selected) && s.getLastPositionUpdateTime() > selected.getLastPositionUpdateTime())) {
                selected = s;
                winner = player;
            }
        }
        MediaMetadata m = winner == null ? null : winner.getMetadata();
        boolean refresh = winner != active || m != metadata;
        active = winner;
        state = selected;
        playing = rank(state) >= 2;
        if (refresh) {
            metadata = m;
            String app = winner == null ? "" : Access.label(c, winner.getPackageName());
            MediaDescription description = m == null ? null : m.getDescription();
            title = text(description == null ? null : description.getTitle(), app);
            artist = text(description == null ? null : description.getSubtitle(), app);
            art = description == null ? null : description.getIconBitmap();
            duration = m == null ? 0 : Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
        }
        changed.run();
    }

    private static String text(CharSequence value, String fallback) {
        return TextUtils.isEmpty(value) ? fallback : value.toString();
    }

    long position() {
        if (state == null) return 0;
        long value = state.getPosition();
        if (state.getState() == PlaybackState.STATE_PLAYING && state.getLastPositionUpdateTime() > 0) {
            value += (long) ((SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime())
                    * (double) state.getPlaybackSpeed());
        }
        return Math.max(0, duration > 0 ? Math.min(duration, value) : value);
    }

    boolean supports(long action) { return state != null && (state.getActions() & action) != 0; }

    void toggle() {
        control(t -> { if (playing) t.pause(); else t.play(); });
    }

    void previous() { control(MediaController.TransportControls::skipToPrevious); }
    void next() { control(MediaController.TransportControls::skipToNext); }
    void seek(long value) { control(t -> t.seekTo(value)); }

    private void control(java.util.function.Consumer<MediaController.TransportControls> fn) {
        if (active == null) return;
        try { fn.accept(active.getTransportControls()); }
        catch (RuntimeException e) { reload(); }
    }

    void open() {
        if (active == null) return;
        PendingIntent intent = active.getSessionActivity();
        if (Access.send(c, intent)) return;
        if (!Access.launch(c, c.getPackageManager().getLaunchIntentForPackage(active.getPackageName()))) {
            Ui.toast(c, "Плеер не предоставил ссылку на приложение");
        }
    }

    int volume() {
        MediaController.PlaybackInfo info = active == null ? null : active.getPlaybackInfo();
        if (info != null && info.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE) {
            return info.getCurrentVolume() * 100 / Math.max(1, info.getMaxVolume());
        }
        AudioManager audio = c.getSystemService(AudioManager.class);
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100
                / Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
    }

    void volume(int percent) {
        try {
            MediaController.PlaybackInfo info = active == null ? null : active.getPlaybackInfo();
            if (info != null && info.getPlaybackType() == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE) {
                active.setVolumeTo(Math.round(percent * info.getMaxVolume() / 100f), 0);
                return;
            }
            AudioManager audio = c.getSystemService(AudioManager.class);
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * percent / 100f), 0);
        } catch (SecurityException blocked) {
            Ui.toast(c, "Система ограничила изменение громкости");
        }
    }
}
