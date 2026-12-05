import type { RequestHandler } from "express";
import type { ZodType } from "zod";
import { HttpError } from "./errorHandler.js";

export function validateBody<T>(schema: ZodType<T>): RequestHandler {
  return (req, _res, next) => {
    const parsed = schema.safeParse(req.body);
    if (!parsed.success) {
      next(
        new HttpError(400, "Invalid request", {
          issues: parsed.error.issues.map((issue) => ({
            path: issue.path.join("."),
            message: issue.message,
          })),
        }),
      );
      return;
    }

    req.body = parsed.data;
    next();
  };
}
