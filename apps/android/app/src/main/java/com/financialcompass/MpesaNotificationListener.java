package com.financialcompass;

import android.app.Notification;
import android.content.Context;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.Log;

import com.financialcompass.data.ApiClient;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads M-Pesa notifications posted by the M-Pesa app and the SIM toolkit and
 * forwards them to the server's sms-inbox webhook, so the ledger can pick up
 * transactions that never reach the SMS inbox (for example when the M-Pesa app
 * is the only source of the notification).
 *
 * <p>Consent is the system notification-access grant: the service is only
 * connected once the user enables it in Settings, and the manifest declares
 * BIND_NOTIFICATION_LISTENER_SERVICE. Only the packages in
 * {@link #ALLOWED_PACKAGES} are read; everything else is ignored.
 *
 * <p>Text is deduplicated in memory because a single notification is posted
 * again whenever it is updated. The server also deduplicates by message hash,
 * so a repeated forward is harmless after a process restart.
 */
public class MpesaNotificationListener extends NotificationListenerService {

    private static final String TAG = "MpesaNotificationListener";

    /** Packages that may post M-Pesa transaction details. Nothing else is read. */
    private static final String[] ALLOWED_PACKAGES = {
            "com.safaricom.mpesa.lifestyle", // M-PESA app (installed on the test device)
            "com.safaricom.mpesa.app",       // other M-PESA app builds
            "com.android.stk",               // SIM toolkit
            "com.android.stk2",              // dual-SIM toolkit
    };

    private static final int MAX_REMEMBERED = 40;
    private static final long DEDUPE_WINDOW_MS = 10L * 60L * 1000L;

    private static final Map<String, Long> RECENT = new LinkedHashMap<String, Long>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
            return size() > MAX_REMEMBERED;
        }
    };

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onListenerConnected() {
        Log.d(TAG, "Listener connected; notification access is granted.");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) {
            return;
        }
        final String packageName = sbn.getPackageName();
        if (!isAllowedPackage(packageName)) {
            return;
        }

        final String body = extractText(sbn.getNotification());
        Log.d(TAG, "Notification from " + packageName + ": "
                + (body.isEmpty() ? "<no text extras>" : body));
        if (TextUtils.isEmpty(body)) {
            return;
        }
        if (!MpesaSmsReceiver.isMpesaMessageStatic(packageName, body)) {
            return;
        }
        if (isDuplicate(body)) {
            return;
        }

        final Context app = getApplicationContext();
        EXECUTOR.execute(() -> forward(app, packageName, body));
    }

    private static boolean isAllowedPackage(String packageName) {
        if (packageName == null) {
            return false;
        }
        for (String allowed : ALLOWED_PACKAGES) {
            if (allowed.equals(packageName)) {
                return true;
            }
        }
        return false;
    }

    /** Title, text and expanded text, in that order, joined into one message. */
    private static String extractText(Notification notification) {
        Bundle extras = notification.extras;
        if (extras == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        append(sb, extras.getCharSequence(Notification.EXTRA_TITLE));
        append(sb, extras.getCharSequence(Notification.EXTRA_TEXT));
        append(sb, extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        return sb.toString().trim();
    }

    private static void append(StringBuilder sb, CharSequence value) {
        if (value == null) {
            return;
        }
        String text = value.toString().trim();
        if (text.isEmpty() || sb.indexOf(text) >= 0) {
            return;
        }
        if (sb.length() > 0) {
            sb.append('\n');
        }
        sb.append(text);
    }

    private static boolean isDuplicate(String body) {
        long now = System.currentTimeMillis();
        synchronized (RECENT) {
            Long seen = RECENT.get(body);
            if (seen != null && now - seen < DEDUPE_WINDOW_MS) {
                return true;
            }
            RECENT.put(body, now);
        }
        return false;
    }

    private static void forward(Context context, String sender, String body) {
        String key = MpesaSmsSync.ensureLedgerKey(context);
        if (key == null || key.isEmpty()) {
            Log.d(TAG, "No ledger key available; skipping notification forward.");
            return;
        }
        try {
            JSONObject payload = new JSONObject();
            payload.put("message", body);
            payload.put("sender", sender);
            ApiClient.Result result = ApiClient.postWebhook("/api/v1/sms-inbox/webhook", payload, key);
            Log.d(TAG, "Forwarded notification to inbox, HTTP " + result.status);
        } catch (Exception e) {
            Log.e(TAG, "Failed to forward notification to inbox", e);
        }
    }
}
