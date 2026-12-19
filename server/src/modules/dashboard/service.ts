import { db } from "../../db/client.js";
import { createDrizzleDashboardStore } from "./drizzleStore.js";

export interface DashboardAccount {
  id: string;
  name: string;
  type: string;
  subtype: string | null;
  balance: string | number | null;
  creditLimit: string | number | null;
}

export interface DashboardTransaction {
  id: string;
  description: string | null;
  counterparty: string | null;
  amount: string | number;
  occurredAt: Date;
}

export interface DashboardStore {
  listAccounts(userId: string): Promise<DashboardAccount[]>;
  listTransactions(userId: string, limit: number): Promise<DashboardTransaction[]>;
}

export interface DashboardSummary {
  generatedAt: string;
  currency: "KES";
  netWorth: number;
  totals: {
    cash: number;
    investment: number;
    debt: number;
    receivable: number;
  };
  mpesa: {
    cash: number;
    fulizaOwed: number;
    fulizaLimit: number;
    available: number;
    hasFuliza: boolean;
  };
  month: {
    income: number;
    expense: number;
    net: number;
  };
  hasAccounts: boolean;
  hasTransactions: boolean;
  recentTransactions: Array<{
    id: string;
    title: string;
    amount: number;
    occurredAt: string;
  }>;
}

const amount = (value: string | number | null): number => Number(value) || 0;

export const isFuliza = (account: Pick<DashboardAccount, "name" | "subtype">): boolean =>
  /fuliza/i.test(account.name) || /fuliza/i.test(account.subtype ?? "");

export const isMpesa = (account: Pick<DashboardAccount, "name" | "subtype">): boolean =>
  /m[-\s]?pesa/i.test(account.name) || /m[-\s]?pesa/i.test(account.subtype ?? "");

/**
 * M-Pesa cash and Fuliza describe the same money: when the M-Pesa balance is
 * negative the shortfall is Fuliza borrowing, so the Fuliza debt must show at
 * least that amount (M-Pesa -308 → Fuliza 308 owed). With no Fuliza debt the
 * M-Pesa balance cannot be negative, so it is floored at zero.
 */
export function reconcileMpesaFuliza(
  cash: number,
  fulizaOwed: number,
  hasFuliza: boolean,
): { cash: number; fulizaOwed: number; available: number } {
  const owed = hasFuliza ? Math.max(Math.abs(fulizaOwed), Math.max(0, -cash)) : Math.abs(fulizaOwed);
  const mpesaCash = owed === 0 ? Math.max(0, cash) : cash;
  const available = mpesaCash < 0 ? Math.min(0, mpesaCash + owed) : mpesaCash - owed;
  return { cash: mpesaCash, fulizaOwed: owed, available };
}

/**
 * Pure dashboard math, mirroring apps/web/src/lib/finance.ts and the Dashboard
 * page: cash + investments + receivables - debt outside Fuliza, with M-Pesa
 * availability net of any Fuliza balance.
 */
export function calculateDashboard(
  accounts: DashboardAccount[],
  transactions: DashboardTransaction[],
  now: Date = new Date(),
): DashboardSummary {
  const sum = (rows: DashboardAccount[], fn: (account: DashboardAccount) => number) =>
    rows.reduce((total, account) => total + fn(account), 0);

  const cash = sum(
    accounts.filter((account) => account.type === "cash"),
    (account) => amount(account.balance),
  );
  const investment = sum(
    accounts.filter((account) => account.type === "investment"),
    (account) => amount(account.balance),
  );
  const receivable = sum(
    accounts.filter((account) => account.type === "receivable"),
    (account) => amount(account.balance),
  );
  const debt = sum(
    accounts.filter((account) => account.type === "debt"),
    (account) => Math.abs(amount(account.balance)),
  );
  const externalDebt = sum(
    accounts.filter((account) => account.type === "debt" && !isFuliza(account)),
    (account) => Math.abs(amount(account.balance)),
  );

  const mpesaCash = sum(
    accounts.filter((account) => account.type === "cash" && isMpesa(account)),
    (account) => amount(account.balance),
  );
  const fulizaAccount = accounts.find(
    (account) => account.type === "debt" && isFuliza(account),
  );
  const fulizaOwedStored = fulizaAccount ? Math.abs(amount(fulizaAccount.balance)) : 0;
  const fulizaLimit = fulizaAccount ? Math.abs(amount(fulizaAccount.creditLimit)) : 0;
  const reconciled = reconcileMpesaFuliza(mpesaCash, fulizaOwedStored, Boolean(fulizaAccount));
  const fulizaOwed = reconciled.fulizaOwed;
  const available = reconciled.available;

  const monthStart = new Date(now.getFullYear(), now.getMonth(), 1);
  const inMonth = transactions.filter((txn) => txn.occurredAt >= monthStart);
  const income = inMonth
    .filter((txn) => amount(txn.amount) > 0)
    .reduce((total, txn) => total + amount(txn.amount), 0);
  const expense = inMonth
    .filter((txn) => amount(txn.amount) < 0)
    .reduce((total, txn) => total + amount(txn.amount), 0);

  return {
    generatedAt: now.toISOString(),
    currency: "KES",
    netWorth: cash + investment + receivable - externalDebt,
    totals: { cash, investment, debt, receivable },
    mpesa: {
      cash: reconciled.cash,
      fulizaOwed,
      fulizaLimit,
      available,
      hasFuliza: Boolean(fulizaAccount),
    },
    month: { income, expense, net: income + expense },
    hasAccounts: accounts.length > 0,
    hasTransactions: transactions.length > 0,
    recentTransactions: transactions.slice(0, 8).map((txn) => ({
      id: txn.id,
      title: txn.counterparty || txn.description || "Transaction",
      amount: amount(txn.amount),
      occurredAt: txn.occurredAt.toISOString(),
    })),
  };
}

/**
 * Dashboard data stays unavailable (503) until the database is configured,
 * matching the auth module's behaviour. Nothing is fabricated in its place.
 */
export function createDashboardService(): DashboardStore | null {
  return db ? createDrizzleDashboardStore(db) : null;
}
