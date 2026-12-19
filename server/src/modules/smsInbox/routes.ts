import { Router } from "express";
import { z } from "zod";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import type { AuthService } from "../auth/service.js";
import type { SmsInboxStore } from "./service.js";

export function createSmsInboxRouter(store: SmsInboxStore | null, authService: AuthService | null): Router {
  const router = Router();

  if (!store || !authService) {
    router.use((_req, _res, next) => {
      next(new HttpError(503, "SMS inbox is not configured on this server (DATABASE_URL and JWT secrets are required)."));
    });
    return router;
  }

  router.post(
    "/webhook",
    asyncHandler(async (req, res) => {
      const token = req.header("x-ledger-key");
      if (!token) {
        throw new HttpError(401, "Missing ledger key");
      }
      const body = typeof req.body?.message === "string" ? req.body.message : "";
      if (!body.trim()) {
        throw new HttpError(400, "Message is required");
      }
      const sender = typeof req.body?.sender === "string" ? req.body.sender : null;
      const result = await store.receiveByKey(token, body, sender);

      if (result.outcome === "unknown_key") {
        throw new HttpError(401, "Invalid ledger key");
      }

      // A repeat of an M-Pesa transaction is a success for the sender: the
      // message is already in the inbox, so the phone must stop retrying it.
      if (result.outcome === "duplicate") {
        res.status(200).json({ duplicate: true, id: result.id });
        return;
      }

      res.status(201).json({ id: result.id });
    }),
  );

  router.get(
    "/",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const items = await store.listPending(auth.userId);
      res.status(200).json({ items });
    }),
  );

  router.get(
    "/key",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      // Create on first use: a null token is not a usable answer for the phone,
      // and "Remember to also create one" is a trap for every caller.
      const token = (await store.getKey(auth.userId)) ?? (await store.createKey(auth.userId));
      res.status(200).json({ token });
    }),
  );

  router.post(
    "/key",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const token = await store.createKey(auth.userId);
      res.status(201).json({ token });
    }),
  );

  router.post(
    "/:id/dismiss",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const parsed = z.string().uuid().safeParse(req.params.id);
      if (!parsed.success) throw new HttpError(400, "Invalid inbox id");
      const auth = res.locals.auth as AuthContext;
      const ok = await store.dismiss(auth.userId, parsed.data);
      if (!ok) throw new HttpError(404, "Inbox item not found");
      res.status(204).send();
    }),
  );

  router.post(
    "/:id/approve",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const parsed = z.string().uuid().safeParse(req.params.id);
      if (!parsed.success) throw new HttpError(400, "Invalid inbox id");
      const auth = res.locals.auth as AuthContext;
      const ok = await store.approve(auth.userId, parsed.data);
      if (!ok) throw new HttpError(404, "Inbox item not found");
      res.status(204).send();
    }),
  );

  return router;
}
