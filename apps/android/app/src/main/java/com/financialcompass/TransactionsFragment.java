package com.financialcompass;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.FinanceRepository;
import com.financialcompass.data.ResultCallback;
import com.financialcompass.model.Account;
import com.financialcompass.model.Category;
import com.financialcompass.model.Transaction;
import com.financialcompass.model.TransactionsPage;
import com.financialcompass.util.MoneyFormat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Transactions list backed by GET /api/v1/transactions. Search, account,
 * category and direction filters are applied server-side; pagination uses the
 * returned total. Tapping a category lets the user reassign it, like the web.
 */
public class TransactionsFragment extends Fragment {

    private static final int PAGE_SIZE = 25;
    private static final long SEARCH_DEBOUNCE_MS = 350L;
    private static final double MAX_AMOUNT = 1_000_000_000d;

    private AuthRepository auth;
    private FinanceRepository finance;

    private ProgressBar loading;
    private View errorCard;
    private TextView errorMessage;
    private TextView empty;
    private TextView subtitle;
    private TextView showing;
    private TextView pageLabel;
    private LinearLayout container;
    private LinearLayout footer;
    private MaterialButton previous;
    private MaterialButton next;
    private TextInputEditText search;
    private MaterialAutoCompleteTextView accountFilter;
    private MaterialAutoCompleteTextView categoryFilter;
    private MaterialAutoCompleteTextView directionFilter;
    private MaterialButton newButton;

    private ArrayAdapter<String> accountAdapter;
    private ArrayAdapter<String> categoryAdapter;
    private final List<Account> filterAccounts = new ArrayList<>();
    private final List<Category> filterCategories = new ArrayList<>();
    private TransactionsPage lastResult;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private final Runnable searchRunnable = () -> {
        page = 1;
        loadTransactions();
    };

    private int page = 1;
    private int total;
    private int allTotal;
    private String selectedAccountId;
    private String selectedCategoryId;
    private String direction = "all";
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_transactions, parent, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        auth = new AuthRepository(requireContext());
        finance = new FinanceRepository(requireContext(), auth);

        loading = view.findViewById(R.id.transactions_loading);
        errorCard = view.findViewById(R.id.transactions_error);
        errorMessage = view.findViewById(R.id.transactions_error_message);
        empty = view.findViewById(R.id.transactions_empty);
        subtitle = view.findViewById(R.id.transactions_subtitle);
        showing = view.findViewById(R.id.transactions_showing);
        pageLabel = view.findViewById(R.id.transactions_page);
        container = view.findViewById(R.id.transactions_container);
        footer = view.findViewById(R.id.transactions_footer);
        previous = view.findViewById(R.id.transactions_prev);
        next = view.findViewById(R.id.transactions_next);
        search = view.findViewById(R.id.transactions_search);
        accountFilter = view.findViewById(R.id.transactions_account_filter);
        categoryFilter = view.findViewById(R.id.transactions_category_filter);
        directionFilter = view.findViewById(R.id.transactions_direction_filter);
        newButton = view.findViewById(R.id.transactions_new);
        newButton.setOnClickListener(v -> showTransactionDialog(null));

        subtitle.setText(getString(R.string.transactions_subtitle, 0, 0));

        MaterialButton retry = view.findViewById(R.id.transactions_retry);
        retry.setOnClickListener(v -> loadTransactions());
        previous.setOnClickListener(v -> {
            if (page > 1) {
                page--;
                loadTransactions();
            }
        });
        next.setOnClickListener(v -> {
            page++;
            loadTransactions();
        });

        accountAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, new ArrayList<>());
        accountFilter.setAdapter(accountAdapter);
        accountFilter.setText(getString(R.string.transactions_all_accounts), false);
        accountFilter.setOnItemClickListener((parent, item, position, id) -> {
            selectedAccountId = position == 0 || position - 1 >= filterAccounts.size()
                    ? null
                    : filterAccounts.get(position - 1).id;
            page = 1;
            loadTransactions();
        });

        categoryAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, new ArrayList<>());
        categoryFilter.setAdapter(categoryAdapter);
        categoryFilter.setText(getString(R.string.transactions_all_categories), false);
        categoryFilter.setOnItemClickListener((parent, item, position, id) -> {
            selectedCategoryId = position == 0 || position - 1 >= filterCategories.size()
                    ? null
                    : filterCategories.get(position - 1).id;
            page = 1;
            loadTransactions();
        });

        String[] directionLabels = getResources().getStringArray(R.array.transaction_direction_labels);
        String[] directionKeys = getResources().getStringArray(R.array.transaction_direction_keys);
        ArrayAdapter<String> directionAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1, directionLabels);
        directionFilter.setAdapter(directionAdapter);
        directionFilter.setText(directionLabels[0], false);
        directionFilter.setOnItemClickListener((parent, item, position, id) -> {
            direction = directionKeys[position];
            page = 1;
            loadTransactions();
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                searchQuery = editable.toString().trim();
                searchHandler.removeCallbacks(searchRunnable);
                searchHandler.postDelayed(searchRunnable, SEARCH_DEBOUNCE_MS);
            }
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchHandler.removeCallbacks(searchRunnable);
                page = 1;
                loadTransactions();
                return true;
            }
            return false;
        });

        loadFilterAccounts();
        loadFilterCategories();
        loadTransactions();
    }

    private void loadFilterAccounts() {
        finance.loadAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> accounts) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                filterAccounts.clear();
                filterAccounts.addAll(accounts);

                accountAdapter.clear();
                accountAdapter.add(getString(R.string.transactions_all_accounts));
                for (Account account : accounts) {
                    accountAdapter.add(account.name);
                }
                accountAdapter.notifyDataSetChanged();

                if (selectedAccountId != null && !containsAccount(selectedAccountId)) {
                    selectedAccountId = null;
                    accountFilter.setText(getString(R.string.transactions_all_accounts), false);
                }
            }

            @Override
            public void onError(String message) {
                // The list still loads; the account filter simply stays at "All accounts".
            }
        });
    }

    private void loadFilterCategories() {
        finance.loadCategories(new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> categories) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                filterCategories.clear();
                filterCategories.addAll(categories);

                categoryAdapter.clear();
                categoryAdapter.add(getString(R.string.transactions_all_categories));
                for (Category category : categories) {
                    categoryAdapter.add(category.name);
                }
                categoryAdapter.notifyDataSetChanged();

                if (selectedCategoryId != null && !containsCategory(selectedCategoryId)) {
                    selectedCategoryId = null;
                    categoryFilter.setText(getString(R.string.transactions_all_categories), false);
                }
                if (lastResult != null) {
                    render(lastResult);
                }
            }

            @Override
            public void onError(String message) {
                // The list still loads; the category filter stays at "All categories".
            }
        });
    }

    private void loadTransactions() {
        if (loading == null) {
            return;
        }
        loading.setVisibility(View.VISIBLE);
        errorCard.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);

        int offset = (page - 1) * PAGE_SIZE;
        finance.loadTransactions(PAGE_SIZE, offset, selectedAccountId, selectedCategoryId,
                direction, searchQuery,
                new ResultCallback<TransactionsPage>() {
                    @Override
                    public void onSuccess(TransactionsPage result) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }
                        render(result);
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded() || getView() == null) {
                            return;
                        }
                        loading.setVisibility(View.GONE);
                        empty.setVisibility(View.GONE);
                        footer.setVisibility(View.GONE);

                        if (!auth.isSignedIn()) {
                            Intent intent = new Intent(requireContext(), AuthActivity.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                            requireActivity().finish();
                            return;
                        }

                        errorMessage.setText(message);
                        errorCard.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void render(TransactionsPage result) {
        lastResult = result;
        loading.setVisibility(View.GONE);
        errorCard.setVisibility(View.GONE);

        total = result.total;
        allTotal = result.allTotal;
        subtitle.setText(getString(R.string.transactions_subtitle, total, allTotal));

        int pages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page > pages) {
            page = pages;
            loadTransactions();
            return;
        }

        container.removeAllViews();
        if (result.transactions.isEmpty()) {
            container.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            footer.setVisibility(View.GONE);
            return;
        }

        empty.setVisibility(View.GONE);
        container.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < result.transactions.size(); i++) {
            Transaction transaction = result.transactions.get(i);
            View row = inflater.inflate(R.layout.item_transaction, container, false);
            row.findViewById(R.id.transaction_divider)
                    .setVisibility(i == 0 ? View.GONE : View.VISIBLE);

            ((TextView) row.findViewById(R.id.transaction_title)).setText(transaction.title());

            TextView rowSubtitle = row.findViewById(R.id.transaction_subtitle);
            String secondary = transaction.subtitle();
            if (secondary == null) {
                rowSubtitle.setVisibility(View.GONE);
            } else {
                rowSubtitle.setText(secondary);
                rowSubtitle.setVisibility(View.VISIBLE);
            }

            ((TextView) row.findViewById(R.id.transaction_date))
                    .setText(MoneyFormat.dateTime(transaction.occurredAt));
            ((TextView) row.findViewById(R.id.transaction_account)).setText(
                    transaction.accountName == null || transaction.accountName.isEmpty()
                            ? getString(R.string.transactions_unknown_account)
                            : transaction.accountName);

            ((TextView) row.findViewById(R.id.transaction_source))
                    .setText(capitalize(transaction.source));
            row.findViewById(R.id.transaction_status)
                    .setVisibility("pending".equals(transaction.status)
                            ? View.VISIBLE : View.GONE);

            TextView category = row.findViewById(R.id.transaction_category);
            category.setText(categoryName(transaction.categoryId));
            category.setOnClickListener(v -> pickTransactionCategory(transaction));

            TextView reference = row.findViewById(R.id.transaction_mpesa_ref);
            if (transaction.mpesaRef == null || transaction.mpesaRef.isEmpty()) {
                reference.setVisibility(View.GONE);
            } else {
                reference.setText(transaction.mpesaRef);
                reference.setVisibility(View.VISIBLE);
            }

            TextView amount = row.findViewById(R.id.transaction_amount);
            amount.setText(MoneyFormat.kes(transaction.amount, true));
            amount.setTextColor(ContextCompat.getColor(requireContext(),
                    transaction.amount >= 0 ? R.color.colorInflow : R.color.colorOutflow));

            MaterialButton doneButton = row.findViewById(R.id.transaction_done);
            doneButton.setVisibility("pending".equals(transaction.status)
                    ? View.VISIBLE : View.GONE);
            doneButton.setOnClickListener(v -> confirmMarkDone(transaction));
            row.findViewById(R.id.transaction_edit)
                    .setOnClickListener(v -> showTransactionDialog(transaction));
            row.findViewById(R.id.transaction_delete)
                    .setOnClickListener(v -> confirmDelete(transaction));

            container.addView(row);
        }

        int offset = result.offset;
        showing.setText(getString(R.string.transactions_showing,
                offset + 1, Math.min(offset + result.transactions.size(), total), total));
        pageLabel.setText(getString(R.string.transactions_page, page, pages));
        previous.setEnabled(page > 1);
        next.setEnabled(page < pages);
        footer.setVisibility(total > PAGE_SIZE ? View.VISIBLE : View.GONE);
    }

    private String categoryName(String id) {
        if (id != null) {
            for (Category category : filterCategories) {
                if (category.id.equals(id)) {
                    return category.name;
                }
            }
        }
        return getString(R.string.transactions_uncategorized);
    }

    private void pickTransactionCategory(Transaction transaction) {
        if (filterCategories.isEmpty()) {
            Toast.makeText(requireContext(), R.string.category_none_available,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[filterCategories.size() + 1];
        labels[0] = getString(R.string.transactions_uncategorized);
        for (int i = 0; i < filterCategories.size(); i++) {
            labels[i + 1] = filterCategories.get(i).name;
        }
        int checked = 0;
        if (transaction.categoryId != null) {
            for (int i = 0; i < filterCategories.size(); i++) {
                if (filterCategories.get(i).id.equals(transaction.categoryId)) {
                    checked = i + 1;
                    break;
                }
            }
        }
        final int selected = checked;
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.category_pick_title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    dialog.dismiss();
                    String next = which == 0 ? null : filterCategories.get(which - 1).id;
                    if (next == null ? transaction.categoryId == null : next.equals(transaction.categoryId)) {
                        return;
                    }
                    JSONObject patch = new JSONObject();
                    try {
                        patch.put("categoryId", next == null ? JSONObject.NULL : next);
                    } catch (JSONException ignored) {
                    }
                    finance.updateTransaction(transaction.id, patch,
                            new ResultCallback<Boolean>() {
                                @Override
                                public void onSuccess(Boolean ok) {
                                    if (!isAdded() || getView() == null) return;
                                    loadTransactions();
                                }

                                @Override
                                public void onError(String message) {
                                    if (!isAdded()) return;
                                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmMarkDone(Transaction transaction) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.transactions_done_title)
                .setMessage(R.string.transactions_done_message)
                .setNegativeButton(R.string.transaction_form_cancel, null)
                .setPositiveButton(R.string.transactions_done, (dialog, which) -> {
                    JSONObject patch = new JSONObject();
                    try {
                        patch.put("status", "completed");
                    } catch (JSONException ignored) {
                    }
                    finance.updateTransaction(transaction.id, patch,
                            new ResultCallback<Boolean>() {
                                @Override
                                public void onSuccess(Boolean ok) {
                                    if (!isAdded() || getView() == null) return;
                                    Toast.makeText(requireContext(),
                                            R.string.transaction_marked_done, Toast.LENGTH_SHORT).show();
                                    loadTransactions();
                                }

                                @Override
                                public void onError(String message) {
                                    if (!isAdded()) return;
                                    Toast.makeText(requireContext(), message,
                                            Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .show();
    }

    private void confirmDelete(Transaction transaction) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.transactions_delete_title)
                .setMessage(R.string.transactions_delete_message)
                .setNegativeButton(R.string.transaction_form_cancel, null)
                .setPositiveButton(R.string.transactions_delete, (dialog, which) ->
                        finance.deleteTransaction(transaction.id, new ResultCallback<Boolean>() {
                            @Override
                            public void onSuccess(Boolean ok) {
                                if (!isAdded() || getView() == null) return;
                                Toast.makeText(requireContext(),
                                        R.string.transaction_deleted, Toast.LENGTH_SHORT).show();
                                loadTransactions();
                            }

                            @Override
                            public void onError(String message) {
                                if (!isAdded()) return;
                                Toast.makeText(requireContext(), message,
                                        Toast.LENGTH_SHORT).show();
                            }
                        }))
                .show();
    }

    /** Opens the add form when existing is null, or the edit form for one transaction. */
    private void showTransactionDialog(@Nullable Transaction existing) {
        if (!isAdded()) return;
        if (filterAccounts.isEmpty()) {
            Toast.makeText(requireContext(), R.string.transaction_form_no_accounts,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        final boolean editing = existing != null;
        View form = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_transaction_form, null, false);

        MaterialAutoCompleteTextView directionField =
                form.findViewById(R.id.transaction_form_direction);
        TextInputLayout amountLayout = form.findViewById(R.id.transaction_form_amount_layout);
        TextInputEditText amountField = form.findViewById(R.id.transaction_form_amount);
        TextInputLayout accountLayout = form.findViewById(R.id.transaction_form_account_layout);
        MaterialAutoCompleteTextView accountField = form.findViewById(R.id.transaction_form_account);
        MaterialAutoCompleteTextView categoryField = form.findViewById(R.id.transaction_form_category);
        TextInputEditText dateField = form.findViewById(R.id.transaction_form_date);
        TextInputEditText timeField = form.findViewById(R.id.transaction_form_time);
        TextInputEditText counterpartyField = form.findViewById(R.id.transaction_form_counterparty);
        TextInputEditText descriptionField = form.findViewById(R.id.transaction_form_description);
        TextView error = form.findViewById(R.id.transaction_form_error);

        String[] directionLabels = getResources()
                .getStringArray(R.array.transaction_form_direction_labels);
        String[] directionKeys = getResources()
                .getStringArray(R.array.transaction_form_direction_keys);
        ArrayAdapter<String> directionAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1, directionLabels);
        directionField.setAdapter(directionAdapter);
        final String[] selectedDirection = {
                editing ? (existing.amount >= 0 ? "in" : "out") : "out"};
        directionField.setText(directionLabels["in".equals(selectedDirection[0]) ? 0 : 1], false);
        directionField.setOnItemClickListener((parent, view, position, id) -> {
            selectedDirection[0] = directionKeys[position];
            directionField.setError(null);
        });

        String[] accountNames = new String[filterAccounts.size()];
        int selectedAccount = 0;
        for (int i = 0; i < filterAccounts.size(); i++) {
            accountNames[i] = filterAccounts.get(i).name;
            if (editing && existing.accountId != null
                    && existing.accountId.equals(filterAccounts.get(i).id)) {
                selectedAccount = i;
            }
        }
        ArrayAdapter<String> accountAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1, accountNames);
        accountField.setAdapter(accountAdapter);
        final int[] accountIndex = {selectedAccount};
        accountField.setText(accountNames[selectedAccount], false);
        accountField.setOnItemClickListener((parent, view, position, id) -> {
            accountIndex[0] = position;
            accountLayout.setError(null);
        });

        String[] categoryLabels = new String[filterCategories.size() + 1];
        categoryLabels[0] = getString(R.string.transactions_uncategorized);
        int selectedCategory = 0;
        for (int i = 0; i < filterCategories.size(); i++) {
            categoryLabels[i + 1] = filterCategories.get(i).name;
            if (editing && existing.categoryId != null
                    && existing.categoryId.equals(filterCategories.get(i).id)) {
                selectedCategory = i + 1;
            }
        }
        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1, categoryLabels);
        categoryField.setAdapter(categoryAdapter);
        final int[] categoryIndex = {selectedCategory};
        categoryField.setText(categoryLabels[selectedCategory], false);
        categoryField.setOnItemClickListener((parent, view, position, id) -> {
            categoryIndex[0] = position;
        });

        if (editing) {
            amountField.setText(String.format(Locale.US, "%.2f", Math.abs(existing.amount)));
            counterpartyField.setText(existing.counterparty == null ? "" : existing.counterparty);
            descriptionField.setText(existing.description == null ? "" : existing.description);
        }

        Calendar selectedTime = editing
                ? parseOccurredAt(existing.occurredAt) : Calendar.getInstance();
        refreshDateTimeFields(selectedTime, dateField, timeField);
        dateField.setOnClickListener(v -> new DatePickerDialog(requireContext(),
                (picker, year, month, dayOfMonth) -> {
                    selectedTime.set(Calendar.YEAR, year);
                    selectedTime.set(Calendar.MONTH, month);
                    selectedTime.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    refreshDateTimeFields(selectedTime, dateField, timeField);
                }, selectedTime.get(Calendar.YEAR), selectedTime.get(Calendar.MONTH),
                selectedTime.get(Calendar.DAY_OF_MONTH)).show());
        timeField.setOnClickListener(v -> new TimePickerDialog(requireContext(),
                (picker, hourOfDay, minute) -> {
                    selectedTime.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    selectedTime.set(Calendar.MINUTE, minute);
                    selectedTime.set(Calendar.SECOND, 0);
                    selectedTime.set(Calendar.MILLISECOND, 0);
                    refreshDateTimeFields(selectedTime, dateField, timeField);
                }, selectedTime.get(Calendar.HOUR_OF_DAY), selectedTime.get(Calendar.MINUTE), true)
                .show());

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(editing ? R.string.transaction_form_edit_title
                        : R.string.transaction_form_add_title)
                .setView(form)
                .setNegativeButton(R.string.transaction_form_cancel, null)
                .setPositiveButton(R.string.transaction_form_save, null)
                .create();

        dialog.setOnShowListener(showing ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    error.setVisibility(View.GONE);
                    amountLayout.setError(null);
                    accountLayout.setError(null);

                    Double amount = parseAmount(text(amountField));
                    if (amount == null || amount <= 0 || amount > MAX_AMOUNT) {
                        amountLayout.setError(getString(R.string.transaction_form_error_amount));
                        return;
                    }
                    if (accountIndex[0] < 0 || accountIndex[0] >= filterAccounts.size()) {
                        accountLayout.setError(getString(R.string.transaction_form_error_account));
                        return;
                    }

                    String accountId = filterAccounts.get(accountIndex[0]).id;
                    String categoryId = categoryIndex[0] <= 0
                            || categoryIndex[0] > filterCategories.size()
                            ? null : filterCategories.get(categoryIndex[0] - 1).id;
                    double signed = "in".equals(selectedDirection[0]) ? amount : -amount;

                    try {
                        JSONObject body = new JSONObject();
                        body.put("accountId", accountId);
                        body.put("categoryId", categoryId == null ? JSONObject.NULL : categoryId);
                        body.put("amount", signed);
                        body.put("occurredAt", toIsoUtc(selectedTime));
                        String counterparty = text(counterpartyField);
                        String description = text(descriptionField);
                        body.put("counterparty",
                                counterparty.isEmpty() ? JSONObject.NULL : counterparty);
                        body.put("description",
                                description.isEmpty() ? JSONObject.NULL : description);
                        if (!editing) {
                            body.put("source", "manual");
                            body.put("status", "completed");
                        }

                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                        if (editing) {
                            finance.updateTransaction(existing.id, body,
                                    new ResultCallback<Boolean>() {
                                        @Override
                                        public void onSuccess(Boolean ok) {
                                            if (!isAdded()) return;
                                            dialog.dismiss();
                                            Toast.makeText(requireContext(),
                                                    R.string.transaction_updated,
                                                    Toast.LENGTH_SHORT).show();
                                            loadTransactions();
                                        }

                                        @Override
                                        public void onError(String message) {
                                            if (!isAdded()) return;
                                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                            error.setText(message);
                                            error.setVisibility(View.VISIBLE);
                                        }
                                    });
                        } else {
                            finance.createTransaction(body, new ResultCallback<JSONObject>() {
                                @Override
                                public void onSuccess(JSONObject result) {
                                    if (!isAdded()) return;
                                    dialog.dismiss();
                                    Toast.makeText(requireContext(),
                                            R.string.transaction_created,
                                            Toast.LENGTH_SHORT).show();
                                    page = 1;
                                    loadTransactions();
                                }

                                @Override
                                public void onError(String message) {
                                    if (!isAdded()) return;
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                    error.setText(message);
                                    error.setVisibility(View.VISIBLE);
                                }
                            });
                        }
                    } catch (JSONException e) {
                        error.setText("Could not build the transaction request.");
                        error.setVisibility(View.VISIBLE);
                    }
                }));

        dialog.show();
    }

    private static String text(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    private static Double parseAmount(String raw) {
        if (raw.isEmpty()) return null;
        try {
            double value = Double.parseDouble(raw);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Calendar parseOccurredAt(String iso) {
        Calendar calendar = Calendar.getInstance();
        if (iso == null || iso.isEmpty()) return calendar;
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
                parser.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date date = parser.parse(iso);
                if (date != null) {
                    calendar.setTime(date);
                    return calendar;
                }
            } catch (Exception ignored) {
            }
        }
        return calendar;
    }

    private static String toIsoUtc(Calendar calendar) {
        SimpleDateFormat format = new SimpleDateFormat(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(calendar.getTime());
    }

    private static void refreshDateTimeFields(Calendar calendar,
                                              TextInputEditText dateField,
                                              TextInputEditText timeField) {
        dateField.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(calendar.getTime()));
        timeField.setText(new SimpleDateFormat("HH:mm", Locale.US)
                .format(calendar.getTime()));
    }

    private boolean containsCategory(String id) {
        for (Category category : filterCategories) {
            if (category.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsAccount(String id) {
        for (Account account : filterAccounts) {
            if (account.id.equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    @Override
    public void onDestroyView() {
        searchHandler.removeCallbacks(searchRunnable);
        super.onDestroyView();
    }
}
