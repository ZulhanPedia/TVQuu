package com.zulhanpedia.tvquu;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import androidx.core.app.NotificationCompat;

/**
 * Foreground Service mediaPlayback agar audio & video (YouTube maupun TV Live)
 * tidak dibunuh oleh Android saat aplikasi di-minimize atau layar mati.
 */
public class MediaPlaybackService extends Service {
    public static final String CHANNEL_ID = "tvquu_bg_playback";
    public static final int NOTIF_ID = 3401;

    public static final String ACTION_START = "com.zulhanpedia.tvquu.action.BG_START";
    public static final String ACTION_STOP = "com.zulhanpedia.tvquu.action.BG_STOP";
    public static final String EXTRA_TITLE = "extra_bg_title";
    public static final String EXTRA_SUBTITLE = "extra_bg_subtitle";
    public static final String EXTRA_TARGET = "extra_bg_target"; // "youtube" | "player"

    public interface StopListener {
        void onStopRequested();
    }

    private static volatile StopListener stopListener;
    private PowerManager.WakeLock wakeLock;

    public static void setStopListener(StopListener listener) {
        stopListener = listener;
    }

    public static void start(Context context, String title, String subtitle, String target) {
        if (context == null) return;
        try {
            Intent intent = new Intent(context, MediaPlaybackService.class);
            intent.setAction(ACTION_START);
            intent.putExtra(EXTRA_TITLE, title != null ? title : "TVQuu");
            intent.putExtra(EXTRA_SUBTITLE, subtitle != null ? subtitle : "Memutar di latar belakang");
            intent.putExtra(EXTRA_TARGET, target != null ? target : "youtube");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent);
            } else {
                context.startService(intent);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void stop(Context context) {
        if (context == null) return;
        try {
            context.stopService(new Intent(context, MediaPlaybackService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        ensureChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            StopListener listener = stopListener;
            if (listener != null) {
                listener.onStopRequested();
            }
            releaseWakeLock();
            try {
                stopForeground(true);
            } catch (Throwable ignored) {
            }
            stopSelf();
            return START_NOT_STICKY;
        }

        String title = intent != null ? intent.getStringExtra(EXTRA_TITLE) : "TVQuu";
        String subtitle = intent != null ? intent.getStringExtra(EXTRA_SUBTITLE) : "Memutar di latar belakang";
        String target = intent != null ? intent.getStringExtra(EXTRA_TARGET) : "youtube";
        if (title == null || title.isEmpty()) title = "TVQuu";
        if (subtitle == null || subtitle.isEmpty()) subtitle = "Memutar di latar belakang";

        Notification notification = buildNotification(title, subtitle, target);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, notification);
            }
        } catch (Throwable ignored) {
            try {
                startForeground(NOTIF_ID, notification);
            } catch (Throwable ignored2) {
                stopSelf();
                return START_NOT_STICKY;
            }
        }

        acquireWakeLock();
        return START_NOT_STICKY;
    }

    private Notification buildNotification(String title, String subtitle, String target) {
        Class<?> activityClass = "player".equals(target) ? PlayerActivity.class : YouTubePlayerActivity.class;
        Intent openIntent = new Intent(this, activityClass);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent openPending = PendingIntent.getActivity(this, 100, openIntent, pendingFlags);

        Intent stopIntent = new Intent(this, MediaPlaybackService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 101, stopIntent, pendingFlags);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(openPending)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Berhenti", stopPending)
                .build();
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Pemutaran Latar Belakang TVQuu",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("Menjaga audio & video YouTube / TV Live tetap berjalan saat di-minimize.");
            ch.setShowBadge(false);
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                if (pm != null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TVQuu:BgPlayback");
                    wakeLock.setReferenceCounted(false);
                }
            }
            if (wakeLock != null && !wakeLock.isHeld()) {
                wakeLock.acquire(4 * 60 * 60 * 1000L);
            }
        } catch (Exception ignored) {
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
