import { Router } from "express";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import type { AuthService } from "../auth/service.js";
import type { ReportsStore } from "./service.js";

export function createReportsRouter(store: ReportsStore | null, authService: AuthService | null): Router {
  const router = Router();

  if (!store || !authService) {
    router.use((_req, _res, next) => {
      next(new HttpError(503, "Reports are not configured on this server (DATABASE_URL and JWT secrets are required)."));
    });
    return router;
  }

  router.get(
    "/summary",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const summary = await store.loadReports(auth.userId);
      res.status(200).json(summary);
    }),
  );

  return router;
}
