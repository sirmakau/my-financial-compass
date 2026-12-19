package com.financialcompass;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.ResultCallback;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Confirms the 6-digit code emailed at signup. Mirrors the web Auth page's
 * verification step: code entry, resend with a cooldown, then the app shell.
 */
public class VerifyEmailActivity extends AppCompatActivity {

    public static final String EXTRA_EMAIL = "com.financialcompass.extra.EMAIL";

    private AuthRepository auth;
    private String email;
    private TextInputLayout codeLayout;
    private TextInputEditText codeField;
    private TextView emailText;
    private TextView errorText;
    private TextView resendHint;
    private MaterialButton verify;
    private MaterialButton resend;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        email = getIntent().getStringExtra(EXTRA_EMAIL);
        if (email == null || email.trim().isEmpty()) {
            finish();
            return;
        }

        auth = new AuthRepository(this);
        if (auth.isSignedIn()) {
            openApp();
            return;
        }

        setContentView(R.layout.activity_verify_email);
        codeLayout = findViewById(R.id.verify_code_layout);
        codeField = findViewById(R.id.verify_code);
        emailText = findViewById(R.id.verify_email);
        errorText = findViewById(R.id.verify_error);
        resendHint = findViewById(R.id.verify_resend_hint);
        verify = findViewById(R.id.verify_submit);
        resend = findViewById(R.id.verify_resend);
        progress = findViewById(R.id.verify_progress);

        emailText.setText(getString(R.string.verify_sent_to, email));
        codeField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                // Keep the field numeric and at six digits.
                String digits = s.toString().replaceAll("[^0-9]", "");
                if (digits.length() > 6) {
                    digits = digits.substring(0, 6);
                }
                if (!digits.equals(s.toString())) {
                    codeField.setText(digits);
                    codeField.setSelection(digits.length());
                }
            }
        });

        verify.setOnClickListener(v -> submitCode());
        codeField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitCode();
                return true;
            }
            return false;
        });
        resend.setOnClickListener(v -> resendCode());
    }

    private void submitCode() {
        String code = codeField.getText() == null ? "" : codeField.getText().toString().trim();
        if (!code.matches("\\d{6}")) {
            showError(getString(R.string.verify_error_code));
            return;
        }

        setLoading(true);
        auth.verifyEmail(email, code, new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void value) {
                openApp();
            }

            @Override
            public void onError(String message) {
                setLoading(false);
                showError(message);
            }
        });
    }

    private void resendCode() {
        resend.setEnabled(false);
        resendHint.setVisibility(View.VISIBLE);
        resendHint.setText(R.string.verify_resend_sending);
        auth.resendVerification(email, new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void value) {
                resendHint.setText(R.string.verify_resend_sent);
                // The server enforces a 60 s cooldown; re-enable after it passes.
                resend.postDelayed(() -> resend.setEnabled(true), 60_000L);
            }

            @Override
            public void onError(String message) {
                resend.setEnabled(true);
                resendHint.setVisibility(View.GONE);
                showError(message);
            }
        });
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        verify.setEnabled(!loading);
        codeField.setEnabled(!loading);
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
        codeLayout.setError(message);
    }

    private void openApp() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
