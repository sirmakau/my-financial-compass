import assert from "node:assert/strict";
import { test } from "node:test";
import {
  calculateDashboard,
  isFuliza,
  reconcileMpesaFuliza,
  type DashboardAccount,
} from "./service.js";

const account = (overrides: Partial<DashboardAccount>): DashboardAccount => ({
  id: crypto.randomUUID(),
  name: "Account",
  type: "cash",
  subtype: null,
  balance: "0",
  creditLimit: null,
  ...overrides,
});

test("net worth excludes Fuliza debt but totals include it", () => {
  const accounts = [
    account({ name: "M-Pesa", type: "cash", balance: "-600" }),
    account({ name: "Savings", type: "cash", balance: "5000" }),
    account({ name: "MMF", type: "investment", balance: "2000" }),
    account({ name: "Loan", type: "debt", balance: "-2200" }),
    account({ name: "Fuliza", type: "debt", balance: "-300", creditLimit: "1000" }),
    account({ name: "Brian", type: "receivable", balance: "500" }),
  ];

  const summary = calculateDashboard(accounts, [], new Date("2026-12-05T10:00:00Z"));

  assert.deepEqual(summary.totals, {
    cash: 4400,
    investment: 2000,
    debt: 2500,
    receivable: 500,
  });
  // cash + investment + receivable - external debt (loan only, not Fuliza)
  assert.equal(summary.netWorth, 4400 + 2000 + 500 - 2200);
  // M-Pesa -600 is Fuliza money, so the Fuliza debt shows at least 600.
  assert.equal(summary.mpesa.cash, -600);
  assert.equal(summary.mpesa.fulizaOwed, 600);
  assert.equal(summary.mpesa.fulizaLimit, 1000);
  assert.equal(summary.mpesa.available, 0);
  assert.equal(summary.hasAccounts, true);
  assert.equal(summary.hasTransactions, false);
});

test("M-Pesa availability nets Fuliza out of positive cash", () => {
  const accounts = [
    account({ name: "M-PESA wallet", type: "cash", balance: "1200" }),
    account({ name: "Fuliza", type: "debt", balance: "-200", creditLimit: "500" }),
  ];

  const summary = calculateDashboard(accounts, []);

  assert.equal(summary.mpesa.available, 1000);
  assert.equal(summary.mpesa.hasFuliza, true);
  assert.equal(summary.netWorth, 1200);
});

test("monthly income and expenses use only the current calendar month", () => {
  const now = new Date("2026-12-05T10:00:00Z");
  const transactions = [
    { id: "1", description: "Salary", counterparty: null, amount: "5000", occurredAt: new Date("2026-12-01T08:00:00Z") },
    { id: "2", description: "Groceries", counterparty: "Naivas", amount: "-1200", occurredAt: new Date("2026-12-03T08:00:00Z") },
    { id: "3", description: "Old rent", counterparty: null, amount: "-900", occurredAt: new Date("2026-11-02T08:00:00Z") },
  ];

  const summary = calculateDashboard([], transactions, now);

  assert.equal(summary.month.income, 5000);
  assert.equal(summary.month.expense, -1200);
  assert.equal(summary.month.net, 3800);
  assert.equal(summary.recentTransactions.length, 3);
  assert.equal(summary.recentTransactions[1]?.title, "Naivas");
  assert.equal(summary.hasTransactions, true);
});

test("negative M-Pesa is mirrored by Fuliza debt", () => {
  const accounts = [
    account({ name: "M-Pesa", type: "cash", balance: "-308" }),
    account({ name: "Fuliza", type: "debt", balance: "0", creditLimit: "1000" }),
  ];

  const summary = calculateDashboard(accounts, []);

  assert.equal(summary.mpesa.cash, -308);
  assert.equal(summary.mpesa.fulizaOwed, 308);
  assert.equal(summary.mpesa.available, 0);
});

test("no Fuliza debt means the M-Pesa balance is never below zero", () => {
  assert.deepEqual(reconcileMpesaFuliza(-250, 0, false), {
    cash: 0,
    fulizaOwed: 0,
    available: 0,
  });
  assert.deepEqual(reconcileMpesaFuliza(-250, 0, true), {
    cash: -250,
    fulizaOwed: 250,
    available: 0,
  });
  assert.deepEqual(reconcileMpesaFuliza(40, 0, true), {
    cash: 40,
    fulizaOwed: 0,
    available: 40,
  });
});

test("Fuliza detection matches name or subtype case-insensitively", () => {
  assert.equal(isFuliza({ name: "FULIZA", subtype: null }), true);
  assert.equal(isFuliza({ name: "Overdraft", subtype: "fuliza limit" }), true);
  assert.equal(isFuliza({ name: "Bank loan", subtype: null }), false);
});

test("empty data returns zero totals instead of omitting the summary", () => {
  const summary = calculateDashboard([], []);
  assert.equal(summary.netWorth, 0);
  assert.equal(summary.hasAccounts, false);
  assert.equal(summary.recentTransactions.length, 0);
  assert.equal(summary.currency, "KES");
});
