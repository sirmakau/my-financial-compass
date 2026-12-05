package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parsed /api/v1/accounts payload. */
public final class Account {

    public final String id;
    public final String name;
    public final String type;
    public final String subtype;
    public final double balance;
    public final double creditLimit;
    public final boolean hasCreditLimit;
    public final double interestRate;
    public final boolean hasInterestRate;
    public final String notes;
    public final String lastInterestAccruedAt;
    public final String createdAt;

    private Account(JSONObject row) {
        id = row.optString("id", "");
        name = row.optString("name", "Account");
        type = row.optString("type", "cash");
        subtype = row.isNull("subtype") ? null : row.optString("subtype", null);
        balance = row.optDouble("balance", 0);
        hasCreditLimit = !row.isNull("creditLimit") && row.has("creditLimit");
        creditLimit = hasCreditLimit ? row.optDouble("creditLimit", 0) : 0;
        hasInterestRate = !row.isNull("interestRate") && row.has("interestRate");
        interestRate = hasInterestRate ? row.optDouble("interestRate", 0) : 0;
        notes = row.isNull("notes") ? null : row.optString("notes", null);
        lastInterestAccruedAt = row.isNull("lastInterestAccruedAt") ? null : row.optString("lastInterestAccruedAt", null);
        createdAt = row.optString("createdAt", "");
    }

    /** Accounts arrive as {"accounts":[...]}; a bare account arrives as {"account":{...}}. */
    public static List<Account> listFromJson(JSONObject wrapper) {
        JSONArray rows = wrapper.optJSONArray("accounts");
        List<Account> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) {
                    parsed.add(new Account(row));
                }
            }
        }
        return Collections.unmodifiableList(parsed);
    }

    public static Account fromJson(JSONObject wrapper) {
        JSONObject account = wrapper.optJSONObject("account");
        return new Account(account == null ? new JSONObject() : account);
    }
}
