import type { NextFunction, Request, Response } from "express";

export class HttpError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly details?: unknown,
  ) {
    super(message);
    this.name = "HttpError";
  }
}

export function notFoundHandler(req: Request, _res: Response, next: NextFunction) {
  next(new HttpError(404, `No route for ${req.method} ${req.originalUrl}`));
}

export function errorHandler(err: unknown, _req: Request, res: Response, _next: NextFunction) {
  const deliberate = err instanceof HttpError;
  const status = deliberate ? err.status : 500;
  // Only messages the application wrote itself reach the client. Anything else —
  // Drizzle/pg failures among them — can carry SQL, table names and bound
  // parameters, so those are logged here and replaced with a generic message.
  const message = deliberate ? err.message : "Internal server error";

  // Deliberate 5xx responses (e.g. auth disabled because env is missing) are not bugs;
  // only unexpected failures get a stack trace.
  if (status >= 500 && !deliberate) {
    console.error(err);
  }

  res.status(status).json({
    error: {
      message,
      ...(err instanceof HttpError && err.details ? { details: err.details } : {}),
    },
  });
}
