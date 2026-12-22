import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import cors from "cors";
import express, { type Express } from "express";
import helmet from "helmet";
import { env } from "./config/env.js";
import { errorHandler, notFoundHandler } from "./middleware/errorHandler.js";
import { healthRouter } from "./routes/health.js";
import { apiRouter } from "./routes/index.js";

const moduleDir = path.dirname(fileURLToPath(import.meta.url));
// In development this resolves to <root>/apps/web/dist, and in production the
// compiled server lives at <root>/server/dist so it resolves to the same place.
const webDist = path.resolve(moduleDir, "../../apps/web/dist");
const webIndex = path.join(webDist, "index.html");

export function createApp(): Express {
  const app = express();

  app.disable("x-powered-by");
  // CSP stays off because the same process serves the built SPA; the other
  // helmet defaults (HSTS, nosniff, frame denial, referrer policy) apply.
  app.use(
    helmet({
      contentSecurityPolicy: false,
      crossOriginResourcePolicy: { policy: "cross-origin" },
    }),
  );
  app.use(
    cors({
      origin: env.CORS_ORIGIN.split(",").map((origin) => origin.trim().replace(/\/+$/, "")),
      credentials: true,
    }),
  );
  app.use(express.json({ limit: "1mb" }));

  app.use(healthRouter);
  app.use("/api/v1", apiRouter);

  // Serve the built React app when it exists, matching the Render deployment
  // model where one service hosts both the API and the web build.
  if (fs.existsSync(webIndex)) {
    app.use(express.static(webDist));
    app.get("*", (req, res, next) => {
      if (req.path.startsWith("/api") || req.path === "/health") {
        next();
        return;
      }
      res.sendFile(webIndex);
    });
  }

  app.use(notFoundHandler);
  app.use(errorHandler);

  return app;
}
