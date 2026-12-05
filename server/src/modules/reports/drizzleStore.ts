import { and, asc, desc, eq } from "drizzle-orm";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { accounts, transactions } from "../../db/schema.js";
import type { ReportsStore } from "./service.js";
import type { ReportsSummary } from "./schemas.js";
import type { ReceivableAgingRow } from "./schemas.js";

export function createDrizzleReportsStore(db: NeonHttpDatabase): ReportsStore {
  return {
    async loadReports(userId) {
      const accountRows = await db
        .select()
        .from(accounts)
        .where(and(eq(accounts.userId, userId), eq(accounts.type, "receivable")))
        .orderBy(asc(accounts.createdAt));

      const receivables: ReceivableAgingRow[] = [];
      const buckets = { "0-30": 0, "31-60": 0, "61-90": 0, "90+": 0 };

      for (const account of accountRows) {
        const balance = Number(account.balance) || 0;
        if (balance <= 0) {
          // Still surface the row? Web skips zero/negative balances in buckets but lists all receivables.
        }

        const [lastTxn] = await db
          .select({ occurredAt: transactions.occurredAt })
          .from(transactions)
          .where(and(eq(transactions.userId, userId), eq(transactions.accountId, account.id)))
          .orderBy(desc(transactions.occurredAt))
          .limit(1);

        const lastDate = lastTxn?.occurredAt ?? account.createdAt;
        const daysOutstanding = Math.max(
          0,
          Math.floor((Date.now() - lastDate.getTime()) / 86_400_000),
        );

        receivables.push({
          id: account.id,
          name: account.name,
          subtype: account.subtype,
          balance,
          daysOutstanding,
        });

        if (balance > 0) {
          if (daysOutstanding <= 30) buckets["0-30"] += balance;
          else if (daysOutstanding <= 60) buckets["31-60"] += balance;
          else if (daysOutstanding <= 90) buckets["61-90"] += balance;
          else buckets["90+"] += balance;
        }
      }

      const insights: string[] = [];
      const overdue = receivables.filter((r) => r.balance > 0 && r.daysOutstanding > 90);
      if (receivables.length === 0) {
        insights.push("No receivables to report.");
      } else if (overdue.length > 0) {
        insights.push(
          `${overdue.length} receivable${overdue.length === 1 ? "" : "s"} over 90 days outstanding.`,
        );
      } else {
        insights.push("All receivables are within 90 days.");
      }

      const summary: ReportsSummary = {
        buckets: {
          "0-30": round2(buckets["0-30"]),
          "31-60": round2(buckets["31-60"]),
          "61-90": round2(buckets["61-90"]),
          "90+": round2(buckets["90+"]),
        },
        receivables,
        insights,
      };
      return summary;
    },
  };
}

function round2(value: number): number {
  return Math.round(value * 100) / 100;
}
