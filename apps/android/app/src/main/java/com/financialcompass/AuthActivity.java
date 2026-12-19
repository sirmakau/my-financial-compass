package com.financialcompass;

import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.financialcompass.data.AuthRepository;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Sign-in and registration in one screen, matching the web Auth page's two tabs.
 * Successful auth saves tokens to the encrypted store and opens the app shell.
 */
public class AuthActivity extends AppCompatActivity {

    private static final int TAB_SIGN_IN = 0;
    private static final int TAB_SIGN_UP = 1;

    private AuthRepository auth;
    private TabLayout tabs;
    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private TextInputEditText emailField;
    private TextInputEditText passwordField;
    private TextView passwordHint;
    private TextView errorText;
    private MaterialButton submit;
    private ProgressBar progress;

    private boolean isSignUp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = new AuthRepository(this);

        // A live session skips auth entirely.
        if (auth.isSignedIn()) {
            openApp();
            return;
        }

        setContentView(R.layout.activity_auth);
        tabs = findViewById(R.id.auth_tabs);
        emailLayout = findViewById(R.id.auth_email_layout);
        passwordLayout = findViewById(R.id.auth_password_layout);
        emailField = findViewById(R.id.auth_email);
        passwordField = findViewById(R.id.auth_password);
        passwordHint = findViewById(R.id.auth_password_hint);
        errorText = findViewById(R.id.auth_error);
        submit = findViewById(R.id.auth_submit);
        progress = findViewById(R.id.auth_progress);

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                setMode(tab.getPosition() == TAB_SIGN_UP);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        submit.setOnClickListener(v -> submit());
        passwordField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit();
                return true;
            }
            return false;
        });

        setMode(false);
    }

    private void setMode(boolean signUp) {
        isSignUp = signUp;
        submit.setText(signUp ? R.string.auth_create_account_action : R.string.auth_sign_in_action);
        passwordHint.setVisibility(signUp ? View.VISIBLE : View.GONE);
        passwordLayout.setHelperText(
                signUp ? getString(R.string.auth_password_hint) : null);
        clearError();
    }

    private void submit() {
        String email = text(emailField);
        String password = text(passwordField);

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showError(getString(R.string.auth_error_email));
            return;
        }
        if (password.length() < 8) {
            showError(getString(R.string.auth_error_password));
            return;
        }

        setLoading(true);
        AuthRepository.AuthCallback callback = new AuthRepository.AuthCallback() {
            @Override
            public void onSuccess() {
                openApp();
            }

            @Override
            public void onVerificationRequired(String address) {
                setLoading(false);
                openVerification(address);
            }

            @Override
            public void onError(String message) {
                setLoading(false);
                showError(message);
            }
        };

        if (isSignUp) {
            auth.register(email, password, callback);
        } else {
            auth.signIn(email, password, callback);
        }
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        submit.setEnabled(!loading);
        emailField.setEnabled(!loading);
        passwordField.setEnabled(!loading);
        tabs.setEnabled(!loading);
    }

    private void showError(String message) {
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
    }

    private void clearError() {
        errorText.setText("");
        errorText.setVisibility(View.GONE);
    }

    private void openVerification(String address) {
        Intent intent = new Intent(this, VerifyEmailActivity.class);
        intent.putExtra(VerifyEmailActivity.EXTRA_EMAIL, address);
        startActivity(intent);
    }

    private void openApp() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private static String text(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
}
