package com.financialcompass;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.FinanceRepository;
import com.financialcompass.data.ResultCallback;
import com.financialcompass.model.Account;
import com.financialcompass.model.ParsedMpesa;
import com.financialcompass.model.SmsInboxItem;
import com.financialcompass.util.MoneyFormat;

import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MessagesFragment extends Fragment {

    private AuthRepository auth;
    private FinanceRepository finance;

    private ProgressBar loading;
    private View errorCard;
    private TextView errorMessage;
    private View content;

    private LinearLayout inboxContainer;
    private TextView inboxEmpty;
    private final Set<String> selectedInbox = new HashSet<>();
    private final List<SmsInboxItem> inboxItems = new ArrayList<>();

    private EditText text;
    private List<Account> accounts = new ArrayList<>();
    private String defaultAccountId;

    private View rowsCard;
    private LinearLayout rowsContainer;
    private MaterialButton confirmButton;
    private boolean saving;
    private final List<ParsedMpesa.Row> parsedRows = new ArrayList<>();
    private final List<Boolean> included = new ArrayList<>();

    private TextView captureStatus;
    private TextView captureDetail;
    private MaterialButton captureAction;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_messages, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        auth = new AuthRepository(requireContext());
        finance = new FinanceRepository(auth);

        loading = view.findViewById(R.id.messages_loading);
        errorCard = view.findViewById(R.id.messages_error);
        errorMessage = view.findViewById(R.id.messages_error_message);
        content = view.findViewById(R.id.messages_content);

        inboxContainer = view.findViewById(R.id.messages_inbox_container);
        inboxEmpty = view.findViewById(R.id.messages_inbox_empty);

        text = view.findViewById(R.id.messages_text);

        rowsCard = view.findViewById(R.id.messages_rows_card);
        rowsContainer = view.findViewById(R.id.messages_rows_container);

        captureStatus = view.findViewById(R.id.messages_capture_status);
        captureDetail = view.findViewById(R.id.messages_capture_detail);
        captureAction = view.findViewById(R.id.messages_capture_action);
        captureAction.setOnClickListener(v -> SmsCaptureCard.onActionPressed(this));
        updateCaptureStatus();

        MaterialButton retry = view.findViewById(R.id.messages_retry);
        retry.setOnClickListener(v -> load());

        view.findViewById(R.id.messages_add_all).setOnClickListener(v -> addAllInbox());
        view.findViewById(R.id.messages_dismiss_selected).setOnClickListener(v -> dismissSelected());
        view.findViewById(R.id.messages_parse).setOnClickListener(v -> parse());
        confirmButton = view.findViewById(R.id.messages_confirm);
        confirmButton.setOnClickListener(v -> confirm());

        load();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateCaptureStatus();
        if (SmsConsent.isAllowed(requireContext()) && SmsCaptureCard.isGranted(requireContext())) {
            MpesaSmsSync.catchUpAsync(requireContext());
        }
    }

    private void updateCaptureStatus() {
        if (!isAdded()) return;
        SmsCaptureCard.bind(requireContext(), captureStatus, captureDetail, captureAction);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (SmsCaptureCard.onActivityResult(this, requestCode, resultCode)) {
            updateCaptureStatus();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != SmsCaptureCard.REQUEST_PERMISSIONS) return;
        updateCaptureStatus();
        if (SmsCaptureCard.isGranted(requireContext())) {
            MpesaSmsSync.catchUpAsync(requireContext());
        }
    }

    private void load() {
        if (loading == null) return;
        loading.setVisibility(View.VISIBLE);
        errorCard.setVisibility(View.GONE);
        content.setVisibility(View.GONE);

        finance.loadAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> result) {
                accounts = result;
                defaultAccountId = null;
                for (Account a : accounts) {
                    if (a.type.equals("cash") && defaultAccountId == null) {
                        defaultAccountId = a.id;
                    }
                }
                if (defaultAccountId == null && !accounts.isEmpty()) {
                    defaultAccountId = accounts.get(0).id;
                }
                finance.loadSmsInbox(new ResultCallback<List<SmsInboxItem>>() {
                    @Override
                    public void onSuccess(List<SmsInboxItem> items) {
                        if (!isAdded() || getView() == null) return;
                        loading.setVisibility(View.GONE);
                        content.setVisibility(View.VISIBLE);
                        inboxItems.clear();
                        inboxItems.addAll(items);
                        selectedInbox.clear();
                        renderInbox();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded() || getView() == null) return;
                        loading.setVisibility(View.GONE);
                        content.setVisibility(View.GONE);
                        if (!auth.isSignedIn()) {
                            Intent intent = new Intent(requireContext(), AuthActivity.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                            requireActivity().finish();
                            return;
                        }
                        errorMessage.setText(message);
                        errorCard.setVisibility(View.VISIBLE);
                    }
                });
            }

            @Override
            public void onError(String message) {
                if (!isAdded() || getView() == null) return;
                loading.setVisibility(View.GONE);
                content.setVisibility(View.GONE);
                errorMessage.setText(message);
                errorCard.setVisibility(View.VISIBLE);
            }
        });
    }

    private void renderInbox() {
        inboxContainer.removeAllViews();
        if (inboxItems.isEmpty()) {
            inboxEmpty.setVisibility(View.VISIBLE);
            return;
        }
        inboxEmpty.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (SmsInboxItem item : inboxItems) {
            View row = inflater.inflate(R.layout.item_sms_inbox, inboxContainer, false);
            CheckBox cb = row.findViewById(R.id.sms_inbox_checkbox);
            cb.setChecked(selectedInbox.contains(item.id));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) selectedInbox.add(item.id);
                else selectedInbox.remove(item.id);
            });
            ((TextView) row.findViewById(R.id.sms_inbox_body)).setText(item.body);
            ((TextView) row.findViewById(R.id.sms_inbox_meta)).setText(item.receivedAt);
            row.findViewById(R.id.sms_inbox_add).setOnClickListener(v -> {
                text.setText(text.getText().toString().trim().isEmpty()
                        ? item.body
                        : text.getText().toString().trim() + "\n\n" + item.body);
                if (!selectedInbox.contains(item.id)) selectedInbox.add(item.id);
            });
            row.findViewById(R.id.sms_inbox_dismiss).setOnClickListener(v -> {
                finance.dismissSmsInbox(item.id, new ResultCallback<Boolean>() {
                    @Override
                    public void onSuccess(Boolean result) {
                        if (!isAdded()) return;
                        inboxItems.remove(item);
                        selectedInbox.remove(item.id);
                        renderInbox();
                    }

                    @Override
                    public void onError(String message) {
                    }
                });
            });
            inboxContainer.addView(row);
        }
    }

    private void addAllInbox() {
        StringBuilder sb = new StringBuilder(text.getText().toString().trim());
        for (SmsInboxItem item : inboxItems) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(item.body);
            selectedInbox.add(item.id);
        }
        text.setText(sb.toString());
        renderInbox();
    }

    private void dismissSelected() {
        for (String id : new ArrayList<>(selectedInbox)) {
            finance.dismissSmsInbox(id, new ResultCallback<Boolean>() {
                @Override
                public void onSuccess(Boolean result) {
                }

                @Override
                public void onError(String message) {
                }
            });
        }
        inboxItems.removeIf(item -> selectedInbox.contains(item.id));
        selectedInbox.clear();
        renderInbox();
    }

    private void parse() {
        String value = text.getText().toString().trim();
        if (value.isEmpty()) return;
        finance.parseMpesa(value, new ResultCallback<ParsedMpesa>() {
            @Override
            public void onSuccess(ParsedMpesa result) {
                if (!isAdded() || getView() == null) return;
                parsedRows.clear();
                parsedRows.addAll(result.transactions);
                included.clear();
                for (int i = 0; i < parsedRows.size(); i++) included.add(true);
                renderRows();
                rowsCard.setVisibility(parsedRows.isEmpty() ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onError(String message) {
                if (!isAdded() || getView() == null) return;
                toast(message == null || message.isEmpty()
                        ? getString(R.string.messages_parse_failed)
                        : message);
            }
        });
    }

    private void renderRows() {
        rowsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < parsedRows.size(); i++) {
            final int index = i;
            ParsedMpesa.Row row = parsedRows.get(index);
            View v = inflater.inflate(R.layout.item_parsed_mpesa, rowsContainer, false);
            CheckBox cb = v.findViewById(R.id.parsed_include);
            cb.setChecked(included.get(index));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> included.set(index, isChecked));
            ((TextView) v.findViewById(R.id.parsed_title)).setText(
                    row.counterparty != null && !row.counterparty.isEmpty() ? row.counterparty : row.description);
            ((TextView) v.findViewById(R.id.parsed_amount)).setText(MoneyFormat.kes(row.amount, true));
            ((TextView) v.findViewById(R.id.parsed_date)).setText(row.occurredAt);
            rowsContainer.addView(v);
        }
    }

    private void confirm() {
        if (saving) return;
        if (defaultAccountId == null) {
            toast(getString(R.string.messages_no_account));
            return;
        }
        if (parsedRows.isEmpty()) {
            toast(getString(R.string.messages_confirm_empty));
            return;
        }
        JSONArray arr = new JSONArray();
        for (int i = 0; i < parsedRows.size(); i++) {
            if (!included.get(i)) continue;
            ParsedMpesa.Row row = parsedRows.get(i);
            try {
                JSONObject o = new JSONObject();
                o.put("accountId", defaultAccountId);
                o.put("amount", row.amount);
                o.put("description", shorten(describe(row), 500));
                o.put("counterparty", row.counterparty == null
                        ? JSONObject.NULL : shorten(row.counterparty, 200));
                o.put("mpesaRef", row.mpesaRef == null
                        ? JSONObject.NULL : shorten(row.mpesaRef, 100));
                o.put("occurredAt", row.occurredAt);
                o.put("source", "parsed");
                o.put("status", "completed");
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        if (arr.length() == 0) {
            toast(getString(R.string.messages_confirm_empty));
            return;
        }
        setSaving(true);
        finance.createTransactionsBatch(arr, new ResultCallback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                if (!isAdded()) return;
                setSaving(false);
                toast(getString(R.string.messages_saved));
                if (!selectedInbox.isEmpty()) {
                    for (String id : new ArrayList<>(selectedInbox)) {
                        finance.approveSmsInbox(id, new ResultCallback<Boolean>() {
                            @Override
                            public void onSuccess(Boolean r) {
                            }

                            @Override
                            public void onError(String message) {
                            }
                        });
                    }
                    selectedInbox.clear();
                }
                parsedRows.clear();
                included.clear();
                rowsContainer.removeAllViews();
                rowsCard.setVisibility(View.GONE);
                text.setText("");
                load();
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                setSaving(false);
                toast(message == null || message.isEmpty()
                        ? getString(R.string.messages_confirm_failed)
                        : message);
            }
        });
    }

    /** Short label for a parsed row; the server limits descriptions to 500 characters. */
    private static String describe(ParsedMpesa.Row row) {
        if (row.counterparty != null && !row.counterparty.trim().isEmpty()) {
            return row.counterparty.trim();
        }
        String message = row.description == null ? "" : row.description.trim();
        int cut = message.indexOf(". ");
        if (cut > 0 && cut < 120) return message.substring(0, cut);
        return shorten(message, 120);
    }

    private static String shorten(String value, int max) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max).trim();
    }

    private void setSaving(boolean value) {
        saving = value;
        if (confirmButton != null) confirmButton.setEnabled(!value);
    }

    private void toast(String message) {
        if (!isAdded()) return;
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show();
    }
}
