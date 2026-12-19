package com.financialcompass;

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
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;

/**
 * Transactions list backed by GET /api/v1/transactions. Search, account,
 * category and direction filters are applied server-side; pagination uses the
 * returned total. Tapping a category lets the user reassign it, like the web.
 */
public class TransactionsFragment extends Fragment {

    private static final int PAGE_SIZE = 25;
    private static final long SEARCH_DEBOUNCE_MS = 350L;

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
        finance = new FinanceRepository(auth);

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
                    finance.updateTransactionCategory(transaction.id, next,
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
