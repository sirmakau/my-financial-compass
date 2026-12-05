import { desc, eq } from "drizzle-orm";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { accounts, transactions } from "../../db/schema.js";
import type { DashboardAccount, DashboardStore, DashboardTransaction } from "./service.js";

const toAccount = (row: typeof accounts.$inferSelect): DashboardAccount => ({
  id: row.id,
  name: row.name,
  type: row.type,
  subtype: row.subtype,
  balance: row.balance,
  creditLimit: row.creditLimit,
});

const toTransaction = (row: typeof transactions.$inferSelect): DashboardTransaction => ({
  id: row.id,
  description: row.description,
  counterparty: row.counterparty,
  amount: row.amount,
  occurredAt: row.occurredAt,
});

export function createDrizzleDashboardStore(db: NeonHttpDatabase): DashboardStore {
  return {
    async listAccounts(userId) {
      const rows = await db.select().from(accounts).where(eq(accounts.userId, userId));
      return rows.map(toAccount);
    },

    async listTransactions(userId, limit) {
      const rows = await db
        .select()
        .from(transactions)
        .where(eq(transactions.userId, userId))
        .orderBy(desc(transactions.occurredAt))
        .limit(limit);
      return rows.map(toTransaction);
    },
  };
}
