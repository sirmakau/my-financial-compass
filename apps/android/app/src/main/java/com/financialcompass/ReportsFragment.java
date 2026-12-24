package com.financialcompass;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.financialcompass.data.AuthRepository;
import com.financialcompass.data.FinanceRepository;
import com.financialcompass.data.ResultCallback;
import com.financialcompass.model.ReportsSummary;
import com.financialcompass.util.MoneyFormat;

import com.google.android.material.button.MaterialButton;

public class ReportsFragment extends Fragment {

    private AuthRepository auth;
    private FinanceRepository finance;

    private ProgressBar loading;
    private View errorCard;
    private TextView errorMessage;
    private View content;
    private TextView bucket030;
    private TextView bucket3160;
    private TextView bucket6190;
    private TextView bucket90Plus;
    private LinearLayout receivablesContainer;
    private TextView receivablesEmpty;
    private LinearLayout insightsContainer;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_reports, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        auth = new AuthRepository(requireContext());
        finance = new FinanceRepository(requireContext(), auth);

        loading = view.findViewById(R.id.reports_loading);
        errorCard = view.findViewById(R.id.reports_error);
        errorMessage = view.findViewById(R.id.reports_error_message);
        content = view.findViewById(R.id.reports_content);
        bucket030 = view.findViewById(R.id.reports_bucket_0_30);
        bucket3160 = view.findViewById(R.id.reports_bucket_31_60);
        bucket6190 = view.findViewById(R.id.reports_bucket_61_90);
        bucket90Plus = view.findViewById(R.id.reports_bucket_90_plus);
        receivablesContainer = view.findViewById(R.id.reports_receivables_container);
        receivablesEmpty = view.findViewById(R.id.reports_receivables_empty);
        insightsContainer = view.findViewById(R.id.reports_insights_container);

        MaterialButton retry = view.findViewById(R.id.reports_retry);
        retry.setOnClickListener(v -> load());

        MaterialButton generate = view.findViewById(R.id.reports_generate);
        generate.setOnClickListener(v -> load());

        load();
    }

    private void load() {
        if (loading == null) return;
        loading.setVisibility(View.VISIBLE);
        errorCard.setVisibility(View.GONE);
        content.setVisibility(View.GONE);

        finance.loadReports(new ResultCallback<ReportsSummary>() {
            @Override
            public void onSuccess(ReportsSummary summary) {
                if (!isAdded() || getView() == null) return;
                render(summary);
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

    private void render(ReportsSummary summary) {
        loading.setVisibility(View.GONE);
        errorCard.setVisibility(View.GONE);
        content.setVisibility(View.VISIBLE);

        bucket030.setText(MoneyFormat.kes(summary.bucket030));
        bucket3160.setText(MoneyFormat.kes(summary.bucket3160));
        bucket6190.setText(MoneyFormat.kes(summary.bucket6190));
        bucket90Plus.setText(MoneyFormat.kes(summary.bucket90Plus));

        receivablesContainer.removeAllViews();
        if (summary.receivables.isEmpty()) {
            receivablesEmpty.setVisibility(View.VISIBLE);
        } else {
            receivablesEmpty.setVisibility(View.GONE);
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            for (ReportsSummary.Receivable r : summary.receivables) {
                View row = inflater.inflate(R.layout.item_reports_receivable, receivablesContainer, false);
                ((TextView) row.findViewById(R.id.reports_receivable_name)).setText(r.name);
                TextView subtype = row.findViewById(R.id.reports_receivable_subtype);
                if (r.subtype != null && !r.subtype.isEmpty()) {
                    subtype.setText(r.subtype);
                    subtype.setVisibility(View.VISIBLE);
                } else {
                    subtype.setVisibility(View.GONE);
                }
                ((TextView) row.findViewById(R.id.reports_receivable_amount)).setText(MoneyFormat.kes(r.balance));
                TextView days = row.findViewById(R.id.reports_receivable_days);
                days.setText(String.valueOf(r.daysOutstanding));
                receivablesContainer.addView(row);
            }
        }

        insightsContainer.removeAllViews();
        if (summary.insights.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText("Click generate to get insights");
            empty.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Meta);
            insightsContainer.addView(empty);
        } else {
            for (String insight : summary.insights) {
                TextView item = new TextView(requireContext());
                item.setText("\u2022 " + insight);
                item.setTextAppearance(requireContext(), R.style.TextAppearance_MyFinancialCompass_Body);
                item.setPadding(0, 0, 0, (int) (4 * getResources().getDisplayMetrics().density));
                insightsContainer.addView(item);
            }
        }
    }
}
