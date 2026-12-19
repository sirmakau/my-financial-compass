import { Router } from "express";
import { and, eq, gte } from "drizzle-orm";
import { db } from "../../db/client.js";
import { categories, transactions } from "../../db/schema.js";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import type { AuthService } from "../auth/service.js";
import type { ReportsStore } from "./service.js";
import { buildInsights } from "./insights.js";

export function createReportsRouter(store: ReportsStore | null, authService: AuthService | null): Router {
  const router = Router();

  if (!store || !authService) {
    router.use((_req, _res, next) => {
      next(new HttpError(503, "Reports are not configured on this server (DATABASE_URL and JWT secrets are required)."));
    });
    return router;
  }

  /** Two months of history, which is enough for month-over-month comparisons. */
  const loadInsights = async (userId: string) => {
    if (!db) throw new HttpError(503, "Reports are not configured on this server");

    const since = new Date();
    since.setDate(1);
    since.setMonth(since.getMonth() - 1);
    since.setHours(0, 0, 0, 0);

    const rows = await db
      .select({
        amount: transactions.amount,
        occurredAt: transactions.occurredAt,
        category: categories.name,
        description: transactions.description,
        counterparty: transactions.counterparty,
      })
      .from(transactions)
      .leftJoin(categories, eq(categories.id, transactions.categoryId))
      .where(and(eq(transactions.userId, userId), gte(transactions.occurredAt, since)));

    return buildInsights(
      rows.map((row) => ({
        amount: Number(row.amount) || 0,
        occurredAt: row.occurredAt,
        category: row.category,
        description: row.description,
        counterparty: row.counterparty,
      })),
    );
  };

  router.get(
    "/summary",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const summary = await store.loadReports(auth.userId);
      // The Android client reads insights straight off the summary.
      const analysis = await loadInsights(auth.userId);
      res.status(200).json({ ...summary, insights: analysis.insights });
    }),
  );

  router.get(
    "/insights",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      res.status(200).json(await loadInsights(auth.userId));
    }),
  );

  return router;
}
