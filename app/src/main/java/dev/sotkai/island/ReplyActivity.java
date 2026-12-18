package dev.sotkai.island;

import android.app.Activity;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;

public final class ReplyActivity extends Activity implements Signals.Observer {
    private static final String TOKEN = "reply";
    private Signals signals;
    private QuickReply session;
    private EditText input;
    private final Runnable expire = this::finish;

    static Intent create(Context c, QuickReply reply) {
        return new Intent(c, ReplyActivity.class).putExtra(TOKEN, reply.token)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        signals = Signals.get(this);
        session = signals.reply;
        if (session == null || !session.token.equals(getIntent().getStringExtra(TOKEN))
                || !session.valid(signals)) { finish(); return; }
        Apps.MAIN.postDelayed(expire, Math.max(0, session.expires - android.os.SystemClock.elapsedRealtime()));
        Ui ui = new Ui(this);
        LinearLayout root = ui.col();
        root.setBackgroundColor(Ui.BG);
        ui.pad(root, 16, 16);

        root.addView(ui.line(session.recipient, 18, Ui.WHITE, true), ui.lp(Ui.FILL, Ui.FIT));
        ui.space(root, 4);
        root.addView(ui.line(Access.label(this, session.pkg), 13, Ui.MUTED, false),
                ui.lp(Ui.FILL, Ui.FIT));
        ui.space(root, 20);

        input = ui.input("Введите сообщение", "");
        input.setSingleLine(false);
        input.setMaxLines(4);
        input.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1000)});
        input.setSaveEnabled(false);
        input.setFilterTouchesWhenObscured(true);
        root.addView(input, ui.lp(Ui.FILL, Ui.FIT));
        ui.space(root, 16);

        LinearLayout btns = ui.row();
        btns.addView(ui.button("Отмена", Ui.RAISED, Ui.WHITE, this::finish), ui.weight(Ui.FIT));
        ui.space(btns, 12);
        android.widget.TextView send = ui.button("Отправить", Ui.LIME, Ui.INK, this::send);
        send.setFilterTouchesWhenObscured(true);
        btns.addView(send, ui.weight(Ui.FIT));
        root.addView(btns, ui.lp(Ui.FILL, Ui.FIT));

        setContentView(ui.scroll(root));
        getWindow().setLayout(Math.min(ui.dp(440), getResources().getDisplayMetrics().widthPixels - ui.dp(24)),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        input.requestFocus();
        input.postDelayed(() -> {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(input, 0);
        }, 100);
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) { Ui.toast(this, "Введите текст"); return; }
        if (!hasWindowFocus() || !session.send(this, text)) Ui.toast(this, "Ответ уже недоступен");
        else Ui.toast(this, "Ответ передан приложению");
        finish();
    }

    @Override protected void onStart() {
        super.onStart();
        if (isFinishing()) return;
        signals.replying = true;
        signals.observe(this);
        signals.changed();
    }

    @Override public void onData() {
        if (session == null || !session.valid(signals)) finish();
    }

    @Override public void onRemoved(String key) {
        if (session != null && (key == null || session.key.equals(key))) finish();
    }

    @Override protected void onStop() {
        signals.replying = false;
        signals.release(this);
        signals.changed();
        if (!isChangingConfigurations()) finish();
        super.onStop();
    }

    @Override protected void onDestroy() {
        Apps.MAIN.removeCallbacks(expire);
        if (!isChangingConfigurations() && signals.reply == session) signals.reply = null;
        super.onDestroy();
    }
}
