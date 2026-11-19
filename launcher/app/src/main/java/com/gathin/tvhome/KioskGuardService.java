package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.Set;

/**
 * kiosk_guard: the watchdog the Guardian launcher runs on the same TV boxes, rebuilt for this launcher.
 *
 * A foreground service polls the app in front through UsageStats (every POLL_MS, every HOT_POLL_MS for HOT_MS
 * after a hit). When it is a stock launcher (stock_home_redirect), a black curtain goes over it (an application
 * overlay, "Display over other apps") and this launcher is opened. KioskHeartbeatService, in its own process,
 * restarts this service when its alive file goes stale; KioskAlarmReceiver does the same every ALARM_MS and at
 * boot; an uncaught exception schedules a restart before the process dies.
 *
 * Needs usage access and overlay permission, granted in the TV's settings; MainActivity sends the user there.
 * HomeKeyService covers the same stock homes through accessibility events without either permission.
 */
public class KioskGuardService extends Service {
    static final long POLL_MS = 350L;
    static final long HOT_POLL_MS = 150L;
    static final long HOT_MS = 30_000L;
    /** The alarm that restarts the guard if every other path has died. */
    static final long ALARM_MS = 90_000L;
    /** The alive file older than this means the guard stopped polling. */
    static final long STALE_MS = 15_000L;
    /** Two openings of Home closer than this are one. */
    static final long RELAUNCH_DEBOUNCE_MS = 800L;
    /** UsageStats window searched for the last app moved to the front. */
    private static final long USAGE_WINDOW_MS = 60_000L;

    private static final String CHANNEL = "kiosk_guard";
    private static final int NOTIFICATION_ID = 7301;
    static final String ALIVE_FILE = "kiosk_guard_alive";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Set<String> stockHomes = Collections.emptySet();
    private long hotUntil;
    private long lastRelaunch;
    private boolean polling;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                check();
            } catch (RuntimeException e) {
                // one bad poll must not stop the watchdog
            }
            handler.postDelayed(this, SystemClock.uptimeMillis() < hotUntil ? HOT_POLL_MS : POLL_MS);
        }
    };

    static boolean enabled(Context context) {
        return context.getResources().getBoolean(R.bool.kiosk_guard);
    }

    /** Starts the guard and its heartbeat; safe to call from anywhere, any number of times. */
    static void start(Context context) {
        if (!enabled(context)) return;
        startQuietly(context, new Intent(context, KioskGuardService.class));
        startQuietly(context, new Intent(context, KioskHeartbeatService.class));
        KioskAlarmReceiver.schedule(context, ALARM_MS);
    }

    static void startQuietly(Context context, Intent service) {
        try {
            context.startForegroundService(service);
        } catch (RuntimeException notAllowedNow) {
            // a background start the system refused; the alarm or the heartbeat tries again
        }
    }

    /** The alive file is fresh: the guard polled within STALE_MS. Readable from the heartbeat's process. */
    static boolean alive(Context context) {
        File file = new File(context.createDeviceProtectedStorageContext().getFilesDir(), ALIVE_FILE);
        return System.currentTimeMillis() - file.lastModified() < STALE_MS;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startInForeground(this, NOTIFICATION_ID);
        installCrashRestart(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!enabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        stockHomes = HomeKeyService.resolveRedirectPackages(this,
                getString(R.string.stock_home_redirect));
        if (!polling) {
            polling = true;
            handler.post(tick);
        }
        KioskAlarmReceiver.schedule(this, ALARM_MS);
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        KioskAlarmReceiver.schedule(this, 1_000L);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        polling = false;
        KioskCurtain.hide();
        if (enabled(this)) KioskAlarmReceiver.schedule(this, 1_000L);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void check() {
        touchAlive();
        if (!hasUsageAccess(this)) return;
        String front = frontPackage();
        if (front == null || !stockHomes.contains(front)) return;
        long now = SystemClock.uptimeMillis();
        hotUntil = now + HOT_MS;
        if (now - lastRelaunch < RELAUNCH_DEBOUNCE_MS) return;
        lastRelaunch = now;
        if (Settings.canDrawOverlays(this)) {
            KioskCurtain.show(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        }
        openHome(this);
    }

    /** The last app moved to the front within USAGE_WINDOW_MS, or null. */
    private String frontPackage() {
        UsageStatsManager usage = getSystemService(UsageStatsManager.class);
        if (usage == null) return null;
        long now = System.currentTimeMillis();
        UsageEvents events = usage.queryEvents(now - USAGE_WINDOW_MS, now);
        UsageEvents.Event event = new UsageEvents.Event();
        String front = null;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (event.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) front = event.getPackageName();
        }
        return front;
    }

    private void touchAlive() {
        File file = new File(createDeviceProtectedStorageContext().getFilesDir(), ALIVE_FILE);
        try {
            if (!file.exists() && !file.createNewFile()) return;
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        file.setLastModified(System.currentTimeMillis());
    }

    static void openHome(Context context) {
        Intent home = new Intent(context, MainActivity.class)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            context.startActivity(home);
        } catch (ActivityNotFoundException | SecurityException ignored) {
            KioskCurtain.hide();
        }
    }

    static boolean hasUsageAccess(Context context) {
        AppOpsManager ops = context.getSystemService(AppOpsManager.class);
        if (ops == null) return false;
        int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName())
                : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /**
     * MainActivity: send the user to the first missing permission, once per process, as the Guardian does at
     * start. A TV whose settings lack the screen gets a toast instead.
     */
    private static boolean askedThisProcess;
    private static boolean askedAccessibilityThisProcess;

    static void requestPermissions(Activity activity) {
        if (!enabled(activity)) return;
        if (!homeKeyEnabled(activity)) {
            if (!askedAccessibilityThisProcess) {
                askedAccessibilityThisProcess = true;
                showAccessibilityHelp(activity);
            }
            return;
        }
        if (askedThisProcess) return;
        Intent screen;
        int message;
        if (!hasUsageAccess(activity)) {
            screen = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            message = R.string.kiosk_grant_usage;
        } else if (!Settings.canDrawOverlays(activity)) {
            screen = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()));
            message = R.string.kiosk_grant_overlay;
        } else {
            return;
        }
        askedThisProcess = true;
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        try {
            activity.startActivity(screen);
        } catch (ActivityNotFoundException | SecurityException noSuchScreen) {
            // the toast is all this TV can get
        }
    }

    /** HomeKeyService is bound, or on the enabled list (bound shortly). */
    static boolean homeKeyEnabled(Context context) {
        if (HomeKeyService.running != null) return true;
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        ComponentName ours = new ComponentName(context, HomeKeyService.class);
        for (String entry : enabled.split(":")) {
            ComponentName name = ComponentName.unflattenFromString(entry.trim());
            if (ours.equals(name)) return true;
        }
        return false;
    }

    /**
     * What Android itself reports about the accessibility helper, for a TV whose settings do not list it: whether
     * the system knows the service at all, and which other services it lists, plus a button that tries the
     * service's own settings page before the Accessibility list.
     */
    static String accessibilityReport(Context context) {
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        ComponentName ours = new ComponentName(context, HomeKeyService.class);
        boolean known = false;
        StringBuilder others = new StringBuilder();
        if (manager != null) {
            for (AccessibilityServiceInfo info : manager.getInstalledAccessibilityServiceList()) {
                ComponentName name = new ComponentName(info.getResolveInfo().serviceInfo.packageName,
                        info.getResolveInfo().serviceInfo.name);
                if (ours.equals(name)) {
                    known = true;
                } else {
                    others.append("\n• ").append(info.getResolveInfo().loadLabel(context.getPackageManager()))
                            .append(" (").append(name.getPackageName()).append(')');
                }
            }
        }
        return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), "
                + Build.MANUFACTURER + " " + Build.MODEL
                + "\n\nAndroid reconoce el servicio: " + (known ? "SÍ" : "NO")
                + "\nActivado: NO"
                + "\nComponente: " + ours.flattenToShortString()
                + "\n\nOtros servicios de accesibilidad en el equipo:"
                + (others.length() == 0 ? "\n(ninguno)" : others.toString())
                + "\n\nEn Ajustes → Accesibilidad busca \"" + context.getString(R.string.home_key_name)
                + "\" y actívalo. Si no aparece, saca una foto a esta pantalla.";
    }

    private static void showAccessibilityHelp(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.kiosk_a11y_title)
                .setMessage(accessibilityReport(activity))
                .setPositiveButton(R.string.kiosk_a11y_open, (dialog, which) -> openAccessibility(activity))
                .setNegativeButton(R.string.kiosk_a11y_later, null)
                .show();
    }

    /** The settings action for one accessibility service's own page (public from Android 13). */
    private static final String ACCESSIBILITY_DETAILS = "android.settings.ACCESSIBILITY_DETAILS_SETTINGS";
    private static final String EXTRA_COMPONENT = "android.intent.extra.COMPONENT_NAME";

    /** The service's own page where the TV has one (Android 13+), else the Accessibility list. */
    static void openAccessibility(Activity activity) {
        ComponentName ours = new ComponentName(activity, HomeKeyService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Intent details = new Intent(ACCESSIBILITY_DETAILS).putExtra(EXTRA_COMPONENT, ours.flattenToString());
            try {
                activity.startActivity(details);
                return;
            } catch (ActivityNotFoundException | SecurityException noDetailsPage) {
                // fall through to the list
            }
        }
        try {
            activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException noScreen) {
            Toast.makeText(activity, R.string.kiosk_a11y_title, Toast.LENGTH_LONG).show();
        }
    }

    /** Foreground with the low-importance notification both kiosk services share. */
    static void startInForeground(Service service, int id) {
        NotificationManager notifications = service.getSystemService(NotificationManager.class);
        if (notifications != null && notifications.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    service.getString(R.string.kiosk_channel_name), NotificationManager.IMPORTANCE_MIN);
            channel.setShowBadge(false);
            channel.setSound(null, null);
            notifications.createNotificationChannel(channel);
        }
        Notification notification = new Notification.Builder(service, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(service.getString(R.string.app_name))
                .setContentText(service.getString(R.string.kiosk_notification_text))
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            service.startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            service.startForeground(id, notification);
        }
    }

    /** A crash in this process restarts the guard through the alarm before Android kills it. */
    private static boolean crashRestartInstalled;

    static void installCrashRestart(Context context) {
        if (crashRestartInstalled) return;
        crashRestartInstalled = true;
        Context app = context.getApplicationContext();
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                KioskAlarmReceiver.schedule(app, 2_000L);
            } catch (RuntimeException ignored) {
                // nothing more to do while crashing
            }
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    /** Exact alarms need a permission this launcher does not ask for; an inexact one that wakes idle is enough. */
    static void setAlarm(Context context, long delayMs, PendingIntent operation) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        alarms.cancel(operation);
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + delayMs, operation);
    }
}
