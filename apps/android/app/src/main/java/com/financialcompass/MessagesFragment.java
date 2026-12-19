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
import com.financialcompass.data.TokenStore;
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
    private final List<ParsedMpesa.Row> parsedRows = new ArrayList<>();
    private final List<Boolean> included = new ArrayList<>();

    private TextView keyView;

    private TextView captureStatus;
    private TextView captureDetail;
    private MaterialButton captureAction;

    private static final int REQUEST_CAPTURE_CONSENT = 1003;
    private static final int REQUEST_CAPTURE_PERMISSIONS = 1004;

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

        keyView = view.findViewById(R.id.messages_key);

        captureStatus = view.findViewById(R.id.messages_capture_status);
        captureDetail = view.findViewById(R.id.messages_capture_detail);
        captureAction = view.findViewById(R.id.messages_capture_action);
        captureAction.setOnClickListener(v -> onCaptureAction());
        updateCaptureStatus();

        MaterialButton retry = view.findViewById(R.id.messages_retry);
        retry.setOnClickListener(v -> load());

        view.findViewById(R.id.messages_add_all).setOnClickListener(v -> addAllInbox());
        view.findViewById(R.id.messages_dismiss_selected).setOnClickListener(v -> dismissSelected());
        view.findViewById(R.id.messages_parse).setOnClickListener(v -> parse());
        view.findViewById(R.id.messages_confirm).setOnClickListener(v -> confirm());
        view.findViewById(R.id.messages_gen_key).setOnClickListener(v -> generateKey());

        load();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateCaptureStatus();
        if (SmsConsent.isAllowed(requireContext()) && smsPermissionGranted(requireContext())) {
            MpesaSmsSync.catchUpAsync(requireContext());
        }
    }

    /** Shows whether M-Pesa SMS capture is on, and what is missing when it is not. */
    private void updateCaptureStatus() {
        if (captureStatus == null || captureAction == null || !isAdded()) return;

        Context context = requireContext();
        boolean allowed = SmsConsent.isAllowed(context);
        boolean granted = smsPermissionGranted(context);

        if (allowed && granted) {
            captureStatus.setText(R.string.capture_status_active);
            captureStatus.setTextColor(ContextCompat.getColor(context, R.color.colorInflow));
            captureDetail.setText(R.string.capture_status_active_detail);
            captureAction.setVisibility(View.GONE);
            return;
        }

        captureStatus.setTextColor(ContextCompat.getColor(context, R.color.colorMutedForeground));
        captureAction.setVisibility(View.VISIBLE);

        if (allowed) {
            captureStatus.setText(R.string.capture_status_no_permission);
            captureDetail.setText(R.string.capture_status_no_permission_detail);
            captureAction.setText(R.string.capture_action_permission);
        } else {
            captureStatus.setText(R.string.capture_status_off);
            captureDetail.setText(R.string.capture_status_off_detail);
            captureAction.setText(R.string.capture_action_turn_on);
        }
    }

    private void onCaptureAction() {
        if (SmsConsent.isAllowed(requireContext())) {
            requestSmsPermissions();
        } else {
            startActivityForResult(
                    new Intent(requireContext(), SmsConsentActivity.class), REQUEST_CAPTURE_CONSENT);
        }
    }

    private void requestSmsPermissions() {
        ActivityCompat.requestPermissions(
                requireActivity(),
                new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS},
                REQUEST_CAPTURE_PERMISSIONS);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE_CONSENT) return;
        updateCaptureStatus();
        if (resultCode == Activity.RESULT_OK) {
            requestSmsPermissions();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_CAPTURE_PERMISSIONS) return;
        updateCaptureStatus();
        if (smsPermissionGranted(requireContext())) {
            MpesaSmsSync.catchUpAsync(requireContext());
        }
    }

    private static boolean smsPermissionGranted(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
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
                for (Account a : accounts) {
                    if (a.type.equals("cash") && defaultAccountId == null) {
                        defaultAccountId = a.id;
                    }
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
                        finance.getSmsKey(new ResultCallback<String>() {
                            @Override
                            public void onSuccess(String token) {
                                if (!isAdded() || getView() == null) return;
                                new TokenStore(requireContext()).saveSmsKey(token);
                                if (token == null || token.isEmpty()) {
                                    keyView.setText(getString(R.string.messages_no_key));
                                } else {
                                    keyView.setText(token);
                                }
                            }

                            @Override
                            public void onError(String message) {
                                // ignore
                            }
                        });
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
                // ignore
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
        if (defaultAccountId == null) {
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
                o.put("description", row.description);
                o.put("counterparty", row.counterparty == null ? JSONObject.NULL : row.counterparty);
                o.put("mpesaRef", row.mpesaRef == null ? JSONObject.NULL : row.mpesaRef);
                o.put("occurredAt", row.occurredAt);
                o.put("source", "parsed");
                o.put("status", "completed");
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        if (arr.length() == 0) return;
        finance.createTransactionsBatch(arr, new ResultCallback<JSONObject>() {
            @Override
            public void onSuccess(JSONObject result) {
                if (!isAdded()) return;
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
            }
        });
    }

    private void generateKey() {
        finance.createSmsKey(new ResultCallback<String>() {
            @Override
            public void onSuccess(String token) {
                if (!isAdded()) return;
                new TokenStore(requireContext()).saveSmsKey(token);
                keyView.setText(token == null || token.isEmpty() ? getString(R.string.messages_no_key) : token);
            }

            @Override
            public void onError(String message) {
            }
        });
    }
}
