package com.financialcompass.data;

import android.content.Context;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Saves the last successful GET response for each API path in app-private
 * storage so screens can still show saved data when there is no network.
 * The cache is cleared on sign-out and on a new sign-in.
 */
final class OfflineCache {

    private static final String TAG = "OfflineCache";
    private static final String DIR_NAME = "offline-cache";
    private static final int MAX_KEY_LENGTH = 80;

    private final File dir;

    OfflineCache(Context context) {
        this.dir = new File(context.getApplicationContext().getFilesDir(), DIR_NAME);
    }

    void write(String path, JSONObject json) {
        if (json == null) {
            return;
        }
        try {
            if (!dir.exists() && !dir.mkdirs()) {
                return;
            }
            try (FileOutputStream out = new FileOutputStream(new File(dir, fileName(path)))) {
                out.write(json.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            Log.w(TAG, "Could not save an offline copy for " + path, e);
        }
    }

    JSONObject read(String path) {
        File file = new File(dir, fileName(path));
        if (!file.isFile()) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return new JSONObject(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    void clear() {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    /** A short, filesystem-safe name that still keeps the request parameters apart. */
    private static String fileName(String path) {
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < path.length() && safe.length() < MAX_KEY_LENGTH; i++) {
            char c = path.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z')
                    || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '-' || c == '_';
            safe.append(allowed ? c : '_');
        }
        return Integer.toHexString(path.hashCode()) + "-" + safe + ".json";
    }
}
