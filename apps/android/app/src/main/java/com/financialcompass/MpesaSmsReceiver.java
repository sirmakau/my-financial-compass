package com.financialcompass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.util.Log;

import com.financialcompass.data.ApiClient;
import com.financialcompass.data.TokenStore;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Captures incoming M-Pesa SMS messages on the device and forwards them to the
 * server's sms-inbox webhook, so the app no longer depends on Macrodroid.
 *
 * Only messages that look like M-Pesa traffic are forwarded, and only when the
 * user has generated a ledger key (stored locally after the Messages tab loads).
 */
public class MpesaSmsReceiver extends BroadcastReceiver {

    private static final String TAG = "MpesaSmsReceiver";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        final PendingResult pending = goAsync();
        EXECUTOR.execute(() -> {
            try {
                handle(appContext, intent);
            } catch (Exception e) {
                Log.e(TAG, "Failed to process incoming SMS", e);
            } finally {
                MpesaSmsSync.syncAsync(appContext);
                pending.finish();
            }
        });
    }

    private void handle(Context context, Intent intent) {
        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) {
            return;
        }

        StringBuilder body = new StringBuilder();
        String sender = null;
        for (SmsMessage msg : messages) {
            if (msg == null) continue;
            if (msg.getOriginatingAddress() != null) {
                sender = msg.getOriginatingAddress();
            }
            String text = msg.getMessageBody();
            if (text != null) {
                body.append(text);
            }
        }
        String fullBody = body.toString().trim();
        if (fullBody.isEmpty()) {
            return;
        }

        if (!isMpesaMessage(sender, fullBody)) {
            return;
        }

        TokenStore store = new TokenStore(context);
        String key = store.smsKey();
        if (key == null || key.isEmpty()) {
            Log.d(TAG, "No ledger key stored; skipping SMS forward.");
            return;
        }

        try {
            JSONObject payload = new JSONObject();
            payload.put("message", fullBody);
            payload.put("sender", sender == null ? JSONObject.NULL : sender);
            ApiClient.Result result = ApiClient.postWebhook("/api/v1/sms-inbox/webhook", payload, key);
            Log.d(TAG, "Forwarded SMS to inbox, HTTP " + result.status);
        } catch (Exception e) {
            Log.e(TAG, "Failed to forward SMS to inbox", e);
        }
    }

    public static boolean isMpesaMessageStatic(String sender, String body) {
        return isMpesaMessage(sender, body);
    }

    private static boolean isMpesaMessage(String sender, String body) {
        String s = sender == null ? "" : sender.toUpperCase();
        if (s.contains("MPESA") || s.contains("SAFARICOM") || s.contains("M-PESA")) {
            return true;
        }
        String lower = body.toLowerCase();
        boolean hasAmount = lower.contains("ksh") || lower.contains("kes");
        boolean mpesaKeyword = lower.contains("m-pesa") || lower.contains("mpesa")
                || lower.contains("fuliza") || lower.contains("received")
                || lower.contains("sent to") || lower.contains("paid to")
                || lower.contains("withdrawn") || lower.contains("transferred");
        return hasAmount && mpesaKeyword;
    }
}