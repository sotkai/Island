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
