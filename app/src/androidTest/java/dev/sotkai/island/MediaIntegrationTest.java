package dev.sotkai.island;

import static org.junit.Assert.*;
import static org.junit.Assume.*;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class MediaIntegrationTest {
    private Context context;
    private Instrumentation instrumentation;
    private MediaSession session;
    private MediaSession second;
    private Player player;
    private Signals signals;
    private Panel panel;
    private Handler mainHandler;
    private final String title = "Island · " + java.util.UUID.randomUUID();
    private static final long ACTIONS = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE |
            PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS |
            PlaybackState.ACTION_SEEK_TO;
    private final AtomicBoolean playing = new AtomicBoolean();
    private final AtomicInteger updates = new AtomicInteger();
    private final AtomicBoolean next = new AtomicBoolean();
    private final AtomicBoolean previous = new AtomicBoolean();
    private final AtomicReference<Long> sought = new AtomicReference<>();

    @Before public void setUp() throws Exception {
        instrumentation = InstrumentationRegistry.getInstrumentation();
        context = instrumentation.getTargetContext();
        mainHandler = new Handler(Looper.getMainLooper());
        assumeTrue("Enable the listener on a test emulator first", Access.listener(context));
        runOnMain(() -> {
            session = new MediaSession(context, "IslandTestSession");
            Bitmap art = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
            art.eraseColor(0xff4287ab);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Исполнитель теста")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000)
                    .putBitmap(MediaMetadata.METADATA_KEY_ART, art).build());
            session.setCallback(new MediaSession.Callback() {
                @Override public void onPlay() { state(true, 10_000); }
                @Override public void onPause() { state(false, 20_000); }
                @Override public void onSkipToNext() { next.set(true); }
                @Override public void onSkipToPrevious() { previous.set(true); }
                @Override public void onSeekTo(long pos) { sought.set(pos); state(false, pos); }
            }, mainHandler);
            state(true, 10_000);
            session.setActive(true);
            player = new Player(context, updates::incrementAndGet);
            player.connect(true);
        });
        await("own session", () -> title.equals(player.title) && player.playing);
    }

    private void state(boolean play, long position) {
        playing.set(play);
        session.setPlaybackState(new PlaybackState.Builder()
                .setState(play ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        position, play ? 1f : 0f)
                .setActions(ACTIONS).build());
    }

    @After public void tearDown() throws Exception {
        runOnMain(() -> {
            if (player != null) player.disconnect();
            if (signals != null) signals.player.disconnect();
            if (second != null) {
                second.setActive(false);
                second.release();
            }
            if (session != null) {
                session.setActive(false);
                session.release();
            }
        });
    }

    @Test public void artworkPositionAndDisconnect() throws Exception {
        runOnMain(() -> {
            assertTrue(player.present());
            assertEquals(title, player.title);
            assertEquals("Исполнитель теста", player.artist);
            assertEquals(180_000, player.duration);
            assertNotNull(player.art);
            assertEquals(32, player.art.getWidth());
            assertTrue(player.position() >= 10_000);
            assertTrue(player.position() <= player.duration);
            player.disconnect();
            assertFalse(player.present());
            assertFalse(player.playing);
            assertNull(player.art);
            assertTrue(player.title.isEmpty());
        });
    }

    @Test public void positionBurstsDoNotInvalidateViewsButPlaybackChangesDo() throws Exception {
        AtomicInteger original = new AtomicInteger();
        runOnMain(() -> {
            original.set(player.revision);
            updates.set(0);
            for (int i = 1; i <= 8; i++) state(true, 10_000L * i);
        });
        await("last position sample", () -> player.position() >= 80_000);
        runOnMain(() -> {
            assertEquals(original.get(), player.revision);
            assertEquals(0, updates.get());
            state(false, 81_000);
        });
        await("pause changes button", () -> !player.playing);
        runOnMain(() -> {
            assertEquals(original.get() + 1, player.revision);
            assertEquals(1, updates.get());
            state(false, 66_000);
        });
        await("seek while paused", () -> player.position() == 66_000);
        runOnMain(() -> {
            assertEquals(original.get() + 1, player.revision);
            assertEquals(2, updates.get());
        });
    }

    @Test public void identicalReparcelledMetadataDoesNotRebuildButtons() throws Exception {
        AtomicInteger original = new AtomicInteger();
        runOnMain(() -> {
            original.set(player.revision);
            for (int i = 0; i < 4; i++) {
                Bitmap art = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
                art.eraseColor(0xff4287ab);
                session.setMetadata(new MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, "Исполнитель теста")
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000)
                        .putBitmap(MediaMetadata.METADATA_KEY_ART, art).build());
            }
            state(true, 94_000);
        });
        await("metadata callbacks before state", () -> player.position() >= 94_000);
        runOnMain(() -> {
            assertEquals(original.get(), player.revision);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title + " 2").build());
        });
        await("new title", () -> (title + " 2").equals(player.title));
        runOnMain(() -> assertEquals(original.get() + 1, player.revision));
    }

    @Test public void oldPlayersPositionCannotStealFocusFromNewPlayback() throws Exception {
        String other = title + " • второй плеер";
        runOnMain(() -> {
            second = new MediaSession(context, "IslandOtherSession");
            second.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, other).build());
            second.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 1_000, 1f)
                    .setActions(ACTIONS).build());
            second.setActive(true);
        });
        await("new player", () -> other.equals(player.title));
        AtomicInteger stable = new AtomicInteger();
        runOnMain(() -> {
            stable.set(player.revision);
            for (int i = 0; i < 8; i++) state(true, 30_000 + i * 300L);
            second.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 71_000, 1f)
                    .setActions(ACTIONS).build());
        });
        await("second still active", () -> other.equals(player.title) && player.position() >= 71_000);
        runOnMain(() -> {
            assertEquals(stable.get(), player.revision);
            second.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PAUSED, 72_000, 0f)
                    .setActions(ACTIONS).build());
        });
        await("first player resumed", () -> title.equals(player.title));
    }

    @Test public void transportCommandsReachTheSession() throws Exception {
        transport(PlaybackState.ACTION_PAUSE, player::toggle);
        await("pause", () -> !playing.get() && !player.playing && player.position() == 20_000);
        transport(PlaybackState.ACTION_PLAY, player::toggle);
        await("play", () -> playing.get() && player.playing);
        transport(PlaybackState.ACTION_SKIP_TO_NEXT, player::next);
        await("next", next::get);
        transport(PlaybackState.ACTION_SKIP_TO_PREVIOUS, player::previous);
        await("previous", previous::get);
        transport(PlaybackState.ACTION_SEEK_TO, () -> player.seek(45_000));
        await("seek", () -> Long.valueOf(45_000).equals(sought.get()) && player.position() == 45_000);
    }

    private static View find(View root, String label) {
        if (label.contentEquals(root.getContentDescription() == null ? "" : root.getContentDescription()))
            return root;
        if (root instanceof TextView text && label.contentEquals(text.getText())) return root;
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) {
            View child = find(group.getChildAt(i), label);
            if (child != null) return child;
        }
        return null;
    }

    private void buildPanel() throws Exception {
        runOnMain(() -> {
            signals = new Signals(context.getApplicationContext());
            signals.player.connect(true);
        });
        await("card owns the fixture", () -> title.equals(signals.player.title));
        runOnMain(() -> {
            Ui ui = new Ui(context);
            panel = new Panel(ui, new Look(signals.prefs), new Panel.State(Panel.HOME),
                    signals, new Panel.Host() {
                        @Override public void collapse() {}
                        @Override public void refresh() { fail("unexpected refresh"); }
                        @Override public void resize() {}
                        @Override public void action(int type, int value) {}
                    });
            panel.view.measure(View.MeasureSpec.makeMeasureSpec(ui.dp(360), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(ui.dp(720), View.MeasureSpec.AT_MOST));
            panel.view.layout(0, 0, panel.view.getMeasuredWidth(), panel.view.getMeasuredHeight());
            assertNotNull(find(panel.view, title));
        });
    }

    @Test public void pauseAndNewTrackRetainTheSameCardControlsAndOpenVolume() throws Exception {
        buildPanel();
        AtomicReference<View> play = new AtomicReference<>(), seek = new AtomicReference<>(), text = new AtomicReference<>();
        AtomicReference<Compact> small = new AtomicReference<>();
        AtomicReference<View> cover = new AtomicReference<>();
        runOnMain(() -> {
            play.set(find(panel.view, "Пауза"));
            seek.set(find(panel.view, "Перемотка"));
            text.set(find(panel.view, title));
            assertNotNull(play.get());
            assertNotNull(seek.get());
            find(panel.view, "Громкость").performClick();
            assertTrue(panel.state.volumeVisible);
            small.set(new Compact(panel.ui, signals, panel.look, Compact.LIVE, null,
                    panel.ui.dp(365), null, Compact.MUSIC));
            cover.set(((ViewGroup) small.get().view.getChildAt(0)).getChildAt(0));
            assertTrue(cover.get() instanceof TrackCover);
            state(false, 43_000);
        });
        await("pause the fixture", () -> !signals.player.playing);
        runOnMain(() -> {
            panel.tick();
            assertSame(play.get(), find(panel.view, "Воспроизвести"));
            assertTrue(panel.matches(panel.state));
            assertTrue(panel.state.volumeVisible);
            assertNotNull(find(panel.view, "00:43"));
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title + " · эфир").build());
        });
        await("switch to live stream", () -> signals.player.duration == 0);
        runOnMain(() -> {
            small.get().tick();
            assertTrue(small.get().matches(Compact.MUSIC, null));
            assertSame(cover.get(), ((ViewGroup) small.get().view.getChildAt(0)).getChildAt(0));
            panel.tick();
            assertSame(text.get(), find(panel.view, title + " · эфир"));
            assertSame(seek.get(), find(panel.view, "Перемотка"));
            assertFalse(seek.get().isEnabled());
            assertTrue(panel.matches(panel.state));
            assertTrue(panel.state.volumeVisible);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title + " 2")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 240_000).build());
        });
        await("seekable song", () -> signals.player.duration == 240_000);
        runOnMain(() -> {
            panel.tick();
            assertSame(text.get(), find(panel.view, title + " 2"));
            assertTrue(seek.get().isEnabled());
            assertNotNull(find(panel.view, "04:00"));
            assertTrue(panel.matches(panel.state));
            signals.player.disconnect();
            assertFalse(panel.matches(panel.state));
        });
    }

    private static void slide(View seek, int action, float x) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, seek.getWidth() * x, seek.getHeight() / 2f, 0);
        try { seek.dispatchTouchEvent(e); } finally { e.recycle(); }
    }

    @Test public void cancelDuringSeekNeverSendsTheCommand() throws Exception {
        buildPanel();
        runOnMain(() -> {
            MediaSlider seek = (MediaSlider) find(panel.view, "Перемотка");
            slide(seek, MotionEvent.ACTION_DOWN, .2f);
            slide(seek, MotionEvent.ACTION_MOVE, .75f);
            assertTrue(panel.interacting);
            assertTrue(seek.getProgress() > 600);
            slide(seek, MotionEvent.ACTION_CANCEL, .75f);
            assertFalse(panel.interacting);
            assertTrue(seek.getProgress() < 300);
            state(false, 54_000);
        });
        await("cancel processed", () -> !signals.player.playing);
        runOnMain(() -> {
            assertNull(sought.get());
            assertEquals(54_000, signals.player.position());
        });
    }

    @Test public void changingTrackWhileSeekingCannotSeekTheNextSong() throws Exception {
        buildPanel();
        runOnMain(() -> {
            View seek = find(panel.view, "Перемотка");
            slide(seek, MotionEvent.ACTION_DOWN, .2f);
            slide(seek, MotionEvent.ACTION_MOVE, .8f);
            assertTrue(panel.interacting);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title + "B")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 500_000).build());
        });
        await("track change", () -> signals.player.duration == 500_000);
        runOnMain(() -> {
            panel.tick();
            assertNotNull(find(panel.view, title));
            slide(find(panel.view, "Перемотка"), MotionEvent.ACTION_UP, .8f);
            assertFalse(panel.interacting);
            assertNotNull(find(panel.view, title + "B"));
            state(false, 25_000);
        });
        await("second song position", () -> !signals.player.playing);
        runOnMain(() -> {
            assertNull(sought.get());
            assertEquals(25_000, signals.player.position());
            View seek = find(panel.view, "Перемотка");
            slide(seek, MotionEvent.ACTION_DOWN, .2f);
            slide(seek, MotionEvent.ACTION_MOVE, .5f);
            assertNotNull(find(panel.view, "04:10"));
            slide(seek, MotionEvent.ACTION_UP, .5f);
        });
        await("valid release", () -> Long.valueOf(250_000).equals(sought.get()));
    }

    @Test public void equalTitlesAndLengthsDoNotConfuseTrackOrQueueIdentity() throws Exception {
        AtomicInteger version = new AtomicInteger();
        runOnMain(() -> {
            version.set(player.trackRevision);
            session.setMetadata(new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "second-item")
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Исполнитель теста")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000).build());
        });
        await("new media id", () -> player.trackRevision > version.get());
        runOnMain(() -> {
            version.set(player.trackRevision);
            session.setPlaybackState(new PlaybackState.Builder()
                    .setState(PlaybackState.STATE_PLAYING, 11_000, 1f)
                    .setActiveQueueItemId(49).setActions(ACTIONS).build());
        });
        await("new queue id", () -> player.trackRevision > version.get());
    }

    @Test public void accessibilityCanSeekWithoutARecordedTouch() throws Exception {
        buildPanel();
        runOnMain(() -> {
            View seek = find(panel.view, "Перемотка");
            android.os.Bundle args = new android.os.Bundle();
            args.putFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 500);
            assertTrue(seek.performAccessibilityAction(
                    android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),
                    args));
            assertFalse(panel.interacting);
        });
        await("accessible seek", () -> Long.valueOf(90_000).equals(sought.get()));
    }

    private void transport(long command, Runnable action) throws Exception {
        runOnMain(() -> {
            // Even on a non-sterile emulator, never control a session outside this test.
            assertEquals(title, player.title);
            assertTrue(player.supports(command));
            action.run();
        });
    }

    private void await(String description, BooleanSupplier ready) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 10_000;
        AtomicBoolean result = new AtomicBoolean();
        do {
            runOnMain(() -> result.set(ready.getAsBoolean()));
            if (result.get()) return;
            SystemClock.sleep(60);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Timeout waiting for " + description);
    }

    private void runOnMain(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(action, null);
        mainHandler.post(task);
        task.get(10, TimeUnit.SECONDS);
    }
}
