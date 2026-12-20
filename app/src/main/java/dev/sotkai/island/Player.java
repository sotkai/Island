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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One callback per active session so a second player taking over is detected immediately. */
final class Player {
    private final Context c;
    private final MediaSessionManager sessions;
    private final ComponentName component;
    private final Runnable changed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<MediaSession.Token, Session> players = new LinkedHashMap<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener observer = this::reconcile;

    /** Keep the data Android just sent. Re-querying every session here can block the UI thread. */
    private final class Session extends MediaController.Callback {
        final MediaController controller;
        final MediaSession.Token token;
        PlaybackState playback;
        MediaMetadata track;
        String label;
        long lastRankChange;

        Session(MediaController controller) {
            this.controller = controller;
            token = controller.getSessionToken();
            controller.registerCallback(this, main);
            try {
                playback = controller.getPlaybackState();
                lastRankChange = playback == null ? 0 : playback.getLastPositionUpdateTime();
                track = controller.getMetadata();
            } catch (SecurityException denied) {
                release();
                throw denied;
            }
        }

        boolean current() { return players.get(token) == this; }
        void release() { controller.unregisterCallback(this); }

        @Override public void onSessionDestroyed() {
            if (!current()) return;
            players.remove(token);
            release();
            choose();
        }
        @Override public void onMetadataChanged(MediaMetadata metadata) {
            if (!current()) return;
            track = metadata;
            if (active == controller) choose();
        }
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            if (!current()) return;
            if (rank(state) != rank(playback))
                lastRankChange = state == null ? 0 : state.getLastPositionUpdateTime();
            playback = state;
            choose();
        }
        @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info) {
            if (!current() || active != controller) return;
            volumeRevision++;
            changed.run();
        }
    }

    private MediaController active;
    private boolean listening;
    private PlaybackState state;
    private MediaMetadata metadata;
    private String mediaId;
    String title = "", artist = "";
    Bitmap art;
    long duration;
    boolean playing;
    int revision, volumeRevision, sessionRevision, trackRevision;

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
            if (listening) return;
            sessions.addOnActiveSessionsChangedListener(observer, component, main);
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
        Map<MediaSession.Token, Session> replacement = new LinkedHashMap<>();
        for (MediaController controller : now) {
            MediaSession.Token token = controller.getSessionToken();
            if (replacement.containsKey(token)) continue;
            Session known = players.get(token);
            try {
                replacement.put(token, known == null ? new Session(controller) : known);
            } catch (SecurityException denied) {
                for (Session item : replacement.values()) if (!item.current()) item.release();
                disconnect();
                return;
            }
        }
        for (Session old : players.values()) if (!replacement.containsKey(old.token)) old.release();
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
        for (Session entry : players.values()) entry.release();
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
        Session winner = null;
        PlaybackState selected = null;
        for (Session player : players.values()) {
            PlaybackState s = player.playback;
            if (rank(s) == 0) continue;
            // Two active players must not alternate on every position heartbeat.
            if (rank(s) > rank(selected) || (winner != null && rank(s) == rank(selected)
                    && player.lastRankChange > winner.lastRankChange)) {
                selected = s;
                winner = player;
            }
        }
        MediaMetadata m = winner == null ? null : winner.track;
        MediaController next = winner == null ? null : winner.controller;
        boolean buttonsChanged = (state == null ? 0 : state.getActions())
                != (selected == null ? 0 : selected.getActions());
        boolean refresh = next != active || m != metadata;
        boolean rebuild = next != active || playing != (rank(selected) >= 2) || buttonsChanged;
        boolean seekWhilePaused = !playing && selected != null && state != null
                && selected.getPosition() != state.getPosition();
        boolean trackChanged = next != active;
        if (trackChanged) {
            sessionRevision++;
            volumeRevision++;
        } else if (state != null && selected != null
                && state.getActiveQueueItemId() != selected.getActiveQueueItemId()) {
            trackChanged = true;
        }
        active = next;
        state = selected;
        playing = rank(state) >= 2;
        if (refresh) {
            metadata = m;
            if (winner != null && winner.label == null) winner.label = Access.label(c, next.getPackageName());
            String app = winner == null ? "" : winner.label;
            MediaDescription description = m == null ? null : m.getDescription();
            String newId = description == null ? null : description.getMediaId();
            String newTitle = text(description == null ? null : description.getTitle(), app);
            String newArtist = text(description == null ? null : description.getSubtitle(), app);
            Bitmap cover = description == null ? null : description.getIconBitmap();
            long length = m == null ? 0 : Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
            trackChanged |= !java.util.Objects.equals(mediaId, newId)
                    || !title.equals(newTitle) || !artist.equals(newArtist) || duration != length;
            boolean artworkChanged = !sameCover(art, cover);
            rebuild |= artworkChanged;
            mediaId = newId;
            title = newTitle;
            artist = newArtist;
            if (artworkChanged) art = cover;
            duration = length;
        }
        if (trackChanged) {
            trackRevision++;
            rebuild = true;
        }
        // The clock already reads the position every second, including after a seek.
        if (rebuild) revision++;
        if (rebuild || seekWhilePaused) changed.run();
    }

    private static boolean sameCover(Bitmap a, Bitmap b) {
        if (a == b) return true;
        if (a == null || b == null || a.isRecycled() || b.isRecycled()
                || a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()
                || a.getConfig() == Bitmap.Config.HARDWARE || b.getConfig() == Bitmap.Config.HARDWARE)
            return false;
        // A session can parcel a new bitmap of the same cover on every status update.
        // Bound the comparison even for very large images.
        for (int i = 0; i < 8; i++) {
            int y = (2 * i + 1) * a.getHeight() / 16;
            for (int j = 0; j < 8; j++) {
                int x = (2 * j + 1) * a.getWidth() / 16;
                if (a.getPixel(x, y) != b.getPixel(x, y)) return false;
            }
        }
        return true;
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
