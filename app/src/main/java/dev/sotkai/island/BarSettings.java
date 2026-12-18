package dev.sotkai.island;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import static dev.sotkai.island.BarPolicy.State;

final class BarSettings {
    private static final String MANAGER = "moe.shizuku.privileged.api";
    private static final String DOWNLOAD = "https://shizuku.rikka.app/download/";
    private static final String HELP = "https://shizuku.rikka.app/guide/setup/";

    static String description(GlobalBars bars) {
        return switch (bars.state()) {
            case OFF -> "Часы, заряд, сеть и уведомления · через Shizuku";
            case PAUSED -> "Вернётся при включении острова";
            case UNSUPPORTED -> "Доступно в основном профиле телефона";
            case NO_BINDER -> "Запустите Shizuku на телефоне";
            case NO_PERMISSION -> "Разрешите доступ в Shizuku";
            case REQUESTING -> "Ожидаем разрешения Shizuku";
            case CONNECTING -> "Подключение к системе…";
            case ACTIVE -> "На рабочем столе и в приложениях";
            case FAILED -> "Не удалось скрыть · нажмите для повтора";
        };
    }

    static void open(MainActivity a, GlobalBars bars) {
        if (bars.state() == State.ACTIVE || bars.state() == State.REQUESTING ||
                bars.state() == State.CONNECTING) {
            bars.disable();
            return;
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(a).setTitle("Значки во всех приложениях");
        String copy = "Island скроет часы, значки приложений, сети и батареи, пока остров включён. Шторка открывается свайпом. Отступ сверху и защищённые индикаторы зависят от Android и One UI.";
        if (!bars.supported()) {
            dialog.setMessage("Эта настройка доступна только в основном профиле телефона.")
                    .setPositiveButton("Понятно", null).show();
            return;
        }
        if (!a.p.has(Prefs.ON)) {
            dialog.setMessage(copy + "\n\nСначала включите остров, затем вернитесь к этому пункту.")
                    .setPositiveButton("Включить остров", (d, w) -> a.toggleIsland());
        } else if (!bars.available()) {
            boolean installed = installed(a);
            dialog.setMessage(copy + "\n\n" + (installed
                    ? "Запустите Shizuku и вернитесь в Island. После перезагрузки телефона Shizuku потребуется запустить снова."
                    : "Для этого нужен Shizuku 13 или новее. Установите его с официального сайта, запустите и вернитесь в Island."))
                    .setPositiveButton(installed ? "Открыть Shizuku" : "Скачать Shizuku",
                            (d, w) -> openManager(a, installed));
        } else if (bars.state() == State.NO_PERMISSION) {
            dialog.setMessage(copy + "\n\nРазрешите Island доступ в разделе «Авторизованные приложения» Shizuku.")
                    .setPositiveButton("Открыть Shizuku", (d, w) -> openManager(a, true));
        } else {
            String note = bars.state() == State.FAILED
                    ? "Система отклонила запрос или соединение прервалось. Проверьте версию Shizuku. Некоторые прошивки ограничивают этот режим."
                    : "Shizuku предоставляет повышенный доступ. Island использует его только для управления этими значками. Отключить режим можно здесь же.";
            dialog.setMessage(copy + "\n\n" + note)
                    .setPositiveButton(bars.state() == State.FAILED ? "Повторить" : "Включить",
                            (d, w) -> bars.enable());
        }
        if (a.p.has(Prefs.GLOBAL_BAR)) {
            dialog.setNegativeButton("Отключить режим", (d, w) -> bars.disable());
        } else dialog.setNegativeButton("Отмена", null);
        dialog.setNeutralButton("Как настроить", (d, w) -> guide(a)).show();
    }

    private static boolean installed(MainActivity a) {
        try {
            return a.getPackageManager().getApplicationInfo(MANAGER, 0).enabled;
        } catch (PackageManager.NameNotFoundException missing) { return false; }
    }

    private static void openManager(MainActivity a, boolean installed) {
        if (installed && Access.launch(a, a.getPackageManager().getLaunchIntentForPackage(MANAGER))) return;
        site(a, DOWNLOAD);
    }

    private static void guide(MainActivity a) {
        new AlertDialog.Builder(a).setTitle("Как подключить Shizuku")
                .setMessage("1. Установите Shizuku с официального сайта.\n\n"
                        + "2. На Android 11 и новее подключитесь к доверенной сети Wi-Fi. В Shizuku выберите запуск через беспроводную отладку и выполните инструкции по сопряжению. Не передавайте код другим людям.\n\n"
                        + "3. Нажмите «Запустить» в Shizuku. В Island включите остров, затем «Скрывать значки везде» и подтвердите доступ.\n\n"
                        + "После перезагрузки телефона запустите Shizuku снова. Возможности зависят от прошивки.")
                .setPositiveButton("Понятно", null)
                .setNeutralButton("Инструкция Shizuku", (d, w) -> site(a, HELP)).show();
    }

    private static void site(MainActivity a, String link) {
        if (!Access.launch(a, new Intent(Intent.ACTION_VIEW, Uri.parse(link)))) {
            Ui.toast(a, "Откройте " + link + " в браузере");
        }
    }

    private BarSettings() {}
}
