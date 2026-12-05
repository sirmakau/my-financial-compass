package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parsed page from GET /api/v1/transactions. */
public final class TransactionsPage {

    public final List<Transaction> transactions;
    /** Rows matching the current filters. */
    public final int total;
    /** Rows across all filters, for the "x of y" page subtitle. */
    public final int allTotal;
    public final int limit;
    public final int offset;

    private TransactionsPage(JSONObject wrapper) {
        JSONArray rows = wrapper.optJSONArray("transactions");
        List<Transaction> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) {
                    parsed.add(new Transaction(row));
                }
            }
        }
        transactions = Collections.unmodifiableList(parsed);
        total = wrapper.optInt("total", parsed.size());
        allTotal = wrapper.optInt("allTotal", total);
        limit = wrapper.optInt("limit", parsed.size());
        offset = wrapper.optInt("offset", 0);
    }

    public static TransactionsPage fromJson(JSONObject wrapper) {
        return new TransactionsPage(wrapper);
    }
}
