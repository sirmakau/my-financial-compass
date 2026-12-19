import { Router } from "express";
import { desc, eq } from "drizzle-orm";
import { db } from "../../db/client.js";
import { accountSnapshots, accounts as accountsTable } from "../../db/schema.js";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import { validateBody } from "../../middleware/validate.js";
import type { AuthService } from "../auth/service.js";
import { z } from "zod";
import { createAccountSchema, type CreateAccountInput } from "./schemas.js";
import { reconcileAccountBalances, type AccountStore } from "./service.js";

export function createAccountsRouter(
  store: AccountStore | null,
  authService: AuthService | null,
): Router {
  const router = Router();

  if (!store || !authService) {
    router.use((_req, _res, next) => {
      next(
        new HttpError(
          503,
          "Accounts are not configured on this server (DATABASE_URL and JWT secrets are required).",
        ),
      );
    });
    return router;
  }

  router.get(
    "/",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const accounts = await store.listAccounts(auth.userId);
      res.status(200).json({ accounts: reconcileAccountBalances(accounts) });
    }),
  );

  router.post(
    "/",
    requireAuth(authService),
    validateBody(createAccountSchema),
    asyncHandler(async (req, res) => {
      const auth = res.locals.auth as AuthContext;
      const account = await store.createAccount(auth.userId, req.body as CreateAccountInput);
      res.status(201).json({ account });
    }),
  );

  router.delete(
    "/:id",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const parsed = z.string().uuid().safeParse(req.params.id);
      if (!parsed.success) {
        throw new HttpError(400, "Invalid account id");
      }
      const auth = res.locals.auth as AuthContext;
      const deleted = await store.deleteAccount(auth.userId, parsed.data);
      if (!deleted) {
        throw new HttpError(404, "Account not found");
      }
      res.status(204).send();
    }),
  );

  router.get(
    "/snapshots",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      if (!db) throw new HttpError(503, "Snapshots are not configured on this server");
      const rows = await db
        .select()
        .from(accountSnapshots)
        .where(eq(accountSnapshots.userId, auth.userId))
        .orderBy(desc(accountSnapshots.snapshotAt))
        .limit(10);
      res.status(200).json({ snapshots: rows });
    }),
  );

  router.post(
    "/reset",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const auth = res.locals.auth as AuthContext;
      if (!db) throw new HttpError(503, "Snapshots are not configured on this server");
      const note = typeof req.body?.note === "string" ? req.body.note.slice(0, 500) : null;

      const rows = await store.listAccounts(auth.userId);
      const netWorth = rows.reduce((total, account) => {
        const balance = Number(account.balance) || 0;
        return total + (account.type === "debt" ? -Math.abs(balance) : balance);
      }, 0);

      await db.insert(accountSnapshots).values({
        userId: auth.userId,
        note,
        totalNetWorth: String(netWorth),
        accountsData: rows.map((a) => ({ name: a.name, type: a.type, balance: a.balance })),
      });

      await db
        .update(accountsTable)
        .set({ balance: "0", updatedAt: new Date() })
        .where(eq(accountsTable.userId, auth.userId));

      res.status(200).json({ reset: rows.length, totalNetWorth: netWorth });
    }),
  );

  router.post(
    "/:id/accrue-interest",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const parsed = z.string().uuid().safeParse(req.params.id);
      if (!parsed.success) {
        throw new HttpError(400, "Invalid account id");
      }
      const auth = res.locals.auth as AuthContext;
      const interest = await store.accrueInterest(auth.userId, parsed.data);
      res.status(200).json({ interest });
    }),
  );

  return router;
}
