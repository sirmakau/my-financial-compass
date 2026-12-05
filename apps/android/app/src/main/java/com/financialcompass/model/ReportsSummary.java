package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ReportsSummary {

    public static final class Receivable {
        public final String id;
        public final String name;
        public final String subtype;
        public final double balance;
        public final int daysOutstanding;

        Receivable(JSONObject row) {
            id = row.optString("id", "");
            name = row.optString("name", "Account");
            subtype = row.isNull("subtype") ? null : row.optString("subtype", null);
            balance = row.optDouble("balance", 0);
            daysOutstanding = row.optInt("daysOutstanding", 0);
        }
    }

    public final double bucket030;
    public final double bucket3160;
    public final double bucket6190;
    public final double bucket90Plus;
    public final List<Receivable> receivables;
    public final List<String> insights;

    private ReportsSummary(JSONObject json) {
        JSONObject buckets = json.optJSONObject("buckets");
        bucket030 = buckets == null ? 0 : buckets.optDouble("0-30", 0);
        bucket3160 = buckets == null ? 0 : buckets.optDouble("31-60", 0);
        bucket6190 = buckets == null ? 0 : buckets.optDouble("61-90", 0);
        bucket90Plus = buckets == null ? 0 : buckets.optDouble("90+", 0);

        JSONArray rows = json.optJSONArray("receivables");
        List<Receivable> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) parsed.add(new Receivable(row));
            }
        }
        receivables = Collections.unmodifiableList(parsed);

        JSONArray ins = json.optJSONArray("insights");
        List<String> parsedInsights = new ArrayList<>();
        if (ins != null) {
            for (int i = 0; i < ins.length(); i++) {
                String value = ins.optString(i, "");
                if (!value.isEmpty()) parsedInsights.add(value);
            }
        }
        insights = Collections.unmodifiableList(parsedInsights);
    }

    public static ReportsSummary fromJson(JSONObject json) {
        return new ReportsSummary(json == null ? new JSONObject() : json);
    }
}
