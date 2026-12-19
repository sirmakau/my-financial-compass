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
        if (isUsable(key)) {
            return key;
        }

        String access = new AuthRepository(context).getValidAccessToken();
        if (access == null || access.isEmpty()) {
            return null;
        }

        ApiClient.Result existing = ApiClient.get("/api/v1/sms-inbox/key", access);
        if (existing.isSuccessful() && existing.json != null) {
            key = readToken(existing.json);
        }

        if (key == null) {
            ApiClient.Result created = ApiClient.post("/api/v1/sms-inbox/key", new JSONObject(), access);
            if (created.isSuccessful() && created.json != null) {
                key = readToken(created.json);
            }
        }

        if (isUsable(key)) {
            store.saveSmsKey(key);
            return key;
        }
        return null;
    }

    private static boolean isUsable(String key) {
        if (key == null) return false;
        String trimmed = key.trim();
        return !trimmed.isEmpty() && !"null".equals(trimmed);
    }

    /**
     * Reads the token, treating a JSON null as "no key". Android's JSONObject
     * turns a JSON null into the four-character string "null", which would be
     * sent as a real key and rejected with 401.
     */
    private static String readToken(JSONObject json) {
        if (json.isNull("token")) return null;
        String token = json.optString("token", "").trim();
        if (token.isEmpty() || "null".equals(token)) return null;
        return token;
    }
}
