package dev.sotkai.island;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AppOpsManager;
import android.app.AutomaticZenRule;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.service.notification.Condition;
import android.text.TextUtils;

final class Access {
    static final int OVERLAY = 1, MEDIA = 2, DND = 3, USAGE = 4, ALARMS = 5, NOTIFY = 6;

    static boolean allowed(Context c, int type) {
        return switch (type) {
            case OVERLAY -> Settings.canDrawOverlays(c);
            case MEDIA -> listener(c);
            case DND -> manager(c).isNotificationPolicyAccessGranted();
            case USAGE -> usage(c);
            case ALARMS -> AlarmReceiver.exact(c);
            case NOTIFY -> Alerts.permitted(c);
            default -> false;
        };
    }

    static NotificationManager manager(Context c) {
        return c.getSystemService(NotificationManager.class);
    }

    static boolean listener(Context c) {
        ComponentName component = new ComponentName(c, IslandListener.class);
        if (Build.VERSION.SDK_INT >= 27) {
            return manager(c).isNotificationListenerAccessGranted(component);
        }
        String listeners = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(listeners)) return false;
        for (String item : listeners.split(":")) {
            if (component.equals(ComponentName.unflattenFromString(item))) return true;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    static boolean usage(Context c) {
        AppOpsManager ops = c.getSystemService(AppOpsManager.class);
        int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(),
                c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED && c.getSystemService(UsageStatsManager.class) != null;
    }

    static Intent settings(Context c, int type) {
        Uri app = Uri.fromParts("package", c.getPackageName(), null);
        return switch (type) {
            case OVERLAY -> new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app);
            case MEDIA -> new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            case DND -> new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            case USAGE -> new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, app);
            case ALARMS -> new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", app);
            case NOTIFY -> new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName());
            default -> new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app);
        };
    }

    static void request(Activity activity, int type) {
        Intent intent = settings(activity, type);
        if (launch(activity, intent)) return;
        if (intent.getData() != null && launch(activity, intent.setData(null))) return;
        Ui.toast(activity, "Откройте доступ в настройках Android");
        launch(activity, new Intent(Settings.ACTION_SETTINGS));
    }

    static boolean launch(Context context, Intent intent) {
        if (intent == null) return false;
        if (!(context instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    static boolean send(Context c, PendingIntent action) {
        if (action == null || !Signals.get(c).unlocked()) return false;
        try {
            ActivityOptions options = ActivityOptions.makeBasic();
            if (Build.VERSION.SDK_INT >= 36) {
                options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE);
            } else if (Build.VERSION.SDK_INT >= 34) {
                options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
            }
            action.send(c, 0, null, null, null, null, options.toBundle());
            return true;
        } catch (PendingIntent.CanceledException | RuntimeException unavailable) {
            return false;
        }
    }

    static String label(Context c, String pkg) {
        try {
            PackageManager manager = c.getPackageManager();
            ApplicationInfo info = manager.getApplicationInfo(pkg, 0);
            return manager.getApplicationLabel(info).toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            return pkg;
        }
    }

    static boolean quiet(Context context) {
        int value = manager(context).getCurrentInterruptionFilter();
        return value != NotificationManager.INTERRUPTION_FILTER_ALL
                && value != NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    }

    private static final String RULE_ID = "focusRuleId";

    private static Uri condition(Context c) {
        return Condition.newId(c).appendPath("focus").build();
    }

    // isEnabled() describes whether the rule is available. The live condition is separate.
    static boolean focus(Context c) {
        if (Build.VERSION.SDK_INT < 35) return quiet(c);
        if (!allowed(c, DND)) return false;
        String id = new Prefs(c).value(RULE_ID);
        if (id.isEmpty()) return false;
        try {
            return manager(c).getAutomaticZenRuleState(id) == Condition.STATE_TRUE;
        } catch (RuntimeException unavailable) { return false; }
    }

    static void toggleQuiet(Context c) {
        if (!allowed(c, DND)) {
            launch(c, settings(c, DND));
            return;
        }
        try {
            NotificationManager nm = manager(c);
            if (Build.VERSION.SDK_INT < 35) {
                nm.setInterruptionFilter(quiet(c) ? NotificationManager.INTERRUPTION_FILTER_ALL
                        : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                return;
            }
            // On Android 15+ leave the user's other modes alone and control only our own.
            Uri uri = condition(c);
            Prefs p = new Prefs(c);
            String id = p.value(RULE_ID);
            AutomaticZenRule rule = id.isEmpty() ? null : nm.getAutomaticZenRule(id);
            if (rule == null || !uri.equals(rule.getConditionId())) {
                rule = new AutomaticZenRule.Builder("Фокус · Island", uri)
                        .setConfigurationActivity(new ComponentName(c, MainActivity.class))
                        .setType(AutomaticZenRule.TYPE_OTHER)
                        .setManualInvocationAllowed(true)
                        .setTriggerDescription("По нажатию в Island")
                        .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                        .setEnabled(true)
                        .build();
                id = nm.addAutomaticZenRule(rule);
                if (id == null) throw new IllegalStateException("Cannot register rule");
                p.set(RULE_ID, id);
            } else if (!rule.isEnabled()) {
                Ui.toast(c, "Разрешите режим «Фокус · Island» в настройках Android");
                return;
            }
            boolean active = nm.getAutomaticZenRuleState(id) == Condition.STATE_TRUE;
            nm.setAutomaticZenRuleState(id, new Condition(uri, "Фокус · Island",
                    active ? Condition.STATE_FALSE : Condition.STATE_TRUE, Condition.SOURCE_USER_ACTION));
            // Other active modes may keep the aggregate interruption filter unchanged.
            Signals.get(c).controlsChanged();
        } catch (RuntimeException e) {
            Ui.toast(c, "Проверьте доступ к режиму «Не беспокоить»");
        }
    }

    private Access() {}
}
