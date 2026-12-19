package com.financialcompass.data;

import com.financialcompass.BuildConfig;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Thin HTTP layer over the Express API. Every Android screen talks to the same
 * server the web app will use; there is no separate mobile backend.
 */
public final class ApiClient {

    public static final String BASE_URL = BuildConfig.API_BASE_URL;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build();

    private ApiClient() {
    }

    public static final class Result {
        public final int status;
        public final JSONObject json;
        public final String errorMessage;

        Result(int status, JSONObject json, String errorMessage) {
            this.status = status;
            this.json = json;
            this.errorMessage = errorMessage;
        }

        public boolean isSuccessful() {
            return status >= 200 && status < 300;
        }
    }

    public static Result post(String path, JSONObject body) throws IOException {
        return post(path, body, null);
    }

    public static Result postWebhook(String path, JSONObject body, String ledgerKey) throws IOException {
        Request.Builder builder = new Request.Builder()
                .url(BASE_URL + path)
                .post(RequestBody.create(body.toString(), JSON))
                .header("Accept", "application/json")
                .header("x-ledger-key", ledgerKey);
        return execute(builder.build());
    }

    public static Result post(String path, JSONObject body, String accessToken) throws IOException {
        Request.Builder builder = new Request.Builder()
                .url(BASE_URL + path)
                .post(RequestBody.create(body.toString(), JSON))
                .header("Accept", "application/json");
        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        return execute(builder.build());
    }

    public static Result patch(String path, JSONObject body, String accessToken) throws IOException {
        Request.Builder builder = new Request.Builder()
                .url(BASE_URL + path)
                .patch(RequestBody.create(body.toString(), JSON))
                .header("Accept", "application/json");
        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        return execute(builder.build());
    }

    public static Result get(String path, String accessToken) throws IOException {
        Request request = new Request.Builder()
                .url(BASE_URL + path)
                .get()
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .build();
        return execute(request);
    }

    public static Result delete(String path, String accessToken) throws IOException {
        Request request = new Request.Builder()
                .url(BASE_URL + path)
                .delete()
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .build();
        return execute(request);
    }

    private static Result execute(Request request) throws IOException {
        try (Response response = CLIENT.newCall(request).execute()) {
            ResponseBody body = response.body();
            String raw = body == null ? "" : body.string();
            JSONObject json = null;
            if (!raw.isEmpty()) {
                try {
                    json = new JSONObject(raw);
                } catch (JSONException ignored) {
                    // Non-JSON error pages still surface through the HTTP status.
                }
            }
            return new Result(response.code(), json, errorMessage(json, response.code()));
        }
    }

    private static String errorMessage(JSONObject json, int status) {
        if (json != null) {
            JSONObject error = json.optJSONObject("error");
            if (error != null) {
                String message = error.optString("message", "");
                if (!message.isEmpty()) {
                    return message;
                }
            }
        }
        if (status == 401) {
            return "Your session has expired. Please sign in again.";
        }
        return "The server returned an error (HTTP " + status + ").";
    }

    /** Human-readable failure for transport problems, including the host we tried. */
    public static String networkError(IOException error) {
        return "Cannot reach the server at " + BASE_URL + ". " + error.getMessage();
    }
}
