import assert from "node:assert/strict";
import { test } from "node:test";
import { buildInsights, type InsightTransaction } from "./insights.js";

const at = (year: number, month: number, day: number): Date => new Date(year, month - 1, day, 12);
const now = at(2026, 12, 11);

const row = (overrides: Partial<InsightTransaction>): InsightTransaction => ({
  amount: 0,
  occurredAt: at(2026, 12, 2),
  category: null,
  description: null,
  counterparty: null,
  ...overrides,
});

test("insights compare this month against last month", () => {
  const result = buildInsights(
    [
      row({ amount: 50_000, category: "Salary", occurredAt: at(2026, 12, 1) }),
      row({ amount: -10_000, category: "Food & Drinks", occurredAt: at(2026, 12, 3) }),
      row({ amount: 40_000, category: "Salary", occurredAt: at(2026, 11, 1) }),
      row({ amount: -8_000, category: "Rent", occurredAt: at(2026, 11, 2) }),
    ],
    now,
  );

  assert.equal(result.period.currentMonth, "2026-12");
  assert.equal(result.period.transactionsAnalysed, 2);
  assert.ok(result.insights.some((line) => line.includes("Income this month is KES 50,000")));
  assert.ok(result.insights.some((line) => line.includes("Spending this month is KES 10,000")));
  assert.ok(result.insights.some((line) => line.includes("Food & Drinks is your largest spend")));
});

test("savings rate uses the current month's income and expenses", () => {
  const result = buildInsights(
    [row({ amount: 20_000 }), row({ amount: -5_000 })],
    now,
  );

  assert.ok(result.insights.some((line) => line.includes("a 75% savings rate")));
});

test("an empty month returns guidance instead of invented figures", () => {
  const result = buildInsights([row({ amount: -2_000, occurredAt: at(2026, 11, 5) })], now);

  assert.equal(result.insights.length, 1);
  assert.match(result.insights[0], /No transactions recorded this month/);
});
