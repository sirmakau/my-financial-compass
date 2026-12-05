package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ParsedMpesa {
    public static final class Row {
        public final String mpesaRef;
        public final String subtype;
        public final double amount;
        public final String counterparty;
        public final String occurredAt;
        public final String description;
        public final String suggestedCategory;
        public final double confidence;
        public final String rawMessage;

        Row(JSONObject row) {
            mpesaRef = row.isNull("mpesaRef") ? null : row.optString("mpesaRef", null);
            subtype = row.optString("subtype", "expense");
            amount = row.optDouble("amount", 0);
            counterparty = row.isNull("counterparty") ? null : row.optString("counterparty", null);
            occurredAt = row.optString("occurredAt", "");
            description = row.optString("description", "");
            suggestedCategory = row.optString("suggestedCategory", "");
            confidence = row.optDouble("confidence", 0);
            rawMessage = row.optString("rawMessage", "");
        }
    }

    public final List<Row> transactions;
    public final List<String> warnings;
    public final List<String> errors;

    private ParsedMpesa(JSONObject json) {
        JSONArray rows = json.optJSONArray("transactions");
        List<Row> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) parsed.add(new Row(row));
            }
        }
        transactions = Collections.unmodifiableList(parsed);

        JSONArray w = json.optJSONArray("warnings");
        List<String> pw = new ArrayList<>();
        if (w != null) for (int i = 0; i < w.length(); i++) pw.add(w.optString(i, ""));
        warnings = Collections.unmodifiableList(pw);

        JSONArray e = json.optJSONArray("errors");
        List<String> pe = new ArrayList<>();
        if (e != null) for (int i = 0; i < e.length(); i++) pe.add(e.optString(i, ""));
        errors = Collections.unmodifiableList(pe);
    }

    public static ParsedMpesa fromJson(JSONObject json) {
        return new ParsedMpesa(json == null ? new JSONObject() : json);
    }
}
