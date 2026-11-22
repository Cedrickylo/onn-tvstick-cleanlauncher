package com.mihir.tvhome;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

/**
 * Manages the TV Sleep Timer countdown and execution.
 */
public class SleepTimerManager {

    private static final String TAG = "SleepTimer";
    private static long sTargetSleepTime = 0;
    private static int sDurationMinutes = 0;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());

    private static final Runnable sSleepRunnable = new Runnable() {
        @Override
        public void run() {
            Log.i(TAG, "Sleep timer triggered! Putting TV to sleep...");
            sTargetSleepTime = 0;
            sDurationMinutes = 0;
            boolean ok = KeyInterceptorService.sleepDevice();
            if (!ok) {
                Log.w(TAG, "KeyInterceptorService.sleepDevice returned false");
            }
        }
    };

    public static synchronized void setTimer(Context context, int minutes) {
        sHandler.removeCallbacks(sSleepRunnable);
        if (minutes <= 0) {
            sTargetSleepTime = 0;
            sDurationMinutes = 0;
            Log.i(TAG, "Sleep timer cancelled");
            if (context != null) {
                Toast.makeText(context.getApplicationContext(), "Sleep timer turned off", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        sDurationMinutes = minutes;
        sTargetSleepTime = System.currentTimeMillis() + (minutes * 60 * 1000L);
        sHandler.postDelayed(sSleepRunnable, minutes * 60 * 1000L);
        Log.i(TAG, "Sleep timer set for " + minutes + " minutes");
        if (context != null) {
            Toast.makeText(context.getApplicationContext(), "TV will sleep in " + formatDuration(minutes), Toast.LENGTH_SHORT).show();
        }
    }

    public static String formatDuration(int minutes) {
        if (minutes <= 0) return "Off";
        int h = minutes / 60;
        int m = minutes % 60;
        if (h > 0 && m > 0) return h + "h " + m + "m";
        if (h > 0) return h + "h";
        return m + "m";
    }

    public static synchronized boolean isTimerActive() {
        return sTargetSleepTime > System.currentTimeMillis();
    }

    public static synchronized int getRemainingMinutes() {
        if (!isTimerActive()) return 0;
        long diff = sTargetSleepTime - System.currentTimeMillis();
        return Math.max(1, (int) Math.ceil(diff / 60000.0));
    }

    public static synchronized int getDurationMinutes() {
        return isTimerActive() ? sDurationMinutes : 0;
    }

    public static synchronized String getStatusText() {
        if (!isTimerActive()) {
            return "Off";
        }
        return formatDuration(getRemainingMinutes());
    }
}
