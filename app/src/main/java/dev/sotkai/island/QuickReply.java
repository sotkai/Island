package dev.sotkai.island;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import java.util.UUID;

/** A single response capability, held only in memory. It is never transferred in an Intent. */
final class QuickReply {
    static final long TTL_MS = 90_000;
    final String key, pkg;
    final String token = UUID.randomUUID().toString();
    final long expires = SystemClock.elapsedRealtime() + TTL_MS;
    final RemoteInput input;
    final PendingIntent action;
    String recipient;
    private boolean consumed;

    private QuickReply(String k, String p, RemoteInput i, PendingIntent intent) {
        key = k;
        pkg = p;
        input = i;
        action = intent;
    }

    static QuickReply find(String key, String pkg, Notification note) {
        if (Build.VERSION.SDK_INT < 31 || pkg == null || key == null || note == null
                || note.actions == null || note.visibility == Notification.VISIBILITY_SECRET) return null;
        QuickReply match = null;
        for (Notification.Action a : note.actions) {
            if (a == null || a.actionIntent == null || a.getRemoteInputs() == null) continue;
            PendingIntent intent = a.actionIntent;
            if (intent.isImmutable() || intent.isActivity() || !pkg.equals(intent.getCreatorPackage())
                    || !android.os.Process.myUserHandle().equals(intent.getCreatorUserHandle())) continue;
            int semantic = a.getSemanticAction();
            if (semantic != Notification.Action.SEMANTIC_ACTION_REPLY
                    && semantic != Notification.Action.SEMANTIC_ACTION_NONE) continue;
            for (RemoteInput text : a.getRemoteInputs()) {
                if (text == null || !text.getAllowFreeFormInput() || text.getResultKey().isEmpty()) continue;
                if (match != null) return null;
                match = new QuickReply(key, pkg, text, intent);
            }
        }
        return match;
    }

    boolean valid(Signals s) {
        return !consumed && s.reply == this && s.unlocked() && SystemClock.elapsedRealtime() < expires
                && s.prefs.has(Prefs.ON) && s.prefs.has(Prefs.MESSAGES) && s.prefs.has(Prefs.PREVIEWS)
                && !s.prefs.list(Prefs.MUTED).contains(pkg) && Access.listener(s.c);
    }

    boolean send(Context context, String text) {
        Signals s = Signals.get(context);
        if (text.isEmpty() || text.length() > 1000 || !valid(s)) return false;
        consumed = true;
        s.reply = null;
        try {
            Intent answer = new Intent();
            Bundle results = new Bundle();
            results.putCharSequence(input.getResultKey(), text);
            RemoteInput.addResultsToIntent(new RemoteInput[]{input}, answer, results);
            if (Build.VERSION.SDK_INT >= 28) {
                RemoteInput.setResultsSource(answer, RemoteInput.SOURCE_FREE_FORM_INPUT);
            }
            action.send(context, 0, answer);
            return true;
        } catch (PendingIntent.CanceledException | RuntimeException unavailable) {
            return false;
        }
    }
}
