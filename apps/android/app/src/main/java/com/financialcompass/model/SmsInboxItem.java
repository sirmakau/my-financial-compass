package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SmsInboxItem {
    public final String id;
    public final String body;
    public final String sender;
    public final String receivedAt;

    SmsInboxItem(JSONObject row) {
        id = row.optString("id", "");
        body = row.optString("body", "");
        sender = row.isNull("sender") ? null : row.optString("sender", null);
        receivedAt = row.optString("receivedAt", "");
    }

    public static List<SmsInboxItem> listFromJson(JSONObject wrapper) {
        JSONArray rows = wrapper.optJSONArray("items");
        List<SmsInboxItem> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) parsed.add(new SmsInboxItem(row));
            }
        }
        return Collections.unmodifiableList(parsed);
    }
}
