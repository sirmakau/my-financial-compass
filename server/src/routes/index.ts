import { Router } from "express";
import { createAuthRouter } from "../modules/auth/routes.js";
import { createAuthService } from "../modules/auth/service.js";

export const apiRouter: Router = Router();

apiRouter.get("/", (_req, res) => {
  res.json({
    name: "My Financial Compass API",
    version: "v1",
    status: "ready",
  });
});

apiRouter.use("/auth", createAuthRouter(createAuthService()));
