package com.financialcompass;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.util.Log;

import com.financialcompass.data.ApiClient;
import com.financialcompass.data.TokenStore;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads the device's SMS inbox (content://sms) and forwards any new M-Pesa
 * messages to the server's sms-inbox webhook. This complements the
 * {@link MpesaSmsReceiver} broadcast receiver, which is unreliable on devices
 * where another app (e.g. Truecaller) aborts the SMS_RECEIVED broadcast.
 *
 * Deduplication is handled server-side (unique index on user + message hash),
 * so re-forwarding is safe. A local cursor (last processed SMS date) limits
 * how much is re-scanned.
 */
public final class MpesaSmsSync {

    private static final String TAG = "MpesaSmsSync";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Uri SMS_URI = Uri.parse("content://sms/inbox");
    private static final String PREFS = "mpesa_sms_sync";
    private static final String KEY_LAST_DATE = "last_date";

    private MpesaSmsSync() {}

    public static void syncAsync(Context context) {
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(() -> sync(app));
    }

    /**
     * Returns the ledger key, fetching or creating it with the signed-in session
     * when it is not stored yet, so background capture works without opening the
     * Messages tab first. Returns null when no key can be obtained.
     */
    public static String ensureLedgerKey(Context context) {
        Context app = context.getApplicationContext();
        TokenStore store;
        String key;
        try {
            store = new TokenStore(app);
            key = store.smsKey();
        } catch (Exception e) {
            Log.e(TAG, "Failed to open token store", e);
            return null;
        }
        if (key != null && !key.isEmpty()) {
            return key;
        }
        String access = store.accessToken();
        if (access == null || access.isEmpty()) {
            return null;
        }
        try {
            ApiClient.Result r = ApiClient.get("/api/v1/sms-inbox/key", access);
            if (r.isSuccessful() && r.json != null) {
                key = r.json.optString("token", null);
            }
            if (key == null || key.isEmpty()) {
                ApiClient.Result c = ApiClient.post("/api/v1/sms-inbox/key", new JSONObject(), access);
                if (c.isSuccessful() && c.json != null) {
                    key = c.json.optString("token", null);
                }
            }
            if (key != null && !key.isEmpty()) {
                store.saveSmsKey(key);
                Log.e(TAG, "Fetched/created ledger key from server.");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to fetch ledger key from server", e);
        }
        return key;
    }

    public static void sync(Context context) {
        Context app = context.getApplicationContext();
        String key = ensureLedgerKey(app);
        if (key == null || key.isEmpty()) {
            Log.e(TAG, "No ledger key available; skipping sync.");
            return;
        }
        Log.d(TAG, "Syncing with ledger key present.");

        long lastDate = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_DATE, 0L);
        // First run: only look at the last 24h to avoid flooding the inbox.
        if (lastDate == 0L) {
            lastDate = System.currentTimeMillis() - 24L * 60 * 60 * 1000;
        }

        Cursor cursor = null;
        long maxDate = lastDate;
        try {
            cursor = app.getContentResolver().query(
                    SMS_URI,
                    new String[]{"_id", "address", "body", "date"},
                    "date > ?",
                    new String[]{String.valueOf(lastDate)},
                    "date ASC");
            if (cursor == null) return;

            while (cursor.moveToNext()) {
                String address = cursor.getString(cursor.getColumnIndexOrThrow("address"));
                String body = cursor.getString(cursor.getColumnIndexOrThrow("body"));
                long date = cursor.getLong(cursor.getColumnIndexOrThrow("date"));
                if (body == null) body = "";
                if (MpesaSmsReceiver.isMpesaMessageStatic(address, body)) {
                    try {
                        JSONObject payload = new JSONObject();
                        payload.put("message", body.trim());
                        payload.put("sender", address == null ? JSONObject.NULL : address);
                        ApiClient.Result result = ApiClient.postWebhook(
                                "/api/v1/sms-inbox/webhook", payload, key);
                        Log.d(TAG, "Forwarded SMS to inbox, HTTP " + result.status);
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to forward SMS to inbox", e);
                    }
                }
                if (date > maxDate) maxDate = date;
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to read SMS inbox", e);
        } finally {
            if (cursor != null) cursor.close();
        }

        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong(KEY_LAST_DATE, maxDate).apply();
    }
}
