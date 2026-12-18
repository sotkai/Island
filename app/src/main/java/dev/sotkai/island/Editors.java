package dev.sotkai.island;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static dev.sotkai.island.Ui.*;

final class Editors {
    private final MainActivity a;
    private final Ui ui;
    private final Prefs p;
    private AlertDialog current;

    Editors(MainActivity activity) {
        a = activity;
        ui = a.ui;
        p = a.p;
    }

    void close() {
        if (current != null) current.dismiss();
        current = null;
    }

    private LinearLayout base() {
        LinearLayout form = ui.col();
        ui.pad(form, 22, 12, 22, 4);
        return form;
    }

    private AlertDialog dialog(String title, View form, String confirm, BooleanSupplier save) {
        close();
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(form)
                .setNegativeButton("Отмена", null).setPositiveButton(confirm, null).create();
        current = d;
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (save.getAsBoolean()) {
                d.dismiss();
                a.rebuild();
                a.onData();
            }
        });
        return d;
    }

    void timer() {
        LinearLayout form = base();
        LinearLayout fields = ui.row();
        String[] names = {"Часы", "Мин", "Сек"};
        EditText[] digits = new EditText[3];
        for (int i = 0; i < 3; i++) {
            LinearLayout part = ui.col();
            part.setGravity(Gravity.CENTER);
            part.addView(ui.line(names[i], 13, MUTED, true), ui.lp(FIT, FIT));
            ui.space(part, 6);
            EditText entry = ui.input("00", "");
            entry.setContentDescription(names[i]);
            entry.setGravity(Gravity.CENTER);
            entry.setInputType(InputType.TYPE_CLASS_NUMBER);
            entry.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
            entry.setTextSize(20);
            part.addView(entry, ui.lp(FILL, 58));
            digits[i] = entry;
            if (i != 0) ui.space(fields, 8);
            fields.addView(part, ui.weight(FIT));
        }
        form.addView(fields);
        dialog("Свой таймер", form, "Запустить", () -> {
            int[] values = new int[3];
            try {
                for (int i = 0; i < 3; i++) {
                    String number = digits[i].getText().toString();
                    values[i] = number.isEmpty() ? 0 : Integer.parseInt(number);
                    if (i != 0 && values[i] > 59) {
                        digits[i].setError("От 0 до 59");
                        return false;
                    }
                }
            } catch (NumberFormatException invalid) { return false; }
            long ms = (values[0] * 3600L + values[1] * 60L + values[2]) * 1000;
            if (ms < 1000) { digits[2].setError("Не меньше секунды"); return false; }
            p.data.edit().putLong("lastTimer", ms).apply();
            a.s.timers.write(Timers.TIMER, TimerState.start(ms, a.s.timers.now()));
            a.collapse();
            return true;
        });
    }

    void note(int id) {
        Notes notes = new Notes(p);
        String old = "";
        long[] when = {0};
        boolean found = id == 0;
        for (Notes.Item item : notes.all()) {
            if (item.id == id) {
                old = item.body;
                when[0] = item.reminder;
                found = true;
                break;
            }
        }
        if (!found) { toast(a, "Заметка уже удалена"); return; }
        LinearLayout form = base();
        EditText memo = ui.input("Запишите мысль…", old);
        memo.setMinLines(3);
        memo.setMaxLines(8);
        memo.setGravity(Gravity.START | Gravity.TOP);
        memo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES |
                InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        memo.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        form.addView(memo);
        ui.space(form, 12);
        LinearLayout row = ui.row();
        TextView reminder = ui.button("Напомнить", RAISED, WHITE, () -> {});
        row.addView(reminder, ui.weight(FIT));
        ui.space(row, 8);
        ImageView clear = ui.key(R.drawable.ic_x, "Убрать напоминание", MUTED, RAISED, 18, 44, () -> {});
        row.addView(clear);
        form.addView(row);
        TextView info = ui.text("", 12, MUTED, false);
        ui.pad(info, 0, 7);
        form.addView(info);
        Runnable labels = () -> {
            String title = "Напомнить";
            if (when[0] > 0) title = DateTimeFormatter.ofPattern("d MMMM, HH:mm", new Locale("ru"))
                    .format(Instant.ofEpochMilli(when[0]).atZone(ZoneId.systemDefault()));
            reminder.setText(title);
            clear.setVisibility(when[0] > 0 ? View.VISIBLE : View.GONE);
            String hint = !Alerts.permitted(a) ? "Для уведомлений включите «Сигналы Island» в настройках."
                    : !AlarmReceiver.exact(a) ? "Без доступа к точным будильникам сигнал может опоздать." : "";
            info.setText(hint);
            info.setVisibility(when[0] != 0 && !hint.isEmpty() ? View.VISIBLE : View.GONE);
        };
        labels.run();
        ui.tap(clear, () -> { when[0] = 0; labels.run(); });
        ui.tap(reminder, () -> {
            Calendar date = Calendar.getInstance();
            date.setTimeInMillis(when[0] > 0 ? when[0] : System.currentTimeMillis() + 15 * 60_000L);
            DatePickerDialog day = new DatePickerDialog(a, (v, year, month, dayOfMonth) ->
                    new TimePickerDialog(a, (time, hour, minute) -> {
                        date.set(year, month, dayOfMonth, hour, minute, 0);
                        date.set(Calendar.MILLISECOND, 0);
                        when[0] = date.getTimeInMillis();
                        labels.run();
                    }, date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE), true).show(),
                    date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
            day.getDatePicker().setMinDate(System.currentTimeMillis());
            day.show();
        });
        if (id != 0) {
            ui.space(form, 10);
            form.addView(ui.button("Удалить заметку", CLEAR, RED, () ->
                    new AlertDialog.Builder(a).setTitle("Удалить заметку?")
                            .setMessage("Связанное напоминание тоже будет отменено.")
                            .setPositiveButton("Удалить", (d, which) -> {
                                notes.delete(id);
                                close();
                                a.onData();
                            }).setNegativeButton("Отмена", null).show()));
        }
        dialog(id == 0 ? "Новая заметка" : "Заметка", ui.scroll(form), "Сохранить", () -> {
            String body = memo.getText().toString().trim();
            if (body.isEmpty()) { memo.setError("Введите текст"); return false; }
            if (when[0] > 0 && when[0] <= System.currentTimeMillis()) {
                toast(a, "Выберите время в будущем");
                return false;
            }
            notes.save(id, body, when[0]);
            if (when[0] > 0 && !Alerts.permitted(a)) a.permission(Access.NOTIFY);
            return true;
        });
    }

    void weather() {
        LinearLayout form = base();
        form.addView(ui.text("Погода на главной вкладке острова. Для прогноза Open-Meteo получит название города и его общедоступные координаты. Геолокация телефона не используется.", 14, MUTED, false));
        ui.space(form, 14);
        EditText city = ui.input("Город", p.value(Weather.CITY));
        city.setSingleLine();
        city.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
        form.addView(city);
        TextView status = ui.text("", 13, MUTED, false);
        ui.pad(status, 0, 6);
        form.addView(status);
        if (!p.value(Weather.CITY).isEmpty()) {
            form.addView(ui.button("Отключить погоду", CLEAR, RED, () -> {
                Weather.clear(p);
                close();
                a.rebuild();
                a.onData();
            }));
        }
        AlertDialog d = dialog("Погода", form, "Получить", () -> false);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String query = city.getText().toString().trim();
            if (query.length() < 2) { city.setError("Введите город"); return; }
            status.setText("Запрашиваем погоду…");
            v.setEnabled(false);
            Weather.update(p, query, error -> {
                if (a.isDestroyed() || !d.isShowing()) return;
                v.setEnabled(true);
                if (error != null) status.setText(error);
                else {
                    d.dismiss();
                    a.rebuild();
                    a.onData();
                }
            });
        });
    }

    void greeting() {
        LinearLayout form = base();
        EditText line = ui.input("Привет!", p.value(Prefs.HINT));
        line.setSingleLine();
        line.setFilters(new InputFilter[]{new InputFilter.LengthFilter(44)});
        form.addView(line);
        ui.space(form, 10);
        form.addView(ui.text("Оставьте пустым, чтобы убрать приветствие.", 13, MUTED, false));
        dialog("Своё приветствие", form, "Сохранить", () -> {
            p.set(Prefs.HINT, line.getText().toString().trim());
            return true;
        });
    }

    void color(String key, int currentColor) {
        LinearLayout form = base();
        EditText value = ui.input("#RRGGBB", String.format(Locale.ROOT, "#%06X", 0xffffff & currentColor));
        value.setSingleLine();
        value.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        form.addView(value);
        ui.space(form, 10);
        form.addView(ui.text("Если цвет сливается с фоном, Island выберет контрастный текст.",
                13, MUTED, false));
        dialog(Prefs.BASE.equals(key) ? "Цвет фона" : "Цвет акцента", form, "Применить", () -> {
            String hex = value.getText().toString().trim();
            if (!hex.matches("#?[0-9a-fA-F]{6}")) {
                value.setError("Укажите 6 символов, например #B9F468");
                return false;
            }
            p.set(key, Color.parseColor(hex.startsWith("#") ? hex : "#" + hex));
            if (Prefs.BASE.equals(key) && p.has(Prefs.PHOTO)) Shell.forgetPhoto(p);
            return true;
        });
    }

    void order() {
        reorder(false);
    }

    void widgets() { reorder(true); }

    private void reorder(boolean widgets) {
        List<Integer> sequence = widgets ? Widgets.order(p) : Panel.order(p);
        Set<Integer> visible = Widgets.visible(p);
        int first = widgets ? 0 : 1;
        LinearLayout list = base();
        Runnable fill = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                for (int i = first; i < sequence.size(); i++) {
                    int slot = i;
                    int id = sequence.get(i);
                    LinearLayout row = ui.row();
                    if (widgets) {
                        CheckBox check = new CheckBox(a);
                        check.setChecked(visible.contains(id));
                        check.setContentDescription(Widgets.LABELS[id]);
                        check.setOnClickListener(v -> {
                            if (check.isChecked()) visible.add(id);
                            else if (visible.size() == 1) {
                                check.setChecked(true);
                                Ui.toast(a, "Оставьте хотя бы один блок");
                            } else visible.remove(id);
                        });
                        row.addView(check, ui.lp(42, 46));
                        TextView label = ui.text(Widgets.LABELS[id], 14, WHITE, true);
                        ui.tap(label, check::performClick);
                        row.addView(label, ui.weight(FIT));
                    } else {
                        row.addView(ui.icon(Panel.ICONS[id], LIME), ui.lp(20, 20));
                        ui.space(row, 12);
                        row.addView(ui.line(Panel.LABELS[id], 15, WHITE, true), ui.weight(FIT));
                    }
                    for (int step : new int[]{-1, 1}) {
                        boolean valid = i + step >= first && i + step < sequence.size();
                        ImageView move = ui.key(step == -1 ? R.drawable.ic_arrow_up : R.drawable.ic_arrow_down,
                                step == -1 ? "Выше" : "Ниже", valid ? WHITE : LINE, CLEAR, 18, 44,
                                () -> { Collections.swap(sequence, slot, slot + step); run(); });
                        move.setEnabled(valid);
                        row.addView(move);
                    }
                    list.addView(row);
                }
            }
        };
        fill.run();
        dialog(widgets ? "Блоки главной панели" : "Порядок вкладок", ui.scroll(list), "Сохранить", () -> {
            if (widgets) {
                Widgets.save(p, sequence, visible);
                return true;
            }
            List<String> ids = new ArrayList<>();
            for (int i : sequence) ids.add(String.valueOf(i));
            p.set(Prefs.TABS, String.join(",", ids));
            return true;
        });
    }

    void apps(String key, String title) {
        Set<String> checked = new HashSet<>(p.list(key));
        LinearLayout form = base();
        EditText query = ui.input("Найти приложение", "");
        query.setSingleLine();
        form.addView(query);
        ui.space(form, 8);
        TextView hint = ui.text("Загрузка…", 13, MUTED, false);
        form.addView(hint);
        ListView list = new ListView(a);
        list.setDivider(null);
        form.addView(list, ui.lp(FILL, Math.min(325, a.getResources().getConfiguration().screenHeightDp / 2)));
        AlertDialog d = dialog(title, form, "Готово", () -> {
            p.data.edit().putStringSet(key, new HashSet<>(checked)).apply();
            return true;
        });
        Apps.launchers(a, entries -> {
            if (a.isDestroyed() || !d.isShowing()) return;
            List<Apps.Entry> filtered = new ArrayList<>(entries);
            Runnable count = () -> hint.setText(filtered.isEmpty() ? "Ничего не найдено" :
                    "Выбрано · " + checked.size());
            BaseAdapter adapter = new BaseAdapter() {
                @Override public int getCount() { return filtered.size(); }
                @Override public Apps.Entry getItem(int pos) { return filtered.get(pos); }
                @Override public long getItemId(int pos) { return pos; }

                @Override public View getView(int pos, View reuse, ViewGroup parent) {
                    LinearLayout row = (LinearLayout) reuse;
                    if (row == null) {
                        row = ui.row();
                        ui.pad(row, 0, 6);
                        row.addView(new ImageView(a), ui.lp(34, 34));
                        ui.space(row, 12);
                        row.addView(ui.line("", 14, WHITE, true), ui.weight(FIT));
                        CheckBox check = new CheckBox(a);
                        check.setClickable(false);
                        check.setFocusable(false);
                        row.addView(check);
                    }
                    Apps.Entry item = getItem(pos);
                    ((ImageView) row.getChildAt(0)).setImageDrawable(item.icon);
                    ((TextView) row.getChildAt(2)).setText(item.name);
                    ((CheckBox) row.getChildAt(3)).setChecked(checked.contains(item.pkg));
                    return row;
                }
            };
            list.setAdapter(adapter);
            count.run();
            list.setOnItemClickListener((group, v, pos, id) -> {
                String pkg = adapter.getItem(pos) instanceof Apps.Entry item ? item.pkg : "";
                if (!checked.remove(pkg)) checked.add(pkg);
                count.run();
                adapter.notifyDataSetChanged();
            });
            query.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence t, int s, int n, int after) {}
                @Override public void onTextChanged(CharSequence t, int start, int before, int count) {}
                @Override public void afterTextChanged(Editable text) {
                    String value = text.toString().toLowerCase(Locale.ROOT).trim();
                    filtered.clear();
                    for (Apps.Entry entry : entries) {
                        if (entry.name.toLowerCase(Locale.ROOT).contains(value) || entry.pkg.contains(value)) {
                            filtered.add(entry);
                        }
                    }
                    adapter.notifyDataSetChanged();
                    count.run();
                }
            });
        });
    }
}
