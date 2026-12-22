package com.financialcompass.util;

import com.financialcompass.model.Category;
import com.financialcompass.model.Transaction;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Builds the same two series the web dashboard sends to Recharts: a 30-day
 * cash-flow series and the top spending categories with an "Other" bucket.
 */
public final class ChartData {

    private ChartData() {
    }

    public static final class CashFlowSeries {
        public final String[] labels;
        public final double[] inflow;
        public final double[] outflow;
        public final double[] net;

        CashFlowSeries(String[] labels, double[] inflow, double[] outflow) {
            this.labels = labels;
            this.inflow = inflow;
            this.outflow = outflow;
            this.net = new double[labels.length];
            for (int i = 0; i < labels.length; i++) {
                this.net[i] = inflow[i] - outflow[i];
            }
        }

        public double maxInOrOut() {
            double max = 0;
            for (int i = 0; i < labels.length; i++) {
                max = Math.max(max, Math.max(inflow[i], outflow[i]));
            }
            return max;
        }

        public boolean hasData() {
            return maxInOrOut() > 0;
        }
    }

    /** Last 30 days, UTC, matching the web chart. */
    public static CashFlowSeries buildCashFlow(List<Transaction> transactions) {
        String[] keys = new String[30];
        String[] labels = new String[30];
        double[] inflow = new double[30];
        double[] outflow = new double[30];

        TimeZone utc = TimeZone.getTimeZone("UTC");
        Calendar day = Calendar.getInstance(utc);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        day.add(Calendar.DAY_OF_MONTH, -29);

        SimpleDateFormat keyFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        keyFormat.setTimeZone(utc);
        SimpleDateFormat labelFormat = new SimpleDateFormat("MMM dd", Locale.US);
        labelFormat.setTimeZone(utc);

        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < 30; i++) {
            Date d = day.getTime();
            keys[i] = keyFormat.format(d);
            labels[i] = labelFormat.format(d);
            index.put(keys[i], i);
            day.add(Calendar.DAY_OF_MONTH, 1);
        }

        if (transactions != null) {
            for (Transaction t : transactions) {
                if (t.occurredAt == null || t.occurredAt.length() < 10) {
                    continue;
                }
                Integer i = index.get(t.occurredAt.substring(0, 10));
                if (i == null) {
                    continue;
                }
                if (t.amount >= 0) {
                    inflow[i] += t.amount;
                } else {
                    outflow[i] += Math.abs(t.amount);
                }
            }
        }
        return new CashFlowSeries(labels, inflow, outflow);
    }

    public static final class SpendingSlice {
        public final String name;
        public final double value;

        SpendingSlice(String name, double value) {
            this.name = name;
            this.value = value;
        }
    }

    public static final class Spending {
        public final List<SpendingSlice> slices;
        public final double total;

        Spending(List<SpendingSlice> slices, double total) {
            this.slices = slices;
            this.total = total;
        }
    }

    /** All expenses grouped by category name: top five plus "Other". */
    public static Spending buildSpending(List<Transaction> transactions, List<Category> categories) {
        Map<String, String> catName = new HashMap<>();
        if (categories != null) {
            for (Category c : categories) {
                catName.put(c.id, c.name);
            }
        }

        Map<String, Double> byName = new HashMap<>();
        if (transactions != null) {
            for (Transaction t : transactions) {
                if (t.amount >= 0) {
                    continue;
                }
                String name = t.categoryId == null ? null : catName.get(t.categoryId);
                if (name == null || name.isEmpty()) {
                    name = "Uncategorized";
                }
                Double current = byName.get(name);
                byName.put(name, (current == null ? 0 : current) + Math.abs(t.amount));
            }
        }

        List<SpendingSlice> all = new ArrayList<>();
        double total = 0;
        for (Map.Entry<String, Double> e : byName.entrySet()) {
            all.add(new SpendingSlice(e.getKey(), e.getValue()));
            total += e.getValue();
        }
        Collections.sort(all, new Comparator<SpendingSlice>() {
            @Override
            public int compare(SpendingSlice a, SpendingSlice b) {
                return Double.compare(b.value, a.value);
            }
        });

        List<SpendingSlice> top = new ArrayList<>(all.size() > 5 ? 6 : all.size());
        double rest = 0;
        for (int i = 0; i < all.size(); i++) {
            if (i < 5) {
                top.add(all.get(i));
            } else {
                rest += all.get(i).value;
            }
        }
        if (rest > 0) {
            top.add(new SpendingSlice("Other", rest));
        }
        return new Spending(Collections.unmodifiableList(top), total);
    }
}
