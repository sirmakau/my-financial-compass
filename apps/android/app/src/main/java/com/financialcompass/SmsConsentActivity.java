package com.financialcompass;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Explains M-Pesa SMS capture before the system permission prompt is shown:
 * only M-Pesa messages are read, and they are sent to the signed-in user's
 * ledger on the server. Declining keeps the app fully usable.
 */
public class SmsConsentActivity extends AppCompatActivity {

    public static final String EXTRA_ALLOWED = "com.financialcompass.extra.SMS_ALLOWED";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sms_consent);

        findViewById(R.id.sms_consent_allow).setOnClickListener(v -> finishWith(true));
        findViewById(R.id.sms_consent_decline).setOnClickListener(v -> finishWith(false));
    }

    private void finishWith(boolean allowed) {
        SmsConsent.remember(this, allowed);
        setResult(allowed ? RESULT_OK : RESULT_CANCELED);
        finish();
    }
}
