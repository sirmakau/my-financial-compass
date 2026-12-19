import {
  and,
  asc,
  count,
  desc,
  eq,
  gte,
  ilike,
  lt,
  or,
  sql,
  type SQL,
} from "drizzle-orm";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { accounts, transactions } from "../../db/schema.js";
import type { CreateTransactionInput } from "./schemas.js";
import type {
  Transaction,
  TransactionFilters,
  TransactionStore,
} from "./service.js";

const escapeLike = (value: string): string => value.replace(/[%_\\]/g, "\\$&");

const conditionsFor = (userId: string, filters: TransactionFilters): SQL[] => {
  const conditions: SQL[] = [eq(transactions.userId, userId)];

  if (filters.accountId) {
    conditions.push(eq(transactions.accountId, filters.accountId));
  }
  if (filters.categoryId) {
    conditions.push(eq(transactions.categoryId, filters.categoryId));
  }
  if (filters.direction === "in") {
    conditions.push(gte(transactions.amount, "0"));
  } else if (filters.direction === "out") {
    conditions.push(lt(transactions.amount, "0"));
  }
  if (filters.q) {
    const pattern = `%${escapeLike(filters.q)}%`;
    const search = or(
      ilike(transactions.description, pattern),
      ilike(transactions.counterparty, pattern),
      ilike(transactions.mpesaRef, pattern),
    );
    if (search) {
      conditions.push(search);
    }
  }

  return conditions;
};

const adjustBalance = async (
  db: NeonHttpDatabase,
  userId: string,
  accountId: string | null,
  delta: number,
): Promise<void> => {
  if (!accountId || delta === 0) return;
  await db
    .update(accounts)
    .set({ balance: sql`${accounts.balance} + ${String(delta)}`, updatedAt: new Date() })
    .where(and(eq(accounts.id, accountId), eq(accounts.userId, userId)));
};

export function createDrizzleTransactionsStore(db: NeonHttpDatabase): TransactionStore {
  return {
    async listTransactions(userId, filters, limit, offset) {
      const rows = await db
        .select({
          id: transactions.id,
          accountId: transactions.accountId,
          accountName: accounts.name,
          categoryId: transactions.categoryId,
          description: transactions.description,
          counterparty: transactions.counterparty,
          mpesaRef: transactions.mpesaRef,
          amount: transactions.amount,
          source: transactions.source,
          status: transactions.status,
          occurredAt: transactions.occurredAt,
        })
        .from(transactions)
        .leftJoin(accounts, eq(transactions.accountId, accounts.id))
        .where(and(...conditionsFor(userId, filters)))
        .orderBy(desc(transactions.occurredAt), asc(transactions.createdAt))
        .limit(limit)
        .offset(offset);

      return rows.map((row) => ({
        id: row.id,
        accountId: row.accountId,
        accountName: row.accountName,
        categoryId: row.categoryId,
        description: row.description,
        counterparty: row.counterparty,
        mpesaRef: row.mpesaRef,
        amount: Number(row.amount) || 0,
        source: row.source,
        status: row.status,
        occurredAt: row.occurredAt.toISOString(),
      }));
    },

    async countTransactions(userId, filters) {
      const [row] = await db
        .select({ value: count() })
        .from(transactions)
        .where(and(...conditionsFor(userId, filters)));
      return Number(row?.value ?? 0);
    },

    async createTransaction(userId, input) {
      const [row] = await db
        .insert(transactions)
        .values({
          userId,
          accountId: input.accountId ?? null,
          categoryId: input.categoryId ?? null,
          description: input.description,
          counterparty: input.counterparty,
          mpesaRef: input.mpesaRef,
          amount: String(input.amount),
          source: input.source,
          status: input.status,
          occurredAt: input.occurredAt ? new Date(input.occurredAt) : new Date(),
        })
        .returning();

      if (!row) {
        throw new Error("Transaction insert returned no row");
      }

      // A completed transaction moves the balance it belongs to, matching the
      // database trigger the Supabase schema used.
      if (row.status === "completed") {
        await adjustBalance(db, userId, row.accountId, Number(row.amount) || 0);
      }

      const [account] = row.accountId
        ? await db.select({ name: accounts.name }).from(accounts).where(eq(accounts.id, row.accountId)).limit(1)
        : [];

      return {
        id: row.id,
        accountId: row.accountId,
        accountName: account?.name ?? null,
        categoryId: row.categoryId,
        description: row.description,
        counterparty: row.counterparty,
        mpesaRef: row.mpesaRef,
        amount: Number(row.amount) || 0,
        source: row.source,
        status: row.status,
        occurredAt: row.occurredAt.toISOString(),
      };
    },

    async updateTransaction(userId, transactionId, input) {
      const [existing] = await db
        .select()
        .from(transactions)
        .where(and(eq(transactions.id, transactionId), eq(transactions.userId, userId)))
        .limit(1);

      if (!existing) return null;

      const [row] = await db
        .update(transactions)
        .set({
          accountId: input.accountId === undefined ? existing.accountId : input.accountId,
          categoryId: input.categoryId === undefined ? existing.categoryId : input.categoryId,
          description: input.description === undefined ? existing.description : input.description,
          counterparty: input.counterparty === undefined ? existing.counterparty : input.counterparty,
          mpesaRef: input.mpesaRef === undefined ? existing.mpesaRef : input.mpesaRef,
          amount: input.amount === undefined ? existing.amount : String(input.amount),
          status: input.status ?? existing.status,
          occurredAt: input.occurredAt ? new Date(input.occurredAt) : existing.occurredAt,
        })
        .where(and(eq(transactions.id, transactionId), eq(transactions.userId, userId)))
        .returning();

      if (!row) return null;

      // Undo the old posting, then post the new one.
      if (existing.status === "completed") {
        await adjustBalance(db, userId, existing.accountId, -(Number(existing.amount) || 0));
      }
      if (row.status === "completed") {
        await adjustBalance(db, userId, row.accountId, Number(row.amount) || 0);
      }

      const [account] = row.accountId
        ? await db.select({ name: accounts.name }).from(accounts).where(eq(accounts.id, row.accountId)).limit(1)
        : [];

      return {
        id: row.id,
        accountId: row.accountId,
        accountName: account?.name ?? null,
        categoryId: row.categoryId,
        description: row.description,
        counterparty: row.counterparty,
        mpesaRef: row.mpesaRef,
        amount: Number(row.amount) || 0,
        source: row.source,
        status: row.status,
        occurredAt: row.occurredAt.toISOString(),
      };
    },

    async deleteTransaction(userId, transactionId) {
      const [row] = await db
        .delete(transactions)
        .where(and(eq(transactions.id, transactionId), eq(transactions.userId, userId)))
        .returning();

      if (!row) return false;

      if (row.status === "completed") {
        await adjustBalance(db, userId, row.accountId, -(Number(row.amount) || 0));
      }
      return true;
    },
  };
}
