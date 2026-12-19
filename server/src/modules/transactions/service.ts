import { db } from "../../db/client.js";
import { createDrizzleTransactionsStore } from "./drizzleStore.js";

export interface Transaction {
  id: string;
  accountId: string | null;
  accountName: string | null;
  categoryId: string | null;
  description: string | null;
  counterparty: string | null;
  mpesaRef: string | null;
  amount: number;
  source: string;
  status: string;
  occurredAt: string;
}

export type TransactionDirection = "all" | "in" | "out";

export interface TransactionFilters {
  accountId?: string;
  categoryId?: string;
  direction: TransactionDirection;
  q?: string;
}

export interface TransactionStore {
  listTransactions(
    userId: string,
    filters: TransactionFilters,
    limit: number,
    offset: number,
  ): Promise<Transaction[]>;
  countTransactions(userId: string, filters: TransactionFilters): Promise<number>;
  createTransaction(userId: string, input: import("./schemas.js").CreateTransactionInput): Promise<Transaction>;
  updateTransaction(
    userId: string,
    transactionId: string,
    input: import("./schemas.js").UpdateTransactionInput,
  ): Promise<Transaction | null>;
  deleteTransaction(userId: string, transactionId: string): Promise<boolean>;
}

/**
 * Transactions stay unavailable (503) until the database is configured,
 * matching every other finance module.
 */
export function createTransactionsService(): TransactionStore | null {
  return db ? createDrizzleTransactionsStore(db) : null;
}
