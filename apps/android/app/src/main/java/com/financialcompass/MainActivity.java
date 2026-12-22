package com.financialcompass;

import android.content.Intent;
import android.os.Build;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.financialcompass.data.AuthRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * App shell: 56dp top bar, scrolling content, and a horizontally scrollable bottom
 * navigation with the six destinations the Android app supports.
 */
public class MainActivity extends AppCompatActivity {

    private static final String STATE_SELECTED_INDEX = "selected_index";
    private static final int REQUEST_SMS_CONSENT = 1002;
    private static final int REQUEST_SMS_PERMISSIONS = 1001;

    private static final int[] NAV_ICONS = {
            R.drawable.ic_nav_dashboard,
            R.drawable.ic_nav_wallet,
            R.drawable.ic_nav_transactions,
            R.drawable.ic_nav_inbox,
            R.drawable.ic_nav_reports,
            R.drawable.ic_nav_food,
    };

    private final List<View> navItems = new ArrayList<>();
    private int selectedIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Nothing in the shell is readable without a session; send the user to
        // sign in before any API call is attempted.
        if (!new AuthRepository(this).isSignedIn()) {
            startActivity(new Intent(this, AuthActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);

        // Consent comes first, then the system prompt, then catch-up. Declining
        // leaves the app fully usable with manual paste.
        if (!SmsConsent.isDecided(this)) {
            startActivityForResult(new Intent(this, SmsConsentActivity.class), REQUEST_SMS_CONSENT);
        } else if (SmsConsent.isAllowed(this)) {
            requestSmsPermissionsIfNeeded();
            MpesaSmsSync.catchUpAsync(this);
        }

        buildBottomNavigation();
        findViewById(R.id.main_sign_out).setOnClickListener(v -> signOut());

        if (savedInstanceState == null) {
            selectDestination(0, true);
        } else {
            selectedIndex = savedInstanceState.getInt(STATE_SELECTED_INDEX, 0);
            applySelectedState(selectedIndex);
        }
    }

    private void buildBottomNavigation() {
        String[] labels = getResources().getStringArray(R.array.nav_titles);
        LinearLayout container = findViewById(R.id.bottom_nav);

        for (int i = 0; i < labels.length; i++) {
            View item = getLayoutInflater().inflate(R.layout.item_bottom_nav, container, false);
            ((TextView) item.findViewById(R.id.nav_label)).setText(labels[i]);
            ((ImageView) item.findViewById(R.id.nav_icon)).setImageResource(NAV_ICONS[i]);

            final int index = i;
            item.setOnClickListener(v -> selectDestination(index, true));

            container.addView(item);
            navItems.add(item);
        }
    }

    private void selectDestination(int index, boolean replaceContent) {
        selectedIndex = index;
        applySelectedState(index);

        if (!replaceContent) {
            return;
        }

        String[] titles = getResources().getStringArray(R.array.page_titles);
        String[] subtitles = getResources().getStringArray(R.array.page_subtitles);

        Fragment fragment;
        if (index == 0) {
            fragment = new DashboardFragment();
        } else if (index == 1) {
            fragment = new AccountsFragment();
        } else if (index == 2) {
            fragment = new TransactionsFragment();
        } else if (index == 3) {
            fragment = new MessagesFragment();
        } else if (index == 4) {
            fragment = new ReportsFragment();
        } else if (index == 5) {
            fragment = new FoodFragment();
        } else {
            fragment = PageFragment.newInstance(titles[index], subtitles[index]);
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content_container, fragment)
                .commit();
    }

    /** Clears the local session and returns to the sign-in screen. */
    private void signOut() {
        new AuthRepository(this).signOut();
        Intent intent = new Intent(this, AuthActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void applySelectedState(int index) {
        for (int i = 0; i < navItems.size(); i++) {
            navItems.get(i).setSelected(i == index);
        }
    }

    private void requestSmsPermissionsIfNeeded() {
        List<String> needed = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECEIVE_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(android.Manifest.permission.RECEIVE_SMS);
        }
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(android.Manifest.permission.READ_SMS);
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), REQUEST_SMS_PERMISSIONS);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_SMS_CONSENT && resultCode == RESULT_OK) {
            requestSmsPermissionsIfNeeded();
            MpesaSmsSync.catchUpAsync(this);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_SMS_PERMISSIONS) {
            // The user may have declined in the system dialog; capture is simply
            // inactive and manual paste remains available.
            MpesaSmsSync.catchUpAsync(this);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Catch up on every app open so messages received while the broadcast
        // was unavailable still reach the inbox.
        if (SmsConsent.isAllowed(this)) {
            MpesaSmsSync.catchUpAsync(this);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SELECTED_INDEX, selectedIndex);
    }
}
