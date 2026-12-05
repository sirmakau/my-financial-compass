import { Router } from "express";
import { sql } from "../db/client.js";

export const healthRouter: Router = Router();

healthRouter.get("/health", async (_req, res) => {
  let database: "not_configured" | "connected" | "unreachable" = "not_configured";

  if (sql) {
    try {
      await sql`select 1`;
      database = "connected";
    } catch {
      database = "unreachable";
    }
  }

  const healthy = database !== "unreachable";

  res.status(healthy ? 200 : 503).json({
    status: healthy ? "ok" : "degraded",
    uptime: Math.round(process.uptime()),
    timestamp: new Date().toISOString(),
    database,
  });
});
