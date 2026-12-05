import { db } from "../../db/client.js";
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
 * Accounts stay unavailable (503) until the database is configured, matching
 * the auth and dashboard modules. Nothing is fabricated in place of data.
 */
export function createAccountsService(): AccountStore | null {
  return db ? createDrizzleAccountsStore(db) : null;
}
