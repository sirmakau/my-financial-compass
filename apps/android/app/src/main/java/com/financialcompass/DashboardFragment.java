package com.financialcompass;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.FinanceRepository;
import com.financialcompass.data.ResultCallback;
import com.financialcompass.model.Category;
import com.financialcompass.model.DashboardSummary;
import com.financialcompass.model.Transaction;
import com.financialcompass.model.TransactionsPage;
import com.financialcompass.util.ChartData;
import com.financialcompass.util.MoneyFormat;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Live dashboard. Until the request completes the screen shows a spinner; it
 * never renders placeholder balances. A failed request shows the server's
 * message with a retry action.
 */
public class DashboardFragment extends Fragment {

    private AuthRepository auth;
    private FinanceRepository finance;

    private ProgressBar loading;
    private View errorCard;
    private TextView errorMessage;
    private View content;
    private TextView noAccounts;
    private TextView netWorth;
    private TextView cash;
    private TextView investments;
    private TextView debt;
    private TextView receivables;
    private View mpesaCard;
    private TextView mpesaAvailable;
    private TextView mpesaMeta;

    private TextView captureStatus;
    private TextView captureDetail;
    private MaterialButton captureAction;
    private TextView income;
    private TextView expenses;
    private TextView net;
    private LinearLayout recentContainer;
    private TextView recentEmpty;

    private CashFlowChartView cashFlowChart;
    private TextView cashFlowEmpty;
    private PieChartView spendingPie;
    private TextView spendingEmpty;
    private LinearLayout spendingLegend;
    private final TextView[] modeButtons = new TextView[4];

    private List<Transaction> transactions;
    private List<Category> categories;
    private boolean transactionsLoaded;
    private boolean categoriesLoaded;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_dashboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        auth = new AuthRepository(requireContext());
        finance = new FinanceRepository(requireContext(), auth);

        loading = view.findViewById(R.id.dashboard_loading);
        errorCard = view.findViewById(R.id.dashboard_error);
        errorMessage = view.findViewById(R.id.dashboard_error_message);
        content = view.findViewById(R.id.dashboard_content);
        noAccounts = view.findViewById(R.id.dashboard_no_accounts);
        netWorth = view.findViewById(R.id.dashboard_net_worth);
        cash = view.findViewById(R.id.dashboard_cash);
        investments = view.findViewById(R.id.dashboard_investments);
        debt = view.findViewById(R.id.dashboard_debt);
        receivables = view.findViewById(R.id.dashboard_receivables);
        mpesaCard = view.findViewById(R.id.dashboard_mpesa_card);
        mpesaAvailable = view.findViewById(R.id.dashboard_mpesa_available);
        mpesaMeta = view.findViewById(R.id.dashboard_mpesa_meta);
        income = view.findViewById(R.id.dashboard_income);
        expenses = view.findViewById(R.id.dashboard_expenses);
        net = view.findViewById(R.id.dashboard_net);
        recentContainer = view.findViewById(R.id.dashboard_recent_container);
        recentEmpty = view.findViewById(R.id.dashboard_recent_empty);

        cashFlowChart = view.findViewById(R.id.dashboard_cash_flow_chart);
        cashFlowEmpty = view.findViewById(R.id.dashboard_cash_flow_empty);
        spendingPie = view.findViewById(R.id.dashboard_spending_pie);
        spendingEmpty = view.findViewById(R.id.dashboard_spending_empty);
        spendingLegend = view.findViewById(R.id.dashboard_spending_legend);

        modeButtons[0] = view.findViewById(R.id.cashflow_mode_all);
        modeButtons[1] = view.findViewById(R.id.cashflow_mode_in);
        modeButtons[2] = view.findViewById(R.id.cashflow_mode_out);
        modeButtons[3] = view.findViewById(R.id.cashflow_mode_net);
        for (int i = 0; i < modeButtons.length; i++) {
            final int chartMode = i;
            modeButtons[i].setOnClickListener(v -> selectChartMode(chartMode));
        }
        selectChartMode(CashFlowChartView.MODE_ALL);

        captureStatus = view.findViewById(R.id.dashboard_capture_status);
        captureDetail = view.findViewById(R.id.dashboard_capture_detail);
        captureAction = view.findViewById(R.id.dashboard_capture_action);
        captureAction.setOnClickListener(v -> SmsCaptureCard.onActionPressed(this));
        updateCaptureStatus();

        MaterialButton retry = view.findViewById(R.id.dashboard_retry);
        retry.setOnClickListener(v -> {
            load();
            loadChartData();
        });

        load();
        loadChartData();
    }

    private void selectChartMode(int mode) {
        if (cashFlowChart == null) return;
        cashFlowChart.setMode(mode);
        int selectedColor = ContextCompat.getColor(requireContext(), R.color.colorForeground);
        int mutedColor = ContextCompat.getColor(requireContext(), R.color.colorMutedForeground);
        for (int i = 0; i < modeButtons.length; i++) {
            boolean selected = i == mode;
            modeButtons[i].setBackgroundResource(selected ? R.drawable.bg_pill : 0);
            modeButtons[i].setTextColor(selected ? selectedColor : mutedColor);
        }
    }

    /** Loads the last 500 transactions and the category names for the charts. */
    private void loadChartData() {
        transactionsLoaded = false;
        categoriesLoaded = false;
        transactions = Collections.emptyList();
        categories = Collections.emptyList();

        finance.loadTransactions(500, 0, null, null, "all", null,
                new ResultCallback<TransactionsPage>() {
                    @Override
                    public void onSuccess(TransactionsPage page) {
                        if (!isAdded() || getView() == null) return;
                        transactions = page.transactions;
                        transactionsLoaded = true;
                        renderChartsIfReady();
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded() || getView() == null) return;
                        transactionsLoaded = true;
                        renderChartsIfReady();
                    }
                });

        finance.loadCategories(new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> list) {
                if (!isAdded() || getView() == null) return;
                categories = list;
                categoriesLoaded = true;
                renderChartsIfReady();
            }

            @Override
            public void onError(String message) {
                if (!isAdded() || getView() == null) return;
                categoriesLoaded = true;
                renderChartsIfReady();
            }
        });
    }

    private void renderChartsIfReady() {
        if (!transactionsLoaded || !categoriesLoaded) return;
        renderCharts();
    }

    private void renderCharts() {
        ChartData.CashFlowSeries flow = ChartData.buildCashFlow(transactions);
        cashFlowChart.setSeries(flow);
        boolean hasFlow = flow.hasData();
        cashFlowChart.setVisibility(hasFlow ? View.VISIBLE : View.GONE);
        cashFlowEmpty.setVisibility(hasFlow ? View.GONE : View.VISIBLE);

        ChartData.Spending spending = ChartData.buildSpending(transactions, categories);
        boolean hasSpending = !spending.slices.isEmpty() && spending.total > 0;
        spendingPie.setData(spending.slices, spending.total);
        spendingPie.setVisibility(hasSpending ? View.VISIBLE : View.GONE);
        spendingEmpty.setVisibility(hasSpending ? View.GONE : View.VISIBLE);
        renderSpendingLegend(spending, hasSpending);
    }

    private void renderSpendingLegend(ChartData.Spending spending, boolean hasSpending) {
        spendingLegend.removeAllViews();
        if (!hasSpending) return;

        float density = getResources().getDisplayMetrics().density;
        int[] colors = PieChartView.paletteColors(requireContext());
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < spending.slices.size(); i++) {
            ChartData.SpendingSlice slice = spending.slices.get(i);
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = (int) (6 * density);

            View dot = new View(requireContext());
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                    (int) (10 * density), (int) (10 * density));
            dotParams.rightMargin = (int) (8 * density);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.RECTANGLE);
            dotBg.setCornerRadius(3 * density);
            dotBg.setColor(colors[i % colors.length]);
            dot.setBackground(dotBg);
            row.addView(dot, dotParams);

            TextView name = new TextView(requireContext());
            name.setText(slice.name);
            name.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(name, nameParams);

            TextView pct = new TextView(requireContext());
            double percent = spending.total > 0 ? slice.value / spending.total * 100 : 0;
            pct.setText(String.format(Locale.US, "%.0f%%", percent));
            pct.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
            row.addView(pct);

            spendingLegend.addView(row, rowParams);
        }
    }

    private void load() {
        if (loading == null) {
            return;
        }
        loading.setVisibility(View.VISIBLE);
        errorCard.setVisibility(View.GONE);
        content.setVisibility(View.GONE);

        finance.loadDashboard(new ResultCallback<DashboardSummary>() {
            @Override
            public void onSuccess(DashboardSummary summary) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                render(summary);
            }

            @Override
            public void onError(String message) {
                if (!isAdded() || getView() == null) {
                    return;
                }
                loading.setVisibility(View.GONE);
                content.setVisibility(View.GONE);

                if (!auth.isSignedIn()) {
                    // The refresh token was rejected; send the user back to auth.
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

    private void render(DashboardSummary summary) {
        loading.setVisibility(View.GONE);
        errorCard.setVisibility(View.GONE);
        content.setVisibility(View.VISIBLE);

        noAccounts.setVisibility(summary.hasAccounts ? View.GONE : View.VISIBLE);

        netWorth.setText(MoneyFormat.kes(summary.netWorth));
        cash.setText(MoneyFormat.kes(summary.cash));
        investments.setText(MoneyFormat.kes(summary.investments));
        debt.setText(MoneyFormat.kes(summary.debt));
        receivables.setText(MoneyFormat.kes(summary.receivables));

        boolean showMpesa = summary.mpesaCash > 0 || summary.hasFuliza;
        mpesaCard.setVisibility(showMpesa ? View.VISIBLE : View.GONE);
        if (showMpesa) {
            mpesaAvailable.setText(MoneyFormat.kes(summary.mpesaAvailable, summary.mpesaAvailable < 0));
            mpesaAvailable.setTextColor(ContextCompat.getColor(requireContext(),
                    summary.mpesaAvailable < 0 ? R.color.colorOutflow : R.color.colorForeground));
            if (summary.mpesaAvailable < 0) {
                mpesaMeta.setText(getString(R.string.dashboard_mpesa_fuliza_owed,
                        MoneyFormat.kes(summary.fulizaOwed)));
            } else if (summary.hasFuliza) {
                mpesaMeta.setText(R.string.dashboard_mpesa_fuliza_paid);
            } else {
                mpesaMeta.setText(getString(R.string.dashboard_mpesa_cash,
                        MoneyFormat.kes(summary.mpesaCash)));
            }
        }

        income.setText(MoneyFormat.kes(summary.incomeThisMonth));
        expenses.setText(MoneyFormat.kes(summary.expensesThisMonth));
        net.setText(MoneyFormat.kes(summary.netThisMonth, true));
        net.setTextColor(ContextCompat.getColor(requireContext(),
                summary.netThisMonth >= 0 ? R.color.colorInflow : R.color.colorOutflow));

        renderRecent(summary);
    }

    private void renderRecent(DashboardSummary summary) {
        recentContainer.removeAllViews();
        if (summary.recentTransactions.isEmpty()) {
            recentEmpty.setVisibility(View.VISIBLE);
            return;
        }
        recentEmpty.setVisibility(View.GONE);

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (DashboardSummary.RecentTransaction transaction : summary.recentTransactions) {
            View row = inflater.inflate(R.layout.item_dashboard_transaction, recentContainer, false);
            ((TextView) row.findViewById(R.id.transaction_title)).setText(transaction.title);
            ((TextView) row.findViewById(R.id.transaction_date))
                    .setText(MoneyFormat.dateTime(transaction.occurredAt));
            TextView amount = row.findViewById(R.id.transaction_amount);
            amount.setText(MoneyFormat.kes(transaction.amount, true));
            amount.setTextColor(ContextCompat.getColor(requireContext(),
                    transaction.amount >= 0 ? R.color.colorInflow : R.color.colorOutflow));
            recentContainer.addView(row);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        updateCaptureStatus();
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
}
