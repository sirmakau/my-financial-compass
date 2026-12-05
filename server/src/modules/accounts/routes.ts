import { Router } from "express";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import { validateBody } from "../../middleware/validate.js";
import type { AuthService } from "../auth/service.js";
import { z } from "zod";
import { createAccountSchema, type CreateAccountInput } from "./schemas.js";
import type { AccountStore } from "./service.js";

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
      res.status(200).json({ accounts });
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
