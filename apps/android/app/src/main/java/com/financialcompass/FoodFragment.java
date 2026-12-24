package com.financialcompass;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.FinanceRepository;
import com.financialcompass.data.ResultCallback;
import com.financialcompass.model.Account;
import com.financialcompass.model.MealCombo;
import com.financialcompass.util.MoneyFormat;

import com.google.android.material.button.MaterialButton;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class FoodFragment extends Fragment {

    private AuthRepository auth;
    private FinanceRepository finance;

    private ProgressBar loading;
    private View errorCard;
    private TextView errorMessage;
    private View content;

    private TextView modeView;
    private TextView quipView;
    private TextView helbView;
    private EditText budgetInput;
    private MaterialButton shuffleBtn;
    private TextView fitView;
    private TextView nothingView;
    private LinearLayout planContainer;
    private LinearLayout categoryContainer;
    private LinearLayout browseContainer;

    private List<Account> accounts = new ArrayList<>();
    private List<MealCombo> combos = new ArrayList<>();

    private double budget = 300;
    private int shuffleSeed = 0;
    private String activeCat = "all";

    private MealCombo pending;
    private String defaultAccountId;
    private List<String> accountNames = new ArrayList<>();
    private List<String> accountIds = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_food, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        auth = new AuthRepository(requireContext());
        finance = new FinanceRepository(requireContext(), auth);

        loading = view.findViewById(R.id.food_loading);
        errorCard = view.findViewById(R.id.food_error);
        errorMessage = view.findViewById(R.id.food_error_message);
        content = view.findViewById(R.id.food_content);

        modeView = view.findViewById(R.id.food_mode);
        quipView = view.findViewById(R.id.food_quip);
        helbView = view.findViewById(R.id.food_helb);
        budgetInput = view.findViewById(R.id.food_budget);
        shuffleBtn = view.findViewById(R.id.food_shuffle);
        fitView = view.findViewById(R.id.food_fit);
        nothingView = view.findViewById(R.id.food_nothing);
        planContainer = view.findViewById(R.id.food_plan_container);
        categoryContainer = view.findViewById(R.id.food_category_container);
        browseContainer = view.findViewById(R.id.food_browse_container);

        MaterialButton retry = view.findViewById(R.id.food_retry);
        retry.setOnClickListener(v -> load());

        shuffleBtn.setOnClickListener(v -> { shuffleSeed++; render(); });

        budgetInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                try {
                    budget = Math.max(0, Double.parseDouble(s.toString()));
                } catch (Exception e) {
                    budget = 0;
                }
                render();
            }
        });

        load();
    }

    private void load() {
        if (loading == null) return;
        loading.setVisibility(View.VISIBLE);
        errorCard.setVisibility(View.GONE);
        content.setVisibility(View.GONE);

        finance.ensureFoodSeed(new ResultCallback<Integer>() {
            @Override
            public void onSuccess(Integer result) {
                // ignore
            }

            @Override
            public void onError(String message) {
                // ignore
            }
        });

        finance.loadAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> result) {
                accounts = result;
                accountNames.clear();
                accountIds.clear();
                defaultAccountId = null;
                for (Account a : accounts) {
                    accountNames.add(a.name + " · " + MoneyFormat.kes(a.balance));
                    accountIds.add(a.id);
                    if (a.type.equals("cash") && defaultAccountId == null) {
                        defaultAccountId = a.id;
                    }
                }
                if (defaultAccountId == null && !accounts.isEmpty()) {
                    defaultAccountId = accounts.get(0).id;
                }
                finance.loadFoodCombos(new ResultCallback<List<MealCombo>>() {
                    @Override
                    public void onSuccess(List<MealCombo> result) {
                        if (!isAdded() || getView() == null) return;
                        combos = result;
                        loading.setVisibility(View.GONE);
                        content.setVisibility(View.VISIBLE);
                        render();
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

    private double helbBalance() {
        double sum = 0;
        for (Account a : accounts) {
            if (a.name.toLowerCase(Locale.US).matches(".*m-?pesa.*|.*kcb.*")) {
                sum += a.balance;
            }
        }
        return sum;
    }

    private String helbMode(double bal) {
        if (bal >= 10000) return "reflected";
        if (bal >= 4000) return "normal";
        if (bal >= 1000) return "endmonth";
        return "critical";
    }

    private String modeLabel(String mode) {
        if (mode.equals("reflected")) return "HELB Reflected";
        if (mode.equals("normal")) return "Normal Operation";
        if (mode.equals("endmonth")) return "End Month";
        return "Critical Condition";
    }

    private String modeQuip(String mode) {
        if (mode.equals("reflected")) return "Chicken weather. Spend wisely.";
        if (mode.equals("normal")) return "Rice + ndengu energy.";
        if (mode.equals("endmonth")) return "Ugali + sukuma prioritized.";
        return "Tea + mandazi survival mode.";
    }

    private void render() {
        if (getView() == null) return;
        double helb = helbBalance();
        String mode = helbMode(helb);
        modeView.setText(modeLabel(mode));
        quipView.setText(modeQuip(mode));
        helbView.setText(MoneyFormat.kes(helb));

        // filtered by mode
        List<MealCombo> filtered = new ArrayList<>();
        for (MealCombo c : combos) {
            if (mode.equals("critical") && !c.category.equals("survival")) continue;
            filtered.add(c);
        }

        // affordable
        List<MealCombo> affordable = new ArrayList<>();
        for (MealCombo c : filtered) {
            if (c.cost <= budget) affordable.add(c);
        }

        // fit text
        int fitCount = affordable.size();
        fitView.setText(fitCount + " combo" + (fitCount == 1 ? "" : "s") + " fit your limit");

        // nothing
        if (affordable.isEmpty()) {
            nothingView.setVisibility(View.VISIBLE);
            double cheapest = filtered.isEmpty() ? 0 : Double.MAX_VALUE;
            for (MealCombo c : filtered) cheapest = Math.min(cheapest, c.cost);
            if (cheapest == Double.MAX_VALUE) cheapest = 0;
            nothingView.setText(filtered.isEmpty() ? getString(R.string.food_loading) :
                    String.format(Locale.US, getString(R.string.food_nothing_under),
                            formatKesNumber(budget), formatKesNumber(cheapest)));
        } else {
            nothingView.setVisibility(View.GONE);
        }

        // plan
        planContainer.removeAllViews();
        boolean showSlots = budget >= 250;
        if (!affordable.isEmpty()) {
            if (showSlots) {
                String[] meals = {"breakfast", "lunch", "supper"};
                String[] labels = {"Breakfast", "Lunch", "Supper"};
                for (int i = 0; i < meals.length; i++) {
                    List<MealCombo> picks = new ArrayList<>();
                    // shuffle affordable
                    List<MealCombo> shuffled = new ArrayList<>(affordable);
                    Collections.shuffle(shuffled, new Random(shuffleSeed));
                    for (MealCombo c : shuffled) {
                        if (c.mealType.equals(meals[i])) picks.add(c);
                    }
                    if (picks.size() > 3) picks = picks.subList(0, 3);

                    // card
                    LinearLayout card = new LinearLayout(requireContext());
                    card.setOrientation(LinearLayout.VERTICAL);
                    card.setPadding(dp(12), dp(12), dp(12), dp(12));
                    card.setBackgroundResource(R.drawable.bg_empty_state);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.setMargins(0, 0, 0, dp(8));
                    card.setLayoutParams(lp);

                    TextView title = new TextView(requireContext());
                    title.setText(labels[i]);
                    title.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_CardTitle);
                    card.addView(title);

                    TextView desc = new TextView(requireContext());
                    desc.setText(picks.isEmpty() ? "No fit — try another slot" :
                            picks.size() + " option" + (picks.size() > 1 ? "s" : ""));
                    desc.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
                    card.addView(desc);

                    for (MealCombo c : picks) {
                        MaterialButton btn = makeComboButton(c);
                        card.addView(btn);
                    }
                    if (picks.isEmpty()) {
                        TextView empty = new TextView(requireContext());
                        empty.setText("Nothing under your limit for this slot.");
                        empty.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
                        card.addView(empty);
                    }
                    planContainer.addView(card);
                }
            } else {
                LinearLayout card = new LinearLayout(requireContext());
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(12), dp(12), dp(12), dp(12));
                card.setBackgroundResource(R.drawable.bg_empty_state);
                TextView title = new TextView(requireContext());
                title.setText("Best picks under KES " + formatKesNumber(budget));
                title.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_CardTitle);
                card.addView(title);
                TextView desc = new TextView(requireContext());
                desc.setText("Tight budget — skipping the 3-meal split. Pick what fits.");
                desc.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
                card.addView(desc);

                List<MealCombo> sorted = new ArrayList<>(affordable);
                Collections.sort(sorted, new Comparator<MealCombo>() {
                    @Override public int compare(MealCombo a, MealCombo b) {
                        return Double.compare(b.cost, a.cost);
                    }
                });
                if (sorted.size() > 6) sorted = sorted.subList(0, 6);
                for (MealCombo c : sorted) {
                    card.addView(makeComboButton(c));
                }
                planContainer.addView(card);
            }
        }

        // category pills
        categoryContainer.removeAllViews();
        String[] cats = {"all", "survival", "fast", "healthy", "luxury", "street", "gym"};
        String[] catLabels = {"All", "Survival", "Fast", "Healthy", "Luxury", "Street", "Gym"};
        for (int i = 0; i < cats.length; i++) {
            final String key = cats[i];
            MaterialButton pill = new MaterialButton(requireContext());
            pill.setText(catLabels[i]);
            pill.setAllCaps(false);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.setMargins(0, 0, dp(6), 0);
            pill.setLayoutParams(plp);
            if (activeCat.equals(key)) {
                pill.setBackgroundTintList(requireContext().getColorStateList(R.color.colorPrimary));
            } else {
                pill.setBackgroundTintList(requireContext().getColorStateList(R.color.colorSecondary));
            }
            pill.setOnClickListener(v -> { activeCat = key; render(); });
            categoryContainer.addView(pill);
        }

        // browse list
        browseContainer.removeAllViews();
        List<MealCombo> browse = new ArrayList<>();
        for (MealCombo c : combos) {
            if (activeCat.equals("all") || c.category.equals(activeCat)) browse.add(c);
        }
        Collections.sort(browse, new Comparator<MealCombo>() {
            @Override public int compare(MealCombo a, MealCombo b) {
                return Double.compare(a.cost, b.cost);
            }
        });
        for (MealCombo c : browse) {
            MaterialButton btn = new MaterialButton(requireContext());
            btn.setText(c.name + "  " + MoneyFormat.kes(c.cost));
            btn.setAllCaps(false);
            btn.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
            btn.setOnClickListener(v -> openComboDialog(c));
            browseContainer.addView(btn);
        }
        if (browse.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText("No combos in this category.");
            empty.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
            browseContainer.addView(empty);
        }
    }

    private MaterialButton makeComboButton(MealCombo c) {
        MaterialButton btn = new MaterialButton(requireContext());
        btn.setText(c.name + "  " + MoneyFormat.kes(c.cost));
        btn.setAllCaps(false);
        btn.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
        btn.setOnClickListener(v -> openComboDialog(c));
        return btn;
    }

    private void openComboDialog(MealCombo combo) {
        pending = combo;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        // no separate layout; build dialog programmatically
        // We'll build programmatically to avoid missing layout
        // Use simple dialog
        builder.setTitle(combo.name);
        builder.setMessage("Cost " + MoneyFormat.kes(combo.cost) + " · " + String.join(", ", combo.items) + "\nLog this as an expense?");

        final Spinner spinner = new Spinner(requireContext());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, accountNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        if (defaultAccountId != null) {
            int idx = accountIds.indexOf(defaultAccountId);
            if (idx >= 0) spinner.setSelection(idx);
        }

        builder.setView(spinner);

        builder.setNegativeButton("Cancel", (d, w) -> { });

        builder.setNeutralButton(getString(R.string.food_just_suggest), (d, w) -> {
            // just suggest, no log
        });

        builder.setPositiveButton(getString(R.string.food_log_expense), null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            Button btn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btn.setOnClickListener(v -> {
                int pos = spinner.getSelectedItemPosition();
                if (pos < 0 || pos >= accountIds.size()) return;
                String accountId = accountIds.get(pos);
                try {
                    JSONObject o = new JSONObject();
                    o.put("accountId", accountId);
                    o.put("amount", -Math.abs(combo.cost));
                    o.put("description", combo.name);
                    o.put("source", "manual");
                    o.put("status", "completed");
                    finance.createTransaction(o, new ResultCallback<JSONObject>() {
                        @Override
                        public void onSuccess(JSONObject result) {
                            if (!isAdded()) return;
                            android.widget.Toast.makeText(requireContext(),
                                    getString(R.string.food_logged) + " " + combo.name, android.widget.Toast.LENGTH_SHORT).show();
                            dialog.dismiss();
                        }

                        @Override
                        public void onError(String message) {
                        }
                    });
                } catch (Exception ignored) {
                }
            });
        });
        dialog.show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private String formatKesNumber(double v) {
        return String.format(Locale.US, "%,.0f", v);
    }
}