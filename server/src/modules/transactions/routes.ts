import { Router } from "express";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import { validateBody } from "../../middleware/validate.js";
import type { AuthService } from "../auth/service.js";
import {
  createTransactionSchema,
  createTransactionsBatchSchema,
  listTransactionsQuerySchema,
  updateTransactionSchema,
} from "./schemas.js";
import { z } from "zod";
import type { TransactionFilters, TransactionStore } from "./service.js";

export function createTransactionsRouter(
  store: TransactionStore | null,
  authService: AuthService | null,
): Router {
  const router = Router();

  if (!store || !authService) {
    router.use((_req, _res, next) => {
      next(
        new HttpError(
          503,
          "Transactions are not configured on this server (DATABASE_URL and JWT secrets are required).",
        ),
      );
    });
    return router;
  }

  router.get(
    "/",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const parsed = listTransactionsQuerySchema.safeParse(req.query);
      if (!parsed.success) {
        throw new HttpError(400, "Invalid query", {
          issues: parsed.error.issues.map((issue) => ({
            path: issue.path.join("."),
            message: issue.message,
          })),
        });
      }

      const query = parsed.data;
      const auth = res.locals.auth as AuthContext;
      const filters: TransactionFilters = {
        accountId: query.accountId,
        categoryId: query.categoryId,
        direction: query.direction,
        q: query.q,
      };

      const [transactions, total, allTotal] = await Promise.all([
        store.listTransactions(auth.userId, filters, query.limit, query.offset),
        store.countTransactions(auth.userId, filters),
        store.countTransactions(auth.userId, { direction: "all" }),
      ]);

      res.status(200).json({
        transactions,
        total,
        allTotal,
        limit: query.limit,
        offset: query.offset,
      });
    }),
  );

  router.post(
    "/",
    requireAuth(authService),
    validateBody(createTransactionSchema),
    asyncHandler(async (req, res) => {
      const auth = res.locals.auth as AuthContext;
      const transaction = await store.createTransaction(auth.userId, req.body);
      res.status(201).json({ transaction });
    }),
  );

  router.post(
    "/batch",
    requireAuth(authService),
    validateBody(createTransactionsBatchSchema),
    asyncHandler(async (req, res) => {
      const auth = res.locals.auth as AuthContext;
      const created = [];
      for (const input of req.body.transactions) {
        created.push(await store.createTransaction(auth.userId, input));
      }
      res.status(201).json({ transactions: created });
    }),
  );

  router.patch(
    "/:id",
    requireAuth(authService),
    validateBody(updateTransactionSchema),
    asyncHandler(async (req, res) => {
      const parsed = z.string().uuid().safeParse(req.params.id);
      if (!parsed.success) throw new HttpError(400, "Invalid transaction id");
      const auth = res.locals.auth as AuthContext;
      const transaction = await store.updateTransaction(auth.userId, parsed.data, req.body);
      if (!transaction) throw new HttpError(404, "Transaction not found");
      res.status(200).json({ transaction });
    }),
  );

  router.delete(
    "/:id",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const parsed = z.string().uuid().safeParse(req.params.id);
      if (!parsed.success) throw new HttpError(400, "Invalid transaction id");
      const auth = res.locals.auth as AuthContext;
      const deleted = await store.deleteTransaction(auth.userId, parsed.data);
      if (!deleted) throw new HttpError(404, "Transaction not found");
      res.status(204).send();
    }),
  );

  return router;
}
