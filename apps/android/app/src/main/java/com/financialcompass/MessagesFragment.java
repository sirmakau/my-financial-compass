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
import com.financialcompass.model.Category;
import com.financialcompass.model.ParsedMpesa;
import com.financialcompass.model.SmsInboxItem;
import com.financialcompass.sms.PhoneSms;
import com.financialcompass.util.MoneyFormat;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private final List<Category> categories = new ArrayList<>();
    private String defaultAccountId;

    private LinearLayout smsDbContainer;
    private TextView smsDbEmpty;
    private MaterialButton smsDbLoad;
    private MaterialButton smsDbAdd;
    private final List<PhoneSms.Entry> phoneEntries = new ArrayList<>();
    private final Set<Integer> selectedPhone = new HashSet<>();
    private static final ExecutorService PHONE_SMS_EXECUTOR = Executors.newSingleThreadExecutor();

    private View rowsCard;
    private LinearLayout rowsContainer;
    private MaterialButton confirmButton;
    private boolean saving;
    private final List<ParsedMpesa.Row> parsedRows = new ArrayList<>();
    private final List<String> rowCategoryIds = new ArrayList<>();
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
        finance = new FinanceRepository(requireContext(), auth);

        loading = view.findViewById(R.id.messages_loading);
        errorCard = view.findViewById(R.id.messages_error);
        errorMessage = view.findViewById(R.id.messages_error_message);
        content = view.findViewById(R.id.messages_content);

        inboxContainer = view.findViewById(R.id.messages_inbox_container);
        inboxEmpty = view.findViewById(R.id.messages_inbox_empty);

        text = view.findViewById(R.id.messages_text);

        smsDbContainer = view.findViewById(R.id.messages_sms_db_container);
        smsDbEmpty = view.findViewById(R.id.messages_sms_db_empty);
        smsDbLoad = view.findViewById(R.id.messages_sms_db_load);
        smsDbAdd = view.findViewById(R.id.messages_sms_db_add);
        smsDbLoad.setOnClickListener(v -> loadPhoneSms());
        smsDbAdd.setOnClickListener(v -> addSelectedPhoneSms());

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
        loadCategories(null);
        if (PhoneSms.canRead(requireContext())) {
            loadPhoneSms();
        }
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
        if (PhoneSms.canRead(requireContext())) {
            loadPhoneSms();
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

    /** Reads the phone SMS database and shows the latest M-Pesa/Fuliza transactions. */
    private void loadPhoneSms() {
        if (!isAdded() || smsDbContainer == null) return;
        if (!PhoneSms.canRead(requireContext())) {
            toast(getString(R.string.messages_sms_db_permission));
            SmsCaptureCard.requestPermissions(this);
            return;
        }
        smsDbLoad.setEnabled(false);
        smsDbLoad.setText(R.string.messages_sms_db_loading);
        final Context app = requireContext().getApplicationContext();
        PHONE_SMS_EXECUTOR.execute(() -> {
            final List<PhoneSms.Entry> entries = PhoneSms.latestMpesa(app, PhoneSms.DEFAULT_LIMIT);
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded() || getView() == null || smsDbLoad == null) return;
                smsDbLoad.setEnabled(true);
                smsDbLoad.setText(R.string.messages_sms_db_load);
                phoneEntries.clear();
                phoneEntries.addAll(entries);
                selectedPhone.clear();
                renderPhoneSms();
            });
        });
    }

    private void renderPhoneSms() {
        smsDbContainer.removeAllViews();
        boolean empty = phoneEntries.isEmpty();
        smsDbEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        smsDbAdd.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) return;

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.getDefault());
        for (int i = 0; i < phoneEntries.size(); i++) {
            final int index = i;
            PhoneSms.Entry item = phoneEntries.get(index);
            View row = inflater.inflate(R.layout.item_sms_inbox, smsDbContainer, false);
            CheckBox cb = row.findViewById(R.id.sms_inbox_checkbox);
            cb.setChecked(selectedPhone.contains(index));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) selectedPhone.add(index);
                else selectedPhone.remove(index);
            });
            ((TextView) row.findViewById(R.id.sms_inbox_body)).setText(item.body);
            String meta = format.format(new Date(item.date));
            if (item.fuliza) meta = meta + " · Fuliza";
            ((TextView) row.findViewById(R.id.sms_inbox_meta)).setText(meta);
            MaterialButton add = row.findViewById(R.id.sms_inbox_add);
            add.setText(R.string.messages_sms_db_add_one);
            add.setOnClickListener(v -> {
                appendToPaste(item.body);
                if (!selectedPhone.contains(index)) selectedPhone.add(index);
                renderPhoneSms();
            });
            row.findViewById(R.id.sms_inbox_dismiss).setVisibility(View.GONE);
            smsDbContainer.addView(row);
        }
    }

    private void addSelectedPhoneSms() {
        if (selectedPhone.isEmpty()) {
            toast(getString(R.string.messages_sms_db_none_selected));
            return;
        }
        int count = 0;
        for (int index : new ArrayList<>(selectedPhone)) {
            if (index < 0 || index >= phoneEntries.size()) continue;
            appendToPaste(phoneEntries.get(index).body);
            count++;
        }
        selectedPhone.clear();
        renderPhoneSms();
        toast(getString(R.string.messages_sms_db_added, count));
    }

    private void appendToPaste(String body) {
        String existing = text.getText().toString().trim();
        text.setText(existing.isEmpty() ? body : existing + "\n\n" + body);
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

    private void loadCategories(Runnable onDone) {
        finance.loadCategories(new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> list) {
                if (!isAdded()) return;
                categories.clear();
                categories.addAll(list);
                if (!parsedRows.isEmpty() && getView() != null) renderRows();
                if (onDone != null) onDone.run();
            }

            @Override
            public void onError(String message) {
                if (onDone != null) onDone.run();
            }
        });
    }

    private List<String> categoryNames() {
        List<String> names = new ArrayList<>();
        for (Category category : categories) names.add(category.name);
        return names;
    }

    /** Same fallback order as the web import: exact name, then Miscellaneous, then Other. */
    private String categoryIdForName(String name) {
        if (name != null) {
            for (Category category : categories) {
                if (category.name.equalsIgnoreCase(name.trim())) return category.id;
            }
        }
        for (Category category : categories) {
            if (category.name.equalsIgnoreCase("Miscellaneous")) return category.id;
        }
        for (Category category : categories) {
            if (category.name.equalsIgnoreCase("Other")) return category.id;
        }
        return null;
    }

    private String categoryName(String id) {
        if (id != null) {
            for (Category category : categories) {
                if (category.id.equals(id)) return category.name;
            }
        }
        return getString(R.string.category_uncategorized);
    }

    private void parse() {
        String value = text.getText().toString().trim();
        if (value.isEmpty()) return;
        if (categories.isEmpty()) {
            loadCategories(() -> doParse(value));
        } else {
            doParse(value);
        }
    }

    private void doParse(String value) {
        finance.parseMpesa(value, categoryNames(), new ResultCallback<ParsedMpesa>() {
            @Override
            public void onSuccess(ParsedMpesa result) {
                if (!isAdded() || getView() == null) return;
                parsedRows.clear();
                parsedRows.addAll(result.transactions);
                rowCategoryIds.clear();
                for (ParsedMpesa.Row row : parsedRows) {
                    rowCategoryIds.add(categoryIdForName(row.suggestedCategory));
                }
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
            TextView category = v.findViewById(R.id.parsed_category);
            String categoryId = index < rowCategoryIds.size() ? rowCategoryIds.get(index) : null;
            category.setText(categoryName(categoryId));
            category.setOnClickListener(x -> pickCategory(index));
            rowsContainer.addView(v);
        }
    }

    private void pickCategory(int rowIndex) {
        if (categories.isEmpty()) {
            toast(getString(R.string.category_none_available));
            return;
        }
        String[] labels = new String[categories.size() + 1];
        labels[0] = getString(R.string.category_uncategorized);
        for (int i = 0; i < categories.size(); i++) labels[i + 1] = categories.get(i).name;
        String currentId = rowIndex < rowCategoryIds.size() ? rowCategoryIds.get(rowIndex) : null;
        int checked = 0;
        if (currentId != null) {
            for (int i = 0; i < categories.size(); i++) {
                if (categories.get(i).id.equals(currentId)) {
                    checked = i + 1;
                    break;
                }
            }
        }
        final int selected = checked;
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.category_pick_title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (rowIndex < rowCategoryIds.size()) {
                        rowCategoryIds.set(rowIndex,
                                which == 0 ? null : categories.get(which - 1).id);
                    }
                    renderRows();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
                String categoryId = i < rowCategoryIds.size() ? rowCategoryIds.get(i) : null;
                o.put("categoryId", categoryId == null ? JSONObject.NULL : categoryId);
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
                rowCategoryIds.clear();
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
