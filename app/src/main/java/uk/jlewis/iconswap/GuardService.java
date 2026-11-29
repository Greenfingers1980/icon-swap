package uk.jlewis.iconswap;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.util.Set;

/**
 * Watches which app is open, counts minutes in your timed apps, warns at one
 * minute left, and covers the app with "Time's up" when the allowance runs out.
 */
public class GuardService extends Service {

    private static final String CH = "timers";
    private static final int NOTE_ID = 7, WARN_ID = 8;
    private static final long TICK = 2000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private String foreground;
    private long lastQuery, lastTick;
    private String warned;

    static void sync(Context c) {
        Intent i = new Intent(c, GuardService.class);
        if (TimerStore.on(c) && !TimerStore.apps(c).isEmpty()) {
            try {
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            } catch (Exception ignored) {}
        } else {
            c.stopService(i);
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "App timers", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        Notification n = note("App timers are on", "Keeping an eye on your shopping apps");
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(NOTE_ID, n);
        TimerStore.tidy(this);
        lastQuery = System.currentTimeMillis() - 60000;
        lastTick = System.currentTimeMillis();
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    @Override public void onDestroy() { super.onDestroy(); h.removeCallbacks(tick); }

    private Notification note(String title, String text) {
        PendingIntent pi = PendingIntent.getActivity(this, 0, new Intent(this, TimersActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title).setContentText(text)
                .setContentIntent(pi).setOngoing(true).build();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            try { check(); } catch (Exception ignored) {}
            h.postDelayed(this, TICK);
        }
    };

    private void check() {
        if (!TimerStore.on(this)) { stopSelf(); return; }
        long now = System.currentTimeMillis();
        long dt = Math.min(now - lastTick, TICK * 3);
        lastTick = now;

        UsageStatsManager um = getSystemService(UsageStatsManager.class);
        UsageEvents ev = um.queryEvents(lastQuery, now);
        lastQuery = now;
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev != null && ev.hasNextEvent()) {
            ev.getNextEvent(e);
            int t = e.getEventType();
            if (t == UsageEvents.Event.ACTIVITY_RESUMED) foreground = e.getPackageName();
            else if (t == UsageEvents.Event.ACTIVITY_PAUSED && e.getPackageName().equals(foreground)) foreground = null;
        }

        PowerManager pm = getSystemService(PowerManager.class);
        if (!pm.isInteractive() || foreground == null) return;
        Set<String> timed = TimerStore.apps(this);
        if (!timed.contains(foreground)) return;

        TimerStore.addUsed(this, foreground, dt);
        long left = TimerStore.left(this, foreground);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (left <= 0) {
            nm.cancel(WARN_ID);
            Intent up = new Intent(this, TimesUpActivity.class)
                    .putExtra("pkg", foreground)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(up);
            foreground = null;
        } else if (left <= 60000 && !foreground.equals(warned)) {
            warned = foreground;
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
            nm.notify(WARN_ID, b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("One minute left")
                    .setContentText(HomeStore.label(this, foreground) + " will close in about a minute.")
                    .setAutoCancel(true).build());
        } else if (left > 60000) {
            warned = null;
        }
    }
}
