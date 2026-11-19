package com.gathin.tvhome;

import android.app.Service;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * kiosk_guard: runs in its own process (":kioskheartbeat"), so a crash or kill of the launcher's process leaves
 * it running. Every BEAT_MS it checks KioskGuardService's alive file and restarts the guard when it went stale,
 * as the Guardian launcher's HeartbeatService does.
 */
public class KioskHeartbeatService extends Service {
    static final long BEAT_MS = 5_000L;
    private static final int NOTIFICATION_ID = 7302;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean beating;

    private final Runnable beat = new Runnable() {
        @Override
        public void run() {
            if (!KioskGuardService.alive(KioskHeartbeatService.this)) {
                KioskGuardService.startQuietly(KioskHeartbeatService.this,
                        new Intent(KioskHeartbeatService.this, KioskGuardService.class));
            }
            handler.postDelayed(this, BEAT_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        KioskGuardService.startInForeground(this, NOTIFICATION_ID);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!KioskGuardService.enabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!beating) {
            beating = true;
            handler.postDelayed(beat, BEAT_MS);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(beat);
        beating = false;
        if (KioskGuardService.enabled(this)) KioskAlarmReceiver.schedule(this, 1_000L);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
