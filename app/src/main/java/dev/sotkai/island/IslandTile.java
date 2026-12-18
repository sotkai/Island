package dev.sotkai.island;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public final class IslandTile extends TileService {
    static void update(Context c) {
        try { requestListeningState(c, new ComponentName(c, IslandTile.class)); }
        catch (RuntimeException unavailable) {
            // A missing or restarting System UI must not interrupt service startup or cleanup.
        }
    }

    @Override public void onStartListening() {
        super.onStartListening();
        showState();
    }

    private void showState() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean on = new Prefs(this).has(Prefs.ON) && Settings.canDrawOverlays(this);
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        if (Build.VERSION.SDK_INT >= 29) tile.setSubtitle(on ? "Включён" : "Выключен");
        tile.updateTile();
    }

    @Override public void onClick() {
        super.onClick();
        if (isLocked()) unlockAndRun(this::toggle);
        else toggle();
    }

    // The PendingIntent overload exists only from API 34. The legacy call is version-gated below.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    @SuppressWarnings("deprecation")
    private void toggle() {
        if (!Settings.canDrawOverlays(this)) {
            android.content.Intent open = MainActivity.intent(this, -1);
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(PendingIntent.getActivity(this, 80, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            } else startActivityAndCollapse(open);
        } else if (new Prefs(this).has(Prefs.ON)) IslandService.disable(this);
        else IslandService.enable(this);
        showState();
    }
}
