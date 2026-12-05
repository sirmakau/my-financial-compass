package com.financialcompass.data;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Owns the auth lifecycle against /api/v1/auth: register, login, refresh and
 * logout. Tokens live in {@link TokenStore}; access tokens are refreshed a
 * minute before expiry so screen loads do not race the clock.
 */
public final class AuthRepository {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long REFRESH_SKEW_MS = 60_000L;

    private final TokenStore store;

    public AuthRepository(Context context) {
        this.store = new TokenStore(context.getApplicationContext());
    }

    public boolean isSignedIn() {
        return store.hasSession();
    }

    public String email() {
        return store.email();
    }

    public void signIn(String email, String password, ResultCallback<Void> callback) {
        submit("login", email, password, callback);
    }

    public void register(String email, String password, ResultCallback<Void> callback) {
        submit("register", email, password, callback);
    }

    private void submit(String action, String email, String password, ResultCallback<Void> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject()
                        .put("email", email.trim())
                        .put("password", password)
                        .put("device", device());
                ApiClient.Result result = ApiClient.post("/api/v1/auth/" + action, body);
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                persist(result.json);
                MAIN.post(() -> callback.onSuccess(null));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (JSONException e) {
                deliverError(callback, "The server returned an unexpected response.");
            }
        });
    }

    /** Fire-and-forget server logout; the local session is always cleared. */
    public void signOut() {
        String refreshToken = store.refreshToken();
        store.clearSession();
        if (refreshToken == null) {
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                ApiClient.post("/api/v1/auth/logout", new JSONObject().put("refreshToken", refreshToken));
            } catch (IOException | JSONException ignored) {
                // Local sign-out has already happened; the refresh token expires server-side.
            }
        });
    }

    /**
     * Returns a usable access token, refreshing first if it is missing or close
     * to expiry. Call from a background thread.
     */
    public synchronized String getValidAccessToken() throws IOException {
        String token = store.accessToken();
        if (token == null || store.accessExpiresAt() - System.currentTimeMillis() < REFRESH_SKEW_MS) {
            return refreshBlocking();
        }
        return token;
    }

    /** Forces a refresh after a 401; clears the session if the server rejects it. */
    public synchronized String refreshAccessToken() throws IOException {
        return refreshBlocking();
    }

    private String refreshBlocking() throws IOException {
        String refreshToken = store.refreshToken();
        if (refreshToken == null) {
            throw new IOException("You are signed out.");
        }
        try {
            ApiClient.Result result = ApiClient.post("/api/v1/auth/refresh",
                    new JSONObject().put("refreshToken", refreshToken).put("device", device()));
            if (!result.isSuccessful()) {
                store.clearSession();
                throw new IOException(result.errorMessage);
            }
            persist(result.json);
            return store.accessToken();
        } catch (JSONException e) {
            throw new IOException("The server returned an unexpected response.", e);
        }
    }

    private void persist(JSONObject payload) throws JSONException {
        JSONObject user = payload.getJSONObject("user");
        store.saveSession(
                payload.getString("accessToken"),
                payload.getString("refreshToken"),
                user.optString("email", ""),
                user.optString("id", ""),
                payload.optLong("expiresIn", 900L));
    }

    private JSONObject device() throws JSONException {
        return new JSONObject()
                .put("id", store.deviceId())
                .put("platform", "android")
                .put("label", Build.MANUFACTURER + " " + Build.MODEL);
    }

    private static void deliverError(ResultCallback<Void> callback, String message) {
        MAIN.post(() -> callback.onError(message));
    }
}
