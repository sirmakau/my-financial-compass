import type { RequestHandler } from "express";

export interface RateLimitOptions {
  windowMs: number;
  max: number;
}

/**
 * Fixed-window in-memory limiter. It protects a single process only; a
 * multi-instance deployment needs a shared store, which is called out in
 * docs/IMPLEMENTATION_PROGRESS.md rather than implied to be distributed.
 */
export function rateLimit({ windowMs, max }: RateLimitOptions): RequestHandler {
  const hits = new Map<string, { count: number; resetAt: number }>();

  return (req, res, next) => {
    const now = Date.now();
    const key = `${req.ip ?? "unknown"}|${req.baseUrl}${req.path}`;
    const entry = hits.get(key);

    if (!entry || entry.resetAt <= now) {
      hits.set(key, { count: 1, resetAt: now + windowMs });
      res.setHeader("X-RateLimit-Limit", String(max));
      next();
      return;
    }

    entry.count += 1;

    if (entry.count > max) {
      res.setHeader("X-RateLimit-Limit", String(max));
      res.setHeader("Retry-After", String(Math.max(1, Math.ceil((entry.resetAt - now) / 1000))));
      res.status(429).json({ error: { message: "Too many requests. Try again shortly." } });
      return;
    }

    if (hits.size > 5_000) {
      for (const [candidate, value] of hits) {
        if (value.resetAt <= now) {
          hits.delete(candidate);
        }
      }
    }

    next();
  };
}
