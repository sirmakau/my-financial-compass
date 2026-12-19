/**
 * Deterministic, server-side analysis of a user's ledger. No model calls: the
 * numbers come from the transactions themselves, so the Reports page shows
 * facts about the account rather than fixed placeholder copy.
 */

export interface InsightTransaction {
  amount: number;
  occurredAt: Date;
  category: string | null;
  description: string | null;
  counterparty: string | null;
}

export interface InsightResult {
  insights: string[];
  generatedAt: string;
  period: { currentMonth: string; transactionsAnalysed: number };
}

const money = (value: number): string =>
  `KES ${Math.round(Math.abs(value)).toLocaleString("en-KE")}`;

const monthStart = (date: Date): Date => new Date(date.getFullYear(), date.getMonth(), 1);

const percentChange = (current: number, previous: number): number | null => {
  if (previous <= 0) return null;
  return Math.round(((current - previous) / previous) * 100);
};

export function buildInsights(rows: InsightTransaction[], now = new Date()): InsightResult {
  const thisMonth = monthStart(now);
  const lastMonth = new Date(now.getFullYear(), now.getMonth() - 1, 1);

  const current = rows.filter((row) => row.occurredAt >= thisMonth);
  const previous = rows.filter((row) => row.occurredAt >= lastMonth && row.occurredAt < thisMonth);

  const sum = (list: InsightTransaction[], predicate: (amount: number) => boolean): number =>
    list.reduce((total, row) => (predicate(row.amount) ? total + row.amount : total), 0);

  const income = sum(current, (amount) => amount > 0);
  const expenses = Math.abs(sum(current, (amount) => amount < 0));
  const previousExpenses = Math.abs(sum(previous, (amount) => amount < 0));
  const previousIncome = sum(previous, (amount) => amount > 0);

  const insights: string[] = [];

  if (current.length === 0) {
    insights.push(
      "No transactions recorded this month yet. Add or import transactions and the analysis fills in automatically.",
    );
  } else {
    if (income > 0) {
      const change = percentChange(income, previousIncome);
      insights.push(
        change === null
          ? `Income this month is ${money(income)}.`
          : `Income this month is ${money(income)}, ${Math.abs(change)}% ${change >= 0 ? "higher" : "lower"} than last month.`,
      );
    }

    if (expenses > 0) {
      const change = percentChange(expenses, previousExpenses);
      insights.push(
        change === null
          ? `Spending this month is ${money(expenses)}.`
          : `Spending this month is ${money(expenses)}, ${Math.abs(change)}% ${change >= 0 ? "higher" : "lower"} than last month.`,
      );
    }

    // Top spending category.
    const byCategory = new Map<string, number>();
    for (const row of current) {
      if (row.amount >= 0) continue;
      const key = row.category ?? "Uncategorized";
      byCategory.set(key, (byCategory.get(key) ?? 0) + Math.abs(row.amount));
    }
    const top = [...byCategory.entries()].sort((a, b) => b[1] - a[1])[0];
    if (top) {
      const share = expenses > 0 ? Math.round((top[1] / expenses) * 100) : 0;
      insights.push(`${top[0]} is your largest spend at ${money(top[1])} — ${share}% of this month's expenses.`);
    }

    // Largest single outflow.
    const largest = current
      .filter((row) => row.amount < 0)
      .sort((a, b) => a.amount - b.amount)[0];
    if (largest) {
      const label = largest.counterparty ?? largest.description ?? "a single payment";
      insights.push(`Largest single payment: ${money(largest.amount)} to ${label}.`);
    }

    const net = income - expenses;
    if (income > 0) {
      const rate = Math.round((net / income) * 100);
      insights.push(
        net >= 0
          ? `You kept ${money(net)} of ${money(income)} earned this month — a ${rate}% savings rate.`
          : `You spent ${money(Math.abs(net))} more than you earned this month.`,
      );
    } else if (expenses > 0) {
      insights.push(`No income recorded this month against ${money(expenses)} of spending.`);
    }
  }

  return {
    insights,
    generatedAt: now.toISOString(),
    period: {
      // Local month, not UTC: the boundary follows the user's calendar.
      currentMonth: `${thisMonth.getFullYear()}-${String(thisMonth.getMonth() + 1).padStart(2, "0")}`,
      transactionsAnalysed: current.length,
    },
  };
}
