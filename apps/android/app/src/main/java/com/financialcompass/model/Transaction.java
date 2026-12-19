package com.financialcompass.model;

import org.json.JSONObject;

/** One row from GET /api/v1/transactions. */
public final class Transaction {

    public final String id;
    public final String accountId;
    public final String accountName;
    public final String categoryId;
    public final String description;
    public final String counterparty;
    public final String mpesaRef;
    public final double amount;
    public final String source;
    public final String status;
    public final String occurredAt;

    Transaction(JSONObject row) {
        id = row.optString("id", "");
        accountId = row.isNull("accountId") ? null : row.optString("accountId", null);
        accountName = row.isNull("accountName") ? null : row.optString("accountName", null);
        categoryId = row.isNull("categoryId") ? null : row.optString("categoryId", null);
        description = row.isNull("description") ? null : row.optString("description", null);
        counterparty = row.isNull("counterparty") ? null : row.optString("counterparty", null);
        mpesaRef = row.isNull("mpesaRef") ? null : row.optString("mpesaRef", null);
        amount = row.optDouble("amount", 0);
        source = row.optString("source", "manual");
        status = row.optString("status", "completed");
        occurredAt = row.optString("occurredAt", "");
    }

    /** Web row headline: counterparty first, then description, then a dash. */
    public String title() {
        if (counterparty != null && !counterparty.isEmpty()) {
            return counterparty;
        }
        if (description != null && !description.isEmpty()) {
            return description;
        }
        return "—";
    }

    /** Secondary line, shown only when both counterparty and description exist. */
    public String subtitle() {
        if (counterparty != null && !counterparty.isEmpty()
                && description != null && !description.isEmpty()) {
            return description;
        }
        return null;
    }
}
