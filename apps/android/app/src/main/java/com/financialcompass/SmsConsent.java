package com.financialcompass;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Records the user's answer to the M-Pesa capture consent screen. The system
 * SMS permission is only requested after consent, and the app stays usable when
 * the answer is no — manual paste on the Messages screen still works.
 */
public final class SmsConsent {

    private static final String PREFS = "sms_consent";
    private static final String KEY_DECIDED = "decided";
    private static final String KEY_ALLOWED = "allowed";

    private SmsConsent() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isDecided(Context context) {
        return prefs(context).getBoolean(KEY_DECIDED, false);
    }

    public static boolean isAllowed(Context context) {
        return prefs(context).getBoolean(KEY_ALLOWED, false);
    }

    public static void remember(Context context, boolean allowed) {
        prefs(context).edit()
                .putBoolean(KEY_DECIDED, true)
                .putBoolean(KEY_ALLOWED, allowed)
                .apply();
    }
}
