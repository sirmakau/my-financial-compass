package com.financialcompass.util;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Currency;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Mirrors apps/web/src/lib/format.ts so both clients print identical figures. */
public final class MoneyFormat {

    private static final Locale KENYA = new Locale("en", "KE");

    private MoneyFormat() {
    }

    public static String kes(double value) {
        return kes(value, false);
    }

    public static String kes(double value, boolean signed) {
        NumberFormat format = NumberFormat.getCurrencyInstance(KENYA);
        format.setCurrency(Currency.getInstance("KES"));
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        String amount = format.format(Math.abs(value));
        if (signed) {
            return (value < 0 ? "-" : "+") + amount;
        }
        return value < 0 ? "-" + amount : amount;
    }

    public static String dateTime(String iso) {
        if (iso == null || iso.isEmpty()) {
            return "";
        }
        try {
            SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date date = parser.parse(iso);
            if (date == null) {
                return "";
            }
            SimpleDateFormat display = new SimpleDateFormat("MMM dd, HH:mm", Locale.US);
            return display.format(date);
        } catch (Exception e) {
            return "";
        }
    }
}
