package com.financialcompass.sms;

import android.content.Context;

import com.financialcompass.data.ApiClient;
import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.TokenStore;

import org.json.JSONObject;

import java.io.IOException;

/**
 * Resolves the ledger key used to post messages to the inbox webhook. The key is
 * cached in the encrypted store; when it is missing it is fetched (or created)
 * with the signed-in session so capture works before the Messages screen is
 * opened. The key is never logged.
 */
public final class LedgerKey {

    private LedgerKey() {}

    /** Returns the ledger key, or null when there is no signed-in session. */
    public static String ensure(Context context) throws IOException {
        TokenStore store = new TokenStore(context);
        String key = store.smsKey();
        if (key != null && !key.isEmpty()) {
            return key;
        }

        String access = new AuthRepository(context).getValidAccessToken();
        if (access == null || access.isEmpty()) {
            return null;
        }

        ApiClient.Result existing = ApiClient.get("/api/v1/sms-inbox/key", access);
        if (existing.isSuccessful() && existing.json != null) {
            key = existing.json.optString("token", null);
        }

        if (key == null || key.isEmpty()) {
            ApiClient.Result created = ApiClient.post("/api/v1/sms-inbox/key", new JSONObject(), access);
            if (created.isSuccessful() && created.json != null) {
                key = created.json.optString("token", null);
            }
        }

        if (key != null && !key.isEmpty()) {
            store.saveSmsKey(key);
        }
        return key;
    }
}
