import { and, asc, eq } from "drizzle-orm";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { accounts, transactions } from "../../db/schema.js";
import { HttpError } from "../../middleware/errorHandler.js";
import type { CreateAccountInput } from "./schemas.js";
import type { Account, AccountStore, AccountType } from "./service.js";

const number = (value: string | null): number | null => (value === null ? null : Number(value));

const toAccount = (row: typeof accounts.$inferSelect): Account => ({
  id: row.id,
  name: row.name,
  type: row.type as AccountType,
  subtype: row.subtype,
  balance: Number(row.balance) || 0,
  creditLimit: number(row.creditLimit),
  interestRate: number(row.interestRate),
  notes: row.notes,
  lastInterestAccruedAt: row.lastInterestAccruedAt ? row.lastInterestAccruedAt.toISOString() : null,
  createdAt: row.createdAt.toISOString(),
});

export function createDrizzleAccountsStore(db: NeonHttpDatabase): AccountStore {
  return {
    async listAccounts(userId) {
      const rows = await db
        .select()
        .from(accounts)
        .where(eq(accounts.userId, userId))
        .orderBy(asc(accounts.createdAt));
      return rows.map(toAccount);
    },

    async createAccount(userId, input) {
      const [row] = await db
        .insert(accounts)
        .values({
          userId,
          name: input.name,
          type: input.type,
          subtype: input.subtype,
          balance: String(input.balance),
          creditLimit: input.creditLimit === null || input.creditLimit === undefined
            ? null
            : String(input.creditLimit),
          interestRate: input.interestRate === null || input.interestRate === undefined
            ? null
            : String(input.interestRate),
          notes: input.notes,
        })
        .returning();

      if (!row) {
        throw new Error("Account insert returned no row");
      }
      return toAccount(row);
    },

    async deleteAccount(userId, accountId) {
      const deleted = await db
        .delete(accounts)
        .where(and(eq(accounts.id, accountId), eq(accounts.userId, userId)))
        .returning({ id: accounts.id });
      return deleted.length > 0;
    },

    async accrueInterest(userId, accountId) {
      const [account] = await db
        .select()
        .from(accounts)
        .where(and(eq(accounts.id, accountId), eq(accounts.userId, userId)))
        .limit(1);

      if (!account) {
        throw new HttpError(404, "Account not found");
      }
      if (account.type !== "investment") {
        throw new HttpError(400, "Not an investment account");
      }
      if (!account.interestRate || Number(account.interestRate) <= 0) {
        throw new HttpError(400, "No interest rate set");
      }

      const last = account.lastInterestAccruedAt ?? account.createdAt;
      const days = Math.max(0, Math.floor((Date.now() - last.getTime()) / 86_400_000));
      if (days <= 0) {
        return 0;
      }

      const interest = Number(
        (Number(account.balance) * (Number(account.interestRate) / 100) * days / 365).toFixed(2),
      );
      if (interest <= 0) {
        return 0;
      }

      await db.insert(transactions).values({
        userId,
        accountId,
        amount: String(interest),
        occurredAt: new Date(),
        description: `Accrued interest (${days} days @ ${account.interestRate}% p.a.)`,
        source: "manual",
        status: "completed",
      });

      await db
        .update(accounts)
        .set({ lastInterestAccruedAt: new Date() })
        .where(and(eq(accounts.id, accountId), eq(accounts.userId, userId)));

      return interest;
    },
  };
}
