package dev.sotkai.island;

import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import static dev.sotkai.island.Prefs.*;
import static dev.sotkai.island.Ui.*;

final class SetupPage extends Options {
    SetupPage(Dashboard page) { super(page); }

    void render() {
        LinearLayout general = page.group();
        toggle(general, R.drawable.ic_island, "Остров", "Поверх других приложений", p.has(ON), a::toggleIsland);
        toggle(general, R.drawable.ic_power, "Автозапуск", "Восстановить остров после перезагрузки", BOOT);
        if (Build.VERSION.SDK_INT >= 33) {
            link(general, R.drawable.ic_grid_2x2, "Плитка в шторке", "Добавить в быстрые настройки", this::tile);
        }
        toggle(general, R.drawable.ic_battery, "Экономия энергии", "Отключает анимацию и снижает частоту обновлений", ECONOMY);
        page.heading("Камера и строка состояния");
        LinearLayout screen = page.group();
        String placement = switch (p.lensMode()) {
            case 0 -> "Под камерой";
            case 1 -> "Авто · по вырезу экрана";
            default -> "По центру · зазор " + p.number(LENS_GAP, 32) + " dp";
        };
        if (p.lensMode() != 0 && !p.centered()) placement = "Остров сдвинут · вернуть к камере";
        link(screen, R.drawable.ic_island, "Примерить остров", placement, () -> LensSetup.open(a));
        GlobalBars bars = IslandApp.bars(a);
        toggle(screen, R.drawable.ic_eye_off, "Скрывать значки везде",
                BarSettings.description(bars), bars.state() == BarPolicy.State.ACTIVE,
                () -> BarSettings.open(a, bars));
        toggle(screen, R.drawable.ic_expand, "Полный экран в Island",
                "Скрывает верхнюю строку. Свайп вниз временно вернёт её.", p.has(HIDE_STATUS_BAR), () -> {
                    p.set(HIDE_STATUS_BAR, !p.has(HIDE_STATUS_BAR));
                    StatusBars.configure(a.getWindow(), p.has(HIDE_STATUS_BAR));
                    a.rebuild();
                });
        link(screen, R.drawable.ic_sliders_horizontal, "Настроить отдельные значки",
                "Samsung · Good Lock и QuickStar", () -> StatusBars.systemGuide(a));
        page.heading("Жесты и положение");
        LinearLayout behavior = page.group();
        toggle(behavior, R.drawable.ic_arrow_down_up, "Жесты на острове",
                "Вниз — открыть, вбок — сменить событие, вверх — свернуть", GESTURES);
        toggle(behavior, R.drawable.ic_island, "Сворачивать до камеры",
                "Через 4 секунды без событий. Работает в центре у камеры.", CAMERA_IDLE);
        if (p.has(GESTURES)) caption("Потяните остров вниз, чтобы открыть. Для сворачивания проведите вверх по ряду вкладок. Чтобы переместить остров, удерживайте его и тяните.");
        int x = p.number(X, 500), y = p.number(Y, 0);
        body.addView(ui.choices(new String[]{"Слева", "Центр", "Справа"},
                x <= 80 ? 0 : x >= 920 ? 2 : x == 500 ? 1 : -1,
                SURFACE, RAISED, Ui.MUTED, LIME, i -> setPosition(i * 500, y)));
        ui.space(body, 8);
        body.addView(ui.choices(new String[]{"Сверху", "Посередине", "Снизу"},
                y <= 70 ? 0 : y >= 930 ? 2 : y == 500 ? 1 : -1,
                SURFACE, RAISED, Ui.MUTED, LIME, i -> setPosition(x, i * 500)));
        ui.space(body, 8);
        LinearLayout position = page.group();
        toggle(position, R.drawable.ic_lock, "Закрепить", "Запретить перемещение пальцем", LOCKED);
        link(position, R.drawable.ic_rotate_ccw, "Вернуть наверх по центру",
                p.has(EDGE) ? "Сейчас остров спрятан у края" : null, () -> setPosition(500, 0));
        page.heading("Музыка и сообщения");
        boolean listener = Access.listener(a);
        LinearLayout events = page.group();
        listenerSwitch(events, R.drawable.ic_music_2, "Музыка",
                listener ? "Обложка, перемотка и громкость" : "Нужен доступ к уведомлениям", MUSIC);
        listenerSwitch(events, R.drawable.ic_message_circle, "Сообщения и звонки",
                "Telegram, Discord и другие мессенджеры", MESSAGES);
        if (listener && p.has(MESSAGES)) {
            toggle(events, R.drawable.ic_eye, "Показывать текст и аватар",
                    "Скрыто на заблокированном экране", PREVIEWS);
        }
        listenerSwitch(events, R.drawable.ic_download, "Загрузки", "Прогресс из уведомлений", DOWNLOADS);
        listenerSwitch(events, R.drawable.ic_route, "Навигация",
                "Манёвр и расстояние из уведомлений. Без доступа к геолокации.", ROUTE);
        if (listener) {
            link(events, R.drawable.ic_bell_off, "Не показывать уведомления", count(Prefs.MUTED),
                    () -> a.editors.apps(Prefs.MUTED, "Исключения"));
            link(events, R.drawable.ic_shield_check, "Доступ к уведомлениям", "Изменить в Android",
                    () -> Access.request(a, Access.MEDIA));
        }
        if (!listener && Build.VERSION.SDK_INT >= 33) {
            caption("Для APK, установленного из файла, Android может ограничить доступ. Если вы доверяете сборке, проверьте меню ⋮ в разделе «О приложении» → Island.");
        }
        page.heading("События и сигналы");
        LinearLayout alerts = page.group();
        toggle(alerts, R.drawable.ic_zap, "Зарядка", "Подключение питания и низкий заряд", POWER);
        toggle(alerts, R.drawable.ic_headphones, "Наушники", "Подключение и отключение", HEADPHONES);
        toggle(alerts, R.drawable.ic_volume_2, "Звук напоминаний", null, SOUND);
        permission(alerts, R.drawable.ic_bell, "Сигналы Island", Access.NOTIFY);
        if (Build.VERSION.SDK_INT >= 31) permission(alerts, R.drawable.ic_alarm_clock, "Точные будильники", Access.ALARMS);
        permission(alerts, R.drawable.ic_moon, "Не беспокоить", Access.DND);
        page.heading("Автоскрытие");
        LinearLayout hiding = page.group();
        toggle(hiding, R.drawable.ic_clock, "Сворачивать панель", "После 18 секунд без действий", AUTO_COLLAPSE);
        if (Build.VERSION.SDK_INT >= 30) toggle(hiding, R.drawable.ic_expand, "На полном экране",
                "Когда Android скрывает строку состояния", HIDE_FULLSCREEN);
        toggle(hiding, R.drawable.ic_gamepad_2, "В играх", "По категории игры в Android",
                Access.usage(a) && p.has(HIDE_GAMES), () -> {
                    if (!Access.usage(a)) a.permission(Access.USAGE);
                    else {
                        p.set(HIDE_GAMES, !p.has(HIDE_GAMES));
                        a.rebuild();
                    }
                });
        link(hiding, R.drawable.ic_eye_off, "Скрывать в приложениях", count(HIDE_APPS), () -> {
            if (!Access.usage(a)) a.permission(Access.USAGE);
            else a.editors.apps(HIDE_APPS, "Скрывать остров");
        });
        permission(hiding, R.drawable.ic_chart_no_axes_column, "Статистика использования", Access.USAGE);
        page.heading("Данные");
        LinearLayout misc = page.group();
        link(misc, R.drawable.ic_cloud_sun, "Погода", p.value(Weather.CITY).isEmpty() ?
                "Выбрать город · Open-Meteo" : p.value(Weather.LABEL) + (Weather.fresh(p) ?
                " · " + Weather.reading(p) : " · обновить"), a.editors::weather);
        if (!p.value(Weather.CITY).isEmpty()) {
            link(misc, R.drawable.ic_cloud, "Open-Meteo ↗", "Погода · CC BY 4.0 · города GeoNames",
                    () -> Access.launch(a, new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://open-meteo.com/"))));
        }
        link(misc, R.drawable.ic_shield, "Приватность", null, this::privacy);
        link(misc, R.drawable.ic_info, "Об Island", "Версия " + BuildConfig.VERSION_NAME, this::about);
        ui.space(body, 15);
        TextView foot = ui.line("Island для Android", 13, QUIET, true);
        foot.setGravity(Gravity.CENTER);
        body.addView(foot);
    }

    private void setPosition(int x, int y) {
        p.position(x, y, false);
        a.rebuild();
    }

    private String count(String key) {
        int n = p.list(key).size();
        return n == 0 ? "Не выбраны" : "Выбрано · " + n;
    }

    private void listenerSwitch(LinearLayout group, int icon, String name, String desc, String key) {
        boolean access = Access.listener(a);
        toggle(group, icon, name, desc, access && p.has(key), () -> {
            if (!access) {
                p.set(key, true);
                a.permission(Access.MEDIA);
                return;
            }
            p.set(key, !p.has(key));
            if (key.equals(MUSIC)) a.s.player.connect(p.has(key));
            if (key.equals(DOWNLOADS) && !p.has(key)) a.s.downloads.clear();
            if (key.equals(ROUTE) && !p.has(key)) a.s.route.clear();
            a.rebuild();
        });
    }

    private void permission(LinearLayout group, int icon, String name, int type) {
        boolean granted = Access.allowed(a, type);
        link(group, icon, name, granted ? "Доступ разрешён" : "Настроить доступ", () -> {
            if (granted) Access.request(a, type);
            else a.permission(type);
        });
    }

    private void tile() {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            a.getSystemService(StatusBarManager.class).requestAddTileService(
                    new ComponentName(a, IslandTile.class), "Island",
                    Icon.createWithResource(a, R.drawable.ic_island), a.getMainExecutor(), result -> {
                        if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                            toast(a, "Плитка уже добавлена");
                        } else if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                            toast(a, "Плитка добавлена");
                        }
                    });
        } catch (RuntimeException e) {
            toast(a, "Добавьте Island через редактирование шторки");
        }
    }

    private void privacy() {
        new AlertDialog.Builder(a).setTitle("Приватность").setMessage(
                "Заметки, настройки и фон хранятся в закрытой папке Island. История сообщений не сохраняется. Данные медиаплеера, уведомления и статистика использования обрабатываются на телефоне.\n\n"
                        + "Снимок экрана требует отдельного разрешения на каждый кадр. При копировании или передаче готовый PNG доступен по временной ссылке до часа. Снимки не отправляются на сервер Island.\n\n"
                        + "Только при включении погоды приложение передаёт в Open-Meteo название выбранного города и координаты этого города. Оно не запрашивает GPS.\n\n"
                        + "Системные разрешения можно отозвать в настройках Android. Остановка острова не отменяет таймеры и напоминания.")
                .setPositiveButton("Закрыть", null).setNegativeButton("О приложении",
                        (d, i) -> Access.request(a, 0)).show();
    }

    private void about() {
        new AlertDialog.Builder(a).setTitle("Island " + BuildConfig.VERSION_NAME).setMessage(
                "Самостоятельная Android-версия по мотивам Top Island для Windows.\n\n"
                        + "Шрифт Manrope · SIL OFL 1.1\nИконки Lucide · ISC и MIT\nShizuku API · MIT\nПогода · Open-Meteo, CC BY 4.0\nГорода · GeoNames")
                .setPositiveButton("Готово", null)
                .setNeutralButton("Погода", (d, i) -> Access.launch(a,
                        new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://open-meteo.com/"))))
                .setNegativeButton("Лицензии", (d, i) -> licenses()).show();
    }

    private void licenses() {
        StringBuilder text = new StringBuilder();
        for (String file : new String[]{"SOTKAI", "Weather", "Lucide", "Manrope", "Shizuku", "Apache-2.0"}) {
            try (java.io.BufferedReader input = new java.io.BufferedReader(new java.io.InputStreamReader(
                    a.getAssets().open("licenses/" + file + ".txt"), java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = input.readLine()) != null) text.append(line).append('\n');
                text.append('\n');
            } catch (java.io.IOException ignored) { }
        }
        new AlertDialog.Builder(a).setTitle("Лицензии").setMessage(text).setPositiveButton("Закрыть", null).show();
    }
}
