package com.financialcompass.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Parsed /api/v1/dashboard/summary payload. */
public final class DashboardSummary {

    public final double netWorth;
    public final double cash;
    public final double investments;
    public final double debt;
    public final double receivables;

    public final double mpesaCash;
    public final double fulizaOwed;
    public final double fulizaLimit;
    public final double mpesaAvailable;
    public final boolean hasFuliza;
    public final boolean hasAccounts;

    public final double incomeThisMonth;
    public final double expensesThisMonth;
    public final double netThisMonth;

    public final List<RecentTransaction> recentTransactions;

    private DashboardSummary(JSONObject summary) {
        netWorth = summary.optDouble("netWorth", 0);
        JSONObject totals = summary.optJSONObject("totals");
        cash = totals == null ? 0 : totals.optDouble("cash", 0);
        investments = totals == null ? 0 : totals.optDouble("investment", 0);
        debt = totals == null ? 0 : totals.optDouble("debt", 0);
        receivables = totals == null ? 0 : totals.optDouble("receivable", 0);

        JSONObject mpesa = summary.optJSONObject("mpesa");
        mpesaCash = mpesa == null ? 0 : mpesa.optDouble("cash", 0);
        fulizaOwed = mpesa == null ? 0 : mpesa.optDouble("fulizaOwed", 0);
        fulizaLimit = mpesa == null ? 0 : mpesa.optDouble("fulizaLimit", 0);
        mpesaAvailable = mpesa == null ? 0 : mpesa.optDouble("available", 0);
        hasFuliza = mpesa != null && mpesa.optBoolean("hasFuliza", false);
        hasAccounts = summary.optBoolean("hasAccounts", false);

        JSONObject month = summary.optJSONObject("month");
        incomeThisMonth = month == null ? 0 : month.optDouble("income", 0);
        expensesThisMonth = month == null ? 0 : month.optDouble("expense", 0);
        netThisMonth = month == null ? 0 : month.optDouble("net", 0);

        JSONArray rows = summary.optJSONArray("recentTransactions");
        List<RecentTransaction> parsed = new ArrayList<>();
        if (rows != null) {
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row != null) {
                    parsed.add(new RecentTransaction(
                            row.optString("id", ""),
                            row.optString("title", "Transaction"),
                            row.optDouble("amount", 0),
                            row.optString("occurredAt", "")));
                }
            }
        }
        recentTransactions = Collections.unmodifiableList(parsed);
    }

    public static DashboardSummary fromJson(JSONObject wrapper) {
        JSONObject summary = wrapper.optJSONObject("summary");
        return new DashboardSummary(summary == null ? new JSONObject() : summary);
    }

    public static final class RecentTransaction {
        public final String id;
        public final String title;
        public final double amount;
        public final String occurredAt;

        RecentTransaction(String id, String title, double amount, String occurredAt) {
            this.id = id;
            this.title = title;
            this.amount = amount;
            this.occurredAt = occurredAt;
        }
    }
}
