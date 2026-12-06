package com.financialcompass.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.UUID;

/**
 * Access and refresh tokens are stored in EncryptedSharedPreferences, keyed by a
 * hardware-backed master key where the device supports one. Nothing is kept in
 * plain SharedPreferences or on disk outside the encrypted store.
 */
public final class TokenStore {

    private static final String FILE_NAME = "ledger_auth";
    private static final String KEY_ACCESS = "access_token";
    private static final String KEY_REFRESH = "refresh_token";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_EXPIRES_AT = "access_expires_at";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_SMS_KEY = "sms_key";

    private final SharedPreferences prefs;

    public TokenStore(Context context) {
        try {
            MasterKey masterKey = new MasterKey.Builder(context.getApplicationContext())
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            prefs = EncryptedSharedPreferences.create(
                    context.getApplicationContext(),
                    FILE_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Unable to open the encrypted token store", e);
        }
    }

    public boolean hasSession() {
        return nonEmpty(prefs.getString(KEY_REFRESH, null));
    }

    public String accessToken() {
        return prefs.getString(KEY_ACCESS, null);
    }

    public String refreshToken() {
        return prefs.getString(KEY_REFRESH, null);
    }

    public String email() {
        return prefs.getString(KEY_EMAIL, null);
    }

    public long accessExpiresAt() {
        return prefs.getLong(KEY_EXPIRES_AT, 0L);
    }

    public String smsKey() {
        return prefs.getString(KEY_SMS_KEY, null);
    }

    public void saveSmsKey(String smsKey) {
        if (smsKey == null || smsKey.isEmpty()) {
            prefs.edit().remove(KEY_SMS_KEY).apply();
        } else {
            prefs.edit().putString(KEY_SMS_KEY, smsKey).apply();
        }
    }

    public String deviceId() {
        String existing = prefs.getString(KEY_DEVICE_ID, null);
        if (nonEmpty(existing)) {
            return existing;
        }
        String generated = UUID.randomUUID().toString();
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply();
        return generated;
    }

    public void saveSession(String accessToken, String refreshToken, String email,
                            String userId, long expiresInSeconds) {
        prefs.edit()
                .putString(KEY_ACCESS, accessToken)
                .putString(KEY_REFRESH, refreshToken)
                .putString(KEY_EMAIL, email)
                .putString(KEY_USER_ID, userId)
                .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + expiresInSeconds * 1000L)
                .apply();
    }

    public void clearSession() {
        // Keep the device id so sessions on the server stay tied to this install.
        String deviceId = prefs.getString(KEY_DEVICE_ID, null);
        prefs.edit().clear().apply();
        if (deviceId != null) {
            prefs.edit().putString(KEY_DEVICE_ID, deviceId).apply();
        }
    }

    private static boolean nonEmpty(String value) {
        return value != null && !value.isEmpty();
    }
}
