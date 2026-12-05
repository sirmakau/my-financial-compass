import { Router } from "express";
import { z } from "zod";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import type { AuthService } from "../auth/service.js";
import { parseMpesaMessages } from "./service.js";

export function createMpesaRouter(authService: AuthService | null): Router {
  const router = Router();

  if (!authService) {
    router.use((_req, _res, next) => {
      next(new HttpError(503, "M-Pesa parsing is not configured on this server (JWT secrets are required)."));
    });
    return router;
  }

  router.post(
    "/parse",
    requireAuth(authService),
    asyncHandler(async (req, res) => {
      const schema = z.object({
        messages: z.string().min(1),
        categories: z.array(z.string()).default([]),
      });
      const parsed = schema.safeParse(req.body);
      if (!parsed.success) {
        throw new HttpError(400, "Invalid parse request");
      }
      const result = parseMpesaMessages(parsed.data.messages, parsed.data.categories);
      res.status(200).json(result);
    }),
  );

  return router;
}
