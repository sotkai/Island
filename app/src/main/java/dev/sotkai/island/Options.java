package dev.sotkai.island;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import static dev.sotkai.island.Ui.*;

class Options {
    final Dashboard page;
    final MainActivity a;
    final Prefs p;
    final Ui ui;
    final LinearLayout body;

    Options(Dashboard page) {
        this.page = page;
        a = page.a;
        p = page.p;
        ui = page.ui;
        body = page.body;
    }

    void link(LinearLayout group, int icon, String name, String description, Runnable action) {
        row(group, icon, name, description, ui.icon(R.drawable.ic_chevron_right, QUIET), action);
    }

    void toggle(LinearLayout group, int icon, String name, String detail, String key) {
        toggle(group, icon, name, detail, p.has(key), () -> {
            p.set(key, !p.has(key));
            a.rebuild();
        });
    }

    @SuppressWarnings("deprecation")
    void toggle(LinearLayout group, int icon, String name, String detail, boolean active, Runnable action) {
        Switch check = new Switch(a);
        check.setClickable(false);
        check.setFocusable(false);
        check.setChecked(active);
        check.setTrackTintList(ColorStateList.valueOf(active ? 0xff759f46 : 0xff52555e));
        check.setThumbTintList(ColorStateList.valueOf(active ? LIME : 0xffe7e9ee));
        row(group, icon, name, detail, check, action);
    }

    private void row(LinearLayout group, int icon, String name, String detail, View right, Runnable action) {
        if (group.getChildCount() > 0) ui.rule(group, icon == 0 ? 16 : 49, LINE);
        LinearLayout row = ui.row();
        ui.click(row, CLEAR, 15, action);
        ui.pad(row, 16, 12);
        row.setMinimumHeight(ui.dp(55));
        if (icon != 0) {
            row.addView(ui.icon(icon, MUTED), ui.lp(20, 20));
            ui.space(row, 13);
        }
        LinearLayout text = ui.col();
        text.addView(ui.text(name, 15, WHITE, true));
        if (detail != null && !detail.isEmpty()) {
            ui.space(text, 4);
            text.addView(ui.text(detail, 12.5f, MUTED, false));
        }
        row.addView(text, ui.weight(FIT));
        ui.space(row, 10);
        if (right instanceof ImageView) row.addView(right, ui.lp(18, 18));
        else row.addView(right, ui.lp(FIT, FIT));
        group.addView(row, ui.lp(FILL, FIT));
    }

    void caption(String message) {
        TextView hint = ui.text(message, 12.5f, MUTED, false);
        ui.pad(hint, 5, 8);
        body.addView(hint);
    }

    void segment(LinearLayout parent, String title, String[] names, int active,
                 java.util.function.IntConsumer change) {
        TextView label = ui.line(title, 14, MUTED, true);
        ui.pad(label, 3, 10);
        parent.addView(label);
        parent.addView(ui.choices(names, active, SURFACE, RAISED, MUTED, LIME, change));
    }
}
