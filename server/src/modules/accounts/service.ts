import { db } from "../../db/client.js";
import { isFuliza, isMpesa, reconcileMpesaFuliza } from "../dashboard/service.js";
import { createDrizzleAccountsStore } from "./drizzleStore.js";
import type { CreateAccountInput } from "./schemas.js";

export type AccountType = "cash" | "investment" | "debt" | "receivable";

/** Serialised account shape shared by the API and the Android client. */
export interface Account {
  id: string;
  name: string;
  type: AccountType;
  subtype: string | null;
  balance: number;
  creditLimit: number | null;
  interestRate: number | null;
  notes: string | null;
  lastInterestAccruedAt: string | null;
  createdAt: string;
}

export interface AccountStore {
  listAccounts(userId: string): Promise<Account[]>;
  createAccount(userId: string, input: CreateAccountInput): Promise<Account>;
  deleteAccount(userId: string, accountId: string): Promise<boolean>;
  accrueInterest(userId: string, accountId: string): Promise<number>;
}

/**
 * Applies the M-Pesa / Fuliza rule to the stored balances before they are sent
 * to a client: a negative M-Pesa balance is Fuliza borrowing, so the Fuliza
 * debt shows at least that amount, and with no Fuliza debt the M-Pesa balance
 * cannot be negative. The stored rows are left untouched.
 */
export function reconcileAccountBalances(accounts: Account[]): Account[] {
  const mpesaCash = accounts.filter((account) => account.type === "cash" && isMpesa(account));
  if (mpesaCash.length !== 1) return accounts;

  const cash = mpesaCash[0]!;
  const fuliza = accounts.find((account) => account.type === "debt" && isFuliza(account));
  const owed = fuliza ? Math.abs(fuliza.balance) : 0;
  const reconciled = reconcileMpesaFuliza(cash.balance, owed, Boolean(fuliza));
  if (reconciled.cash === cash.balance && reconciled.fulizaOwed === owed) return accounts;

  return accounts.map((account) => {
    if (account.id === cash.id) return { ...account, balance: reconciled.cash };
    if (fuliza && account.id === fuliza.id) return { ...account, balance: -reconciled.fulizaOwed };
    return account;
  });
}

/**
 * Accounts stay unavailable (503) until the database is configured, matching
 * the auth and dashboard modules. Nothing is fabricated in place of data.
 */
export function createAccountsService(): AccountStore | null {
  return db ? createDrizzleAccountsStore(db) : null;
}
