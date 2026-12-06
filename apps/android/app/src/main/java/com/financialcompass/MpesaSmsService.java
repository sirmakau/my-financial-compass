package com.financialcompass;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;

/**
 * Keeps an eye on the device SMS inbox while the app is running and forwards
 * new M-Pesa messages to the server. Runs as a foreground service so it is not
 * killed immediately and so the ContentObserver keeps firing.
 */
public class MpesaSmsService extends Service {

    private static final String TAG = "MpesaSmsService";
    private static final String CHANNEL_ID = "mpesa_sms_sync";
    private static final int NOTIF_ID = 4217;

    private ContentObserver observer;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override
            public void onChange(boolean selfChange, Uri uri) {
                MpesaSmsSync.syncAsync(MpesaSmsService.this);
            }
        };
        try {
            getContentResolver().registerContentObserver(
                    Uri.parse("content://sms/"), true, observer);
        } catch (Exception e) {
            Log.e(TAG, "Failed to register SMS content observer", e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIF_ID, buildNotification());
        MpesaSmsSync.syncAsync(this);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (observer != null) {
            try {
                getContentResolver().unregisterContentObserver(observer);
            } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "M-Pesa SMS sync", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Monitors incoming M-Pesa SMS and forwards them to your ledger.");
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification buildNotification() {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("Monitoring M-Pesa SMS")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setOngoing(true)
                .build();
    }
}
