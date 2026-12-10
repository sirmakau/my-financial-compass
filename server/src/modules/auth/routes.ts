import { Router, type Request } from "express";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { rateLimit } from "../../middleware/rateLimit.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import { validateBody } from "../../middleware/validate.js";
import {
  loginSchema,
  logoutSchema,
  refreshSchema,
  registerSchema,
  resendVerificationSchema,
  verifyEmailSchema,
  type LoginInput,
  type LogoutInput,
  type RefreshInput,
  type RegisterInput,
  type ResendVerificationInput,
  type VerifyEmailInput,
} from "./schemas.js";
import type { AuthService, RequestContext } from "./service.js";

export interface AuthRouterOptions {
  rateLimitMax?: number;
  rateLimitWindowMs?: number;
}

function requestContext(req: Request, device?: LoginInput["device"]): RequestContext {
  return {
    userAgent: req.get("user-agent")?.slice(0, 255) ?? null,
    ip: req.ip ?? null,
    device: device
      ? { id: device.id, platform: device.platform, label: device.label }
      : undefined,
  };
}

export function createAuthRouter(service: AuthService | null, options: AuthRouterOptions = {}): Router {
  const router = Router();

  if (!service) {
    router.use((_req, _res, next) => {
      next(
        new HttpError(
          503,
          "Authentication is not configured on this server (DATABASE_URL, JWT_ACCESS_SECRET and JWT_REFRESH_SECRET are required).",
        ),
      );
    });
    return router;
  }

  router.use(
    rateLimit({
      windowMs: options.rateLimitWindowMs ?? 60_000,
      max: options.rateLimitMax ?? 20,
    }),
  );

  router.post(
    "/register",
    validateBody(registerSchema),
    asyncHandler(async (req, res) => {
      const input = req.body as RegisterInput;
      const result = await service.register(input.email, input.password, requestContext(req, input.device));
      // 202 means the account exists but still needs the emailed code.
      res.status("verificationRequired" in result ? 202 : 201).json(result);
    }),
  );

  router.post(
    "/verify-email",
    rateLimit({ windowMs: 60_000, max: 10 }),
    validateBody(verifyEmailSchema),
    asyncHandler(async (req, res) => {
      const input = req.body as VerifyEmailInput;
      const result = await service.verifyEmail(
        input.email,
        input.code,
        requestContext(req, input.device),
      );
      res.status(200).json(result);
    }),
  );

  router.post(
    "/resend-verification",
    rateLimit({ windowMs: 60_000, max: 3 }),
    validateBody(resendVerificationSchema),
    asyncHandler(async (req, res) => {
      const input = req.body as ResendVerificationInput;
      await service.resendVerification(input.email);
      res.status(202).json({ sent: true });
    }),
  );

  router.post(
    "/login",
    validateBody(loginSchema),
    asyncHandler(async (req, res) => {
      const input = req.body as LoginInput;
      const result = await service.login(input.email, input.password, requestContext(req, input.device));
      res.status(200).json(result);
    }),
  );

  router.post(
    "/refresh",
    validateBody(refreshSchema),
    asyncHandler(async (req, res) => {
      const input = req.body as RefreshInput;
      const result = await service.refresh(input.refreshToken, requestContext(req, input.device));
      res.status(200).json(result);
    }),
  );

  router.post(
    "/logout",
    validateBody(logoutSchema),
    asyncHandler(async (req, res) => {
      const input = req.body as LogoutInput;
      await service.logout(input.refreshToken);
      res.status(204).end();
    }),
  );

  router.get(
    "/me",
    requireAuth(service),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      const user = await service.getUser(auth.userId);
      res.status(200).json({ user });
    }),
  );

  return router;
}
