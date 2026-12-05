import { Router } from "express";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import type { AuthService } from "../auth/service.js";
import { calculateDashboard, type DashboardStore } from "./service.js";

const RECENT_TRANSACTION_LIMIT = 500;

export function createDashboardRouter(
  store: DashboardStore | null,
  authService: AuthService | null,
): Router {
  const router = Router();

  if (!store || !authService) {
    router.use((_req, _res, next) => {
      next(
        new HttpError(
          503,
          "Dashboard data is not configured on this server (DATABASE_URL and JWT secrets are required).",
        ),
      );
    });
    return router;
  }

  router.get(
    "/summary",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const [accounts, transactions] = await Promise.all([
        store.listAccounts(auth.userId),
        store.listTransactions(auth.userId, RECENT_TRANSACTION_LIMIT),
      ]);
      res.status(200).json({ summary: calculateDashboard(accounts, transactions) });
    }),
  );

  return router;
}
