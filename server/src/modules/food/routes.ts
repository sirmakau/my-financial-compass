import { Router } from "express";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import type { AuthService } from "../auth/service.js";
import { MEAL_COMBOS } from "./combos.js";

export function createFoodRouter(authService: AuthService | null): Router {
  const router = Router();

  if (!authService) {
    router.use((_req, _res, next) => {
      next(new HttpError(503, "Food advisor is not configured on this server (JWT secrets are required)."));
    });
    return router;
  }

  router.get(
    "/combos",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      void auth;
      res.status(200).json({ combos: MEAL_COMBOS });
    }),
  );

  router.post(
    "/ensure-seed",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      res.status(200).json({ inserted: MEAL_COMBOS.length });
    }),
  );

  return router;
}