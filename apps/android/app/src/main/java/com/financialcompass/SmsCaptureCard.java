package com.financialcompass;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.TextView;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;

/**
 * Shows whether M-Pesa SMS capture is active, and why not when it is off.
 *
 * <p>Shared by the dashboard and the Messages screen so both always report the
 * same state: consent given plus both SMS permissions granted.
 */
public final class SmsCaptureCard {

    public static final int REQUEST_CONSENT = 1003;
    public static final int REQUEST_PERMISSIONS = 1004;

    private SmsCaptureCard() {}

    public static boolean isGranted(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Writes the current state into the card's three views. */
    public static void bind(Context context, TextView status, TextView detail, MaterialButton action) {
        if (context == null || status == null || detail == null || action == null) return;

        boolean allowed = SmsConsent.isAllowed(context);
        boolean granted = isGranted(context);

        if (allowed && granted) {
            status.setText(R.string.capture_status_active);
            status.setTextColor(ContextCompat.getColor(context, R.color.colorInflow));
            detail.setText(R.string.capture_status_active_detail);
            action.setVisibility(View.GONE);
            return;
        }

        status.setTextColor(ContextCompat.getColor(context, R.color.colorMutedForeground));
        action.setVisibility(View.VISIBLE);

        if (allowed) {
            status.setText(R.string.capture_status_no_permission);
            detail.setText(R.string.capture_status_no_permission_detail);
            action.setText(R.string.capture_action_permission);
        } else {
            status.setText(R.string.capture_status_off);
            detail.setText(R.string.capture_status_off_detail);
            action.setText(R.string.capture_action_turn_on);
        }
    }

    /** Shows the consent screen, or the permission prompt when consent exists. */
    public static void onActionPressed(Fragment fragment) {
        Context context = fragment.requireContext();
        if (SmsConsent.isAllowed(context)) {
            requestPermissions(fragment);
        } else {
            fragment.startActivityForResult(
                    new Intent(context, SmsConsentActivity.class), REQUEST_CONSENT);
        }
    }

    public static void requestPermissions(Fragment fragment) {
        ActivityCompat.requestPermissions(
                fragment.requireActivity(),
                new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS},
                REQUEST_PERMISSIONS);
    }

    /** Returns true when the result belongs to the consent screen. */
    public static boolean onActivityResult(Fragment fragment, int requestCode, int resultCode) {
        if (requestCode != REQUEST_CONSENT) return false;
        if (resultCode == Activity.RESULT_OK) {
            requestPermissions(fragment);
        }
        return true;
    }
}
