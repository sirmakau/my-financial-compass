package com.financialcompass.sms;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.financialcompass.data.ApiClient;

import org.json.JSONObject;

import java.io.IOException;

/**
 * Delivers one M-Pesa message to {@code POST /api/v1/sms-inbox/webhook}.
 *
 * <p>The server is the authority: it parses the transaction code and
 * deduplicates, so a repeat answers 200 and this worker reports success. Only
 * transient failures (no connectivity, timeouts, 429, 5xx) are retried with
 * WorkManager's backoff; a rejected key or a bad request is permanent.
 *
 * <p>Logging is limited to status codes — never the message text, the sender,
 * balances or the ledger key.
 */
public class MpesaSmsWorker extends Worker {

    public static final String INPUT_BODY = "body";
    public static final String INPUT_SENDER = "sender";

    private static final String TAG = "MpesaSmsWorker";

    public MpesaSmsWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        String body = getInputData().getString(INPUT_BODY);
        String sender = getInputData().getString(INPUT_SENDER);
        if (body == null || body.trim().isEmpty()) {
            return Result.failure();
        }

        Context context = getApplicationContext();

        String key;
        try {
            key = LedgerKey.ensure(context);
        } catch (IOException e) {
            // Offline or the token refresh failed; try again later.
            return Result.retry();
        } catch (Exception e) {
            Log.e(TAG, "Could not resolve the ledger key");
            return Result.retry();
        }

        if (key == null || key.isEmpty()) {
            // Not signed in. The next app open re-enqueues the catch-up scan.
            Log.i(TAG, "No session; message left for the next catch-up scan");
            return Result.failure();
        }

        JSONObject payload = new JSONObject();
        try {
            payload.put("message", body.trim());
            payload.put("sender", sender == null ? JSONObject.NULL : sender);
        } catch (Exception e) {
            return Result.failure();
        }

        try {
            ApiClient.Result result = ApiClient.postWebhook("/api/v1/sms-inbox/webhook", payload, key);

            if (result.isSuccessful()) {
                Log.i(TAG, "Delivered, HTTP " + result.status);
                return Result.success();
            }

            if (result.status == 401 || result.status == 403 || result.status == 400) {
                // A rejected key, revoked access or an unparsable body will not
                // improve by retrying; the catch-up scan re-sends after sign-in.
                Log.w(TAG, "Rejected, HTTP " + result.status);
                return Result.failure();
            }

            Log.w(TAG, "Temporary failure, HTTP " + result.status);
            return Result.retry();
        } catch (IOException e) {
            Log.w(TAG, "Network failure; will retry");
            return Result.retry();
        }
    }
}
