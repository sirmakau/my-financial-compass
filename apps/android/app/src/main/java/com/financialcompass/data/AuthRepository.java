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
    private final Context appContext;

    public AuthRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.store = new TokenStore(appContext);
    }

    public boolean isSignedIn() {
        return store.hasSession();
    }

    public String email() {
        return store.email();
    }

    /**
     * Auth outcomes. Registration (and an unverified sign-in) can come back as
     * "check your email", which the screens route to the code entry page.
     */
    public interface AuthCallback {
        void onSuccess();

        void onVerificationRequired(String email);

        void onError(String message);
    }

    public void signIn(String email, String password, AuthCallback callback) {
        submit("login", email, password, callback);
    }

    public void register(String email, String password, AuthCallback callback) {
        submit("register", email, password, callback);
    }

    /** Confirms the emailed 6-digit code and stores the session on success. */
    public void verifyEmail(String email, String code, ResultCallback<Void> callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject()
                        .put("email", email.trim())
                        .put("code", code.trim())
                        .put("device", device());
                ApiClient.Result result = ApiClient.post("/api/v1/auth/verify-email", body);
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                new OfflineCache(appContext).clear();
                persist(result.json);
                MAIN.post(() -> callback.onSuccess(null));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (JSONException e) {
                deliverError(callback, "The server returned an unexpected response.");
            }
        });
    }

    public void resendVerification(String email, ResultCallback<Void> callback) {
        EXECUTOR.execute(() -> {
            try {
                ApiClient.Result result = ApiClient.post("/api/v1/auth/resend-verification",
                        new JSONObject().put("email", email.trim()));
                if (!result.isSuccessful()) {
                    deliverError(callback, result.errorMessage);
                    return;
                }
                MAIN.post(() -> callback.onSuccess(null));
            } catch (IOException e) {
                deliverError(callback, ApiClient.networkError(e));
            } catch (JSONException e) {
                deliverError(callback, "The server returned an unexpected response.");
            }
        });
    }

    private void submit(String action, String email, String password, AuthCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject body = new JSONObject()
                        .put("email", email.trim())
                        .put("password", password)
                        .put("device", device());
                ApiClient.Result result = ApiClient.post("/api/v1/auth/" + action, body);

                if (result.status == 202
                        || (result.json != null && result.json.optBoolean("verificationRequired"))) {
                    MAIN.post(() -> callback.onVerificationRequired(email.trim()));
                    return;
                }
                if (!result.isSuccessful()) {
                    boolean unverified = result.status == 403
                            && result.errorMessage != null
                            && result.errorMessage.toLowerCase().contains("not verified");
                    if (unverified) {
                        MAIN.post(() -> callback.onVerificationRequired(email.trim()));
                    } else {
                        MAIN.post(() -> callback.onError(result.errorMessage));
                    }
                    return;
                }
                new OfflineCache(appContext).clear();
                persist(result.json);
                MAIN.post(callback::onSuccess);
            } catch (IOException e) {
                MAIN.post(() -> callback.onError(ApiClient.networkError(e)));
            } catch (JSONException e) {
                MAIN.post(() -> callback.onError("The server returned an unexpected response."));
            }
        });
    }

    /** Fire-and-forget server logout; the local session is always cleared. */
    public void signOut() {
        String refreshToken = store.refreshToken();
        store.clearSession();
        new OfflineCache(appContext).clear();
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
