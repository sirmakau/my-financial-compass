package com.financialcompass;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.financialcompass.util.MoneyFormat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

/**
 * Accounts list backed by GET /api/v1/accounts. Creation uses the same fields
 * as the web dialog; balances and notes always come from the server.
 */
public class AccountsFragment extends Fragment {

    private static final double MAX_AMOUNT = 1_000_000_000d;

    private AuthRepository auth;
    private FinanceRepository finance;

    private ProgressBar loading;
    private View errorCard;
    private TextView errorMessage;
    private View empty;
    private LinearLayout container;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_accounts, parent, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        auth = new AuthRepository(requireContext());
        finance = new FinanceRepository(requireContext(), auth);

        loading = view.findViewById(R.id.accounts_loading);
        errorCard = view.findViewById(R.id.accounts_error);
        errorMessage = view.findViewById(R.id.accounts_error_message);
        empty = view.findViewById(R.id.accounts_empty);
        container = view.findViewById(R.id.accounts_container);

        MaterialButton retry = view.findViewById(R.id.accounts_retry);
        retry.setOnClickListener(v -> load());
        MaterialButton add = view.findViewById(R.id.accounts_new);
        add.setOnClickListener(v -> showNewAccountDialog());

        load();
    }

    private void load() {
        if (loading == null) {
            return;
        }
        loading.setVisibility(View.VISIBLE);
        errorCard.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        container.setVisibility(View.GONE);

        finance.loadAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> accounts) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                render(accounts);
            }

            @Override
            public void onError(String message) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                loading.setVisibility(View.GONE);
                container.setVisibility(View.GONE);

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

    private void render(List<Account> accounts) {
        loading.setVisibility(View.GONE);
        errorCard.setVisibility(View.GONE);
        container.removeAllViews();

        if (accounts.isEmpty()) {
            empty.setVisibility(View.VISIBLE);
            container.setVisibility(View.GONE);
            return;
        }

        empty.setVisibility(View.GONE);
        container.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (Account account : accounts) {
            View card = inflater.inflate(R.layout.item_account, container, false);
            ((TextView) card.findViewById(R.id.account_name)).setText(account.name);
            ((TextView) card.findViewById(R.id.account_type)).setText(capitalize(account.type));
            ((android.widget.ImageView) card.findViewById(R.id.account_icon))
                    .setImageResource(iconFor(account.type));

            TextView balance = card.findViewById(R.id.account_balance);
            boolean isDebt = "debt".equals(account.type);
            balance.setText(MoneyFormat.kes(isDebt ? Math.abs(account.balance) : account.balance));
            balance.setTextColor(isDebt
                    ? ContextCompat.getColor(requireContext(), R.color.colorOutflow)
                    : MaterialColors.getColor(balance,
                            com.google.android.material.R.attr.colorOnSurface));
            card.findViewById(R.id.account_balance_suffix)
                    .setVisibility(isDebt ? View.VISIBLE : View.GONE);

            TextView notes = card.findViewById(R.id.account_notes);
            if (account.notes == null || account.notes.trim().isEmpty()) {
                notes.setVisibility(View.GONE);
            } else {
                notes.setText(account.notes);
                notes.setVisibility(View.VISIBLE);
            }

            com.google.android.material.button.MaterialButton accrue =
                    card.findViewById(R.id.account_accrue);
            com.google.android.material.button.MaterialButton delete =
                    card.findViewById(R.id.account_delete);

            boolean canAccrue = "investment".equals(account.type)
                    && account.hasInterestRate && account.interestRate > 0;
            accrue.setVisibility(canAccrue ? View.VISIBLE : View.GONE);

            accrue.setOnClickListener(v -> {
                accrue.setEnabled(false);
                delete.setEnabled(false);
                finance.accrueInterest(account.id, new ResultCallback<Double>() {
                    @Override
                    public void onSuccess(Double interest) {
                        if (!isAdded()) {
                            return;
                        }
                        accrue.setEnabled(true);
                        delete.setEnabled(true);
                        Toast.makeText(requireContext(),
                                R.string.accounts_interest_accrued, Toast.LENGTH_SHORT).show();
                        load();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) {
                            return;
                        }
                        accrue.setEnabled(true);
                        delete.setEnabled(true);
                        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                    }
                });
            });

            delete.setOnClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.accounts_delete_title)
                        .setMessage(getString(R.string.accounts_delete_message, account.name))
                        .setNegativeButton(R.string.account_form_cancel, null)
                        .setPositiveButton(R.string.accounts_delete_title, (dialog, which) -> {
                            accrue.setEnabled(false);
                            delete.setEnabled(false);
                            finance.deleteAccount(account.id, new ResultCallback<Boolean>() {
                                @Override
                                public void onSuccess(Boolean ignored) {
                                    if (!isAdded()) {
                                        return;
                                    }
                                    Toast.makeText(requireContext(),
                                            R.string.accounts_deleted, Toast.LENGTH_SHORT).show();
                                    load();
                                }

                                @Override
                                public void onError(String message) {
                                    if (!isAdded()) {
                                        return;
                                    }
                                    accrue.setEnabled(true);
                                    delete.setEnabled(true);
                                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
                                }
                            });
                        })
                        .show();
            });

            container.addView(card);
        }
    }

    private void showNewAccountDialog() {
        View form = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_account_form, null, false);

        TextInputLayout nameLayout = form.findViewById(R.id.account_name_layout);
        TextInputLayout typeLayout = form.findViewById(R.id.account_type_layout);
        TextInputLayout balanceLayout = form.findViewById(R.id.account_balance_layout);
        TextInputLayout interestLayout = form.findViewById(R.id.account_interest_layout);
        TextInputLayout creditLayout = form.findViewById(R.id.account_credit_limit_layout);
        TextInputEditText nameField = form.findViewById(R.id.account_name);
        MaterialAutoCompleteTextView typeField = form.findViewById(R.id.account_type);
        TextInputEditText balanceField = form.findViewById(R.id.account_balance);
        TextInputEditText interestField = form.findViewById(R.id.account_interest);
        TextInputEditText creditField = form.findViewById(R.id.account_credit_limit);
        TextInputEditText subtypeField = form.findViewById(R.id.account_subtype);
        TextInputEditText notesField = form.findViewById(R.id.account_notes);
        TextView error = form.findViewById(R.id.account_form_error);

        String[] labels = getResources().getStringArray(R.array.account_type_labels);
        String[] keys = getResources().getStringArray(R.array.account_type_keys);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1, labels);
        typeField.setAdapter(adapter);
        typeField.setText(labels[0], false);

        final String[] selectedType = {keys[0]};
        typeField.setOnItemClickListener((parent, view, position, id) -> {
            selectedType[0] = keys[position];
            interestLayout.setVisibility(
                    "investment".equals(selectedType[0]) ? View.VISIBLE : View.GONE);
            creditLayout.setVisibility(
                    "debt".equals(selectedType[0]) ? View.VISIBLE : View.GONE);
            typeLayout.setError(null);
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.account_form_title)
                .setView(form)
                .setNegativeButton(R.string.account_form_cancel, null)
                .setPositiveButton(R.string.account_form_create, null)
                .create();

        dialog.setOnShowListener(showing -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    error.setVisibility(View.GONE);
                    nameLayout.setError(null);
                    balanceLayout.setError(null);
                    interestLayout.setError(null);
                    creditLayout.setError(null);

                    String name = text(nameField);
                    if (name.isEmpty()) {
                        nameLayout.setError(getString(R.string.account_form_error_name));
                        return;
                    }

                    String balanceRaw = text(balanceField);
                    Double balance = parseAmount(balanceRaw);
                    if ((!balanceRaw.isEmpty() && balance == null)
                            || (balance != null && Math.abs(balance) > MAX_AMOUNT)) {
                        balanceLayout.setError(getString(R.string.account_form_error_balance));
                        return;
                    }
                    if (balance == null) {
                        balance = 0d;
                    }

                    String interestRaw = text(interestField);
                    Double interest = parseAmount(interestRaw);
                    if ((!interestRaw.isEmpty() && interest == null)
                            || (interest != null && (interest < 0 || interest > 100))) {
                        interestLayout.setError(getString(R.string.account_form_error_interest));
                        return;
                    }

                    String creditRaw = text(creditField);
                    Double creditLimit = parseAmount(creditRaw);
                    if ((!creditRaw.isEmpty() && creditLimit == null)
                            || (creditLimit != null
                            && (creditLimit < 0 || creditLimit > MAX_AMOUNT))) {
                        creditLayout.setError(getString(R.string.account_form_error_credit_limit));
                        return;
                    }

                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    finance.createAccount(
                            name,
                            selectedType[0],
                            balance,
                            "investment".equals(selectedType[0]) ? interest : null,
                            "debt".equals(selectedType[0]) ? creditLimit : null,
                            emptyToNull(text(subtypeField)),
                            emptyToNull(text(notesField)),
                            new ResultCallback<Account>() {
                                @Override
                                public void onSuccess(Account account) {
                                    if (!isAdded()) {
                                        return;
                                    }
                                    dialog.dismiss();
                                    Toast.makeText(requireContext(),
                                            R.string.accounts_created, Toast.LENGTH_SHORT).show();
                                    load();
                                }

                                @Override
                                public void onError(String message) {
                                    if (!isAdded()) {
                                        return;
                                    }
                                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                    error.setText(message);
                                    error.setVisibility(View.VISIBLE);
                                }
                            });
                }));

        dialog.show();
    }

    private static int iconFor(String type) {
        switch (type) {
            case "investment":
                return R.drawable.ic_account_investment;
            case "debt":
                return R.drawable.ic_account_debt;
            case "receivable":
                return R.drawable.ic_account_receivable;
            case "cash":
            default:
                return R.drawable.ic_account_cash;
        }
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static String text(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    private static Double parseAmount(String raw) {
        if (raw.isEmpty()) {
            return null;
        }
        try {
            double value = Double.parseDouble(raw);
            return Double.isFinite(value) ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }
}
