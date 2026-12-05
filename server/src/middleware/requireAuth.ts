import type { RequestHandler } from "express";
import type { AuthService } from "../modules/auth/service.js";
import { HttpError } from "./errorHandler.js";

export interface AuthContext {
  userId: string;
  sessionId: string;
}

export function requireAuth(service: AuthService): RequestHandler {
  return (req, res, next) => {
    const header = req.get("authorization");
    if (!header || !header.toLowerCase().startsWith("bearer ")) {
      next(new HttpError(401, "Missing access token"));
      return;
    }

    const claims = service.verifyAccessToken(header.slice(7).trim());
    if (!claims) {
      next(new HttpError(401, "Invalid or expired access token"));
      return;
    }

    res.locals.auth = { userId: claims.userId, sessionId: claims.sessionId } satisfies AuthContext;
    next();
  };
}
