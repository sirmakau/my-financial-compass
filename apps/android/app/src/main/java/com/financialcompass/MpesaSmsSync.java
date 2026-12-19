package com.financialcompass;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.financialcompass.sms.MpesaSms;
import com.financialcompass.sms.SmsQueue;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Catch-up scan of the device inbox, so an M-Pesa message that the live
 * broadcast never delivered (app force-stopped, broadcast aborted, permission
 * granted after arrival) is still picked up.
 *
 * <p>Runs on first launch and on every app open. Each M-Pesa message is queued
 * through {@link SmsQueue}, the same path the live receiver uses, and the server
 * deduplicates by transaction code, so re-scanning a window is harmless.
 *
 * <p>Only MPESA-sender messages are queued. Message text and senders are never
 * logged.
 */
public final class MpesaSmsSync {

    private static final String TAG = "MpesaSmsSync";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Uri SMS_URI = Uri.parse("content://sms/inbox");
    private static final String PREFS = "mpesa_sms_sync";
    private static final String KEY_LAST_DATE = "last_date";

    /** How far back the first ever scan looks. */
    private static final long FIRST_RUN_LOOKBACK_MS = 30L * 24L * 60L * 60L * 1000L;
    /** Re-read the previous day's messages each time, to cover a failed delivery. */
    private static final long OVERLAP_MS = 24L * 60L * 60L * 1000L;

    private MpesaSmsSync() {}

    public static void catchUpAsync(Context context) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> catchUp(app));
    }

    /** Scans recent inbox messages and queues the M-Pesa ones. */
    public static void catchUp(Context context) {
        if (!canReadSms(context)) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long lastScan = prefs.getLong(KEY_LAST_DATE, 0L);
        long since = lastScan == 0L
                ? System.currentTimeMillis() - FIRST_RUN_LOOKBACK_MS
                : lastScan - OVERLAP_MS;

        int queued = 0;
        long newest = lastScan;
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(
                    SMS_URI,
                    new String[]{"address", "body", "date"},
                    "date > ?",
                    new String[]{String.valueOf(since)},
                    "date ASC");
            if (cursor == null) return;

            while (cursor.moveToNext()) {
                String address = cursor.getString(cursor.getColumnIndexOrThrow("address"));
                String body = cursor.getString(cursor.getColumnIndexOrThrow("body"));
                long date = cursor.getLong(cursor.getColumnIndexOrThrow("date"));

                if (date > newest) newest = date;
                if (!MpesaSms.isMpesaSender(address)) continue;
                if (body == null || body.trim().isEmpty()) continue;

                SmsQueue.enqueue(context, body, address);
                queued++;
            }
        } catch (Exception e) {
            Log.e(TAG, "Inbox scan failed");
            return;
        } finally {
            if (cursor != null) cursor.close();
        }

        // Advance only after the scan completed, so a failure re-reads the window.
        prefs.edit().putLong(KEY_LAST_DATE, Math.max(newest, System.currentTimeMillis())).apply();
        Log.i(TAG, "Catch-up queued " + queued + " message(s)");
    }

    private static boolean canReadSms(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }
}
