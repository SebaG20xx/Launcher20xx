package com.gathin.tvhome;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * kiosk_guard: starts the guard at boot and from its own restart alarm, which it then schedules again, so the
 * watchdog comes back within KioskGuardService.ALARM_MS even when both services were killed (the Guardian
 * launcher's BootReceiver and ServiceRestarterReceiver in one).
 */
public class KioskAlarmReceiver extends BroadcastReceiver {
    static final String ACTION_RESTART = "com.gathin.tvhome.KIOSK_RESTART";
    private static final int REQUEST_CODE = 7303;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!KioskGuardService.enabled(context)) return;
        String action = intent.getAction();
        if (action == null) return;
        switch (action) {
            case Intent.ACTION_BOOT_COMPLETED:
            case "android.intent.action.QUICKBOOT_POWERON":
            case "com.htc.intent.action.QUICKBOOT_POWERON":
            case Intent.ACTION_MY_PACKAGE_REPLACED:
                KioskGuardService.start(context);
                break;
            case ACTION_RESTART:
                if (!KioskGuardService.alive(context)) KioskGuardService.start(context);
                else schedule(context, KioskGuardService.ALARM_MS);
                break;
            default:
                break;
        }
    }

    static void schedule(Context context, long delayMs) {
        Intent restart = new Intent(context, KioskAlarmReceiver.class).setAction(ACTION_RESTART);
        PendingIntent operation = PendingIntent.getBroadcast(context, REQUEST_CODE, restart,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        KioskGuardService.setAlarm(context, delayMs, operation);
    }
}
