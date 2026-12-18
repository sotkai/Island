package dev.sotkai.island;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/** Immersive status bar control belongs to the focused Island window, never another app. */
final class StatusBars {
    static final String GOOD_LOCK = "com.samsung.android.goodlock";
    static final String QUICK_STAR = "com.samsung.android.qstuner";

    @SuppressWarnings("deprecation")
    static void layout(Window window) {
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attrs);
        }
    }

    @SuppressWarnings("deprecation")
    static void configure(Window window, boolean hide) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller == null) return;
            if (hide) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.statusBars());
            } else {
                controller.show(WindowInsets.Type.statusBars());
                if (Build.VERSION.SDK_INT >= 31) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
                }
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (hide) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            window.getDecorView().setSystemUiVisibility(flags);
        }
        window.getDecorView().requestApplyInsets();
    }

    @SuppressWarnings("deprecation")
    static void inset(View view, WindowInsets insets, boolean hide) {
        if (Build.VERSION.SDK_INT >= 30) {
            int types = WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.ime() | WindowInsets.Type.captionBar();
            if (!hide) types |= WindowInsets.Type.statusBars();
            android.graphics.Insets bars = insets.getInsets(types);
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
        } else {
            int left = insets.getSystemWindowInsetLeft(), right = insets.getSystemWindowInsetRight();
            int top = hide ? 0 : insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                android.view.DisplayCutout cutout = insets.getDisplayCutout();
                left = Math.max(left, cutout.getSafeInsetLeft());
                top = Math.max(top, cutout.getSafeInsetTop());
                right = Math.max(right, cutout.getSafeInsetRight());
                bottom = Math.max(bottom, cutout.getSafeInsetBottom());
            }
            view.setPadding(left, top, right, bottom);
        }
    }

    static void systemGuide(Activity activity) {
        new AlertDialog.Builder(activity).setTitle("Значки строки состояния")
                .setMessage("Для одновременного скрытия часов и значков есть пункт «Скрывать значки везде». Для отдельных индикаторов можно использовать QuickStar без Shizuku.\n\n"
                        + "На Samsung откройте Good Lock → QuickStar. В разделе видимости индикаторов отключите ненужные значки. В настройках часов выберите скрытие, если такой пункт доступен.\n\n"
                        + "Набор опций зависит от версии One UI. QuickStar меняет значки, но не убирает саму системную панель.")
                .setPositiveButton("QuickStar", (d, w) -> openSamsung(activity, QUICK_STAR))
                .setNeutralButton("Good Lock", (d, w) -> openSamsung(activity, GOOD_LOCK))
                .setNegativeButton("Закрыть", null).show();
    }

    private static void openSamsung(Activity activity, String pkg) {
        if (Access.launch(activity, activity.getPackageManager().getLaunchIntentForPackage(pkg))) return;
        // Some QuickStar versions are only launchable from the Good Lock module list.
        if (QUICK_STAR.equals(pkg)) {
            try {
                activity.getPackageManager().getApplicationInfo(pkg, 0);
                if (Access.launch(activity, activity.getPackageManager().getLaunchIntentForPackage(GOOD_LOCK))) return;
            } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        }
        Intent store = new Intent(Intent.ACTION_VIEW, Uri.parse("samsungapps://ProductDetail/" + pkg))
                .setPackage("com.sec.android.app.samsungapps");
        if (!Access.launch(activity, store) && !Access.launch(activity, new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://galaxystore.samsung.com/detail/" + pkg)))) {
            Ui.toast(activity, "Найдите Good Lock и QuickStar в Galaxy Store");
        }
    }

    private StatusBars() {}
}
