package com.financialcompass.sms;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.Telephony;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads recent M-Pesa messages from the phone SMS database (the same inbox the
 * Messages app uses) so the user can import old messages without waiting for a
 * live broadcast. Only messages from the MPESA sender are returned.
 *
 * <p>M-Pesa sends a second, Fuliza message with the same transaction code as
 * the payment. Both are grouped so one transaction appears once and the user
 * does not import it twice.
 */
public final class PhoneSms {

    /** Number of recent transactions the import list shows. */
    public static final int DEFAULT_LIMIT = 20;

    private PhoneSms() {}

    /** One M-Pesa transaction from the phone inbox. */
    public static final class Entry {
        public final long date;
        public final String body;
        public final String sender;
        public final String code;
        public final boolean fuliza;

        Entry(long date, String body, String sender, String code, boolean fuliza) {
            this.date = date;
            this.body = body;
            this.sender = sender;
            this.code = code;
            this.fuliza = fuliza;
        }
    }

    private static final class Raw {
        final long date;
        final String body;
        final String sender;

        Raw(long date, String body, String sender) {
            this.date = date;
            this.body = body;
            this.sender = sender;
        }
    }

    private static final class Group {
        Raw primary;
        Raw fallback;
    }

    /** True when the app may read the phone SMS inbox. */
    public static boolean canRead(Context context) {
        return context != null
                && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Returns up to {@code limit} latest M-Pesa/Fuliza transactions, newest first. */
    public static List<Entry> latestMpesa(Context context, int limit) {
        if (context == null || limit <= 0) return new ArrayList<>();
        return group(readInbox(context.getContentResolver()), limit);
    }

    private static List<Raw> readInbox(ContentResolver resolver) {
        List<Raw> rows = new ArrayList<>();
        Cursor cursor = null;
        try {
            String[] projection = {
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
            };
            cursor = resolver.query(
                    Telephony.Sms.Inbox.CONTENT_URI,
                    projection,
                    Telephony.Sms.ADDRESS + " = ?",
                    new String[]{"MPESA"},
                    Telephony.Sms.DATE + " DESC");
            while (cursor != null && cursor.moveToNext()) {
                String address = cursor.getString(0);
                String body = cursor.getString(1);
                long date = cursor.getLong(2);
                if (body == null || body.trim().isEmpty()) continue;
                if (!MpesaSms.isMpesaSender(address)) continue;
                rows.add(new Raw(date, body.trim(), address));
            }
        } catch (Exception ignored) {
            // No permission, no SMS provider or a read error: show an empty list.
        } finally {
            if (cursor != null) cursor.close();
        }
        return rows;
    }

    /** Newest rows are grouped by transaction code; each code keeps one message. */
    static List<Entry> group(List<Raw> rows, int limit) {
        Map<String, Group> groups = new LinkedHashMap<>();
        for (Raw row : rows) {
            String code = MpesaSms.transactionCode(row.body);
            String key = code != null ? code : MpesaSms.workName(null, row.body);
            Group group = groups.get(key);
            if (group == null) {
                group = new Group();
                groups.put(key, group);
            }
            boolean followUp = isFulizaFeeMessage(row.body);
            if (!followUp && group.primary == null) {
                group.primary = row;
            } else if (group.fallback == null) {
                group.fallback = row;
            }
        }

        List<Entry> out = new ArrayList<>();
        for (Map.Entry<String, Group> item : groups.entrySet()) {
            Group group = item.getValue();
            Raw chosen = group.primary != null ? group.primary : group.fallback;
            if (chosen == null) continue;
            String body = chosen.body.trim();
            String code = MpesaSms.transactionCode(body);
            out.add(new Entry(
                    chosen.date,
                    body,
                    chosen.sender,
                    code,
                    body.toLowerCase(Locale.ROOT).contains("fuliza")));
            if (out.size() >= limit) break;
        }
        return out;
    }

    /** The second Fuliza SMS repeats the payment code; it is not a new payment. */
    private static boolean isFulizaFeeMessage(String body) {
        return body.toLowerCase(Locale.ROOT).contains("fuliza m-pesa amount is");
    }
}
