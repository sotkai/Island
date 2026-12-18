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
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class MediaIntegrationTest {
    private Context context;
    private Instrumentation instrumentation;
    private MediaSession session;
    private Player player;
    private Handler mainHandler;
    private final String title = "Island · " + java.util.UUID.randomUUID();
    private static final long ACTIONS = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE |
            PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS |
            PlaybackState.ACTION_SEEK_TO;
    private final AtomicBoolean playing = new AtomicBoolean();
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
            player = new Player(context, () -> {});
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
