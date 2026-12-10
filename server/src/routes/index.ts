import { Router } from "express";
import { createAccountsRouter } from "../modules/accounts/routes.js";
import { createAccountsService } from "../modules/accounts/service.js";
import { createAuthRouter } from "../modules/auth/routes.js";
import { createCategoriesRouter } from "../modules/categories/routes.js";
import { createAuthService } from "../modules/auth/service.js";
import { createDashboardRouter } from "../modules/dashboard/routes.js";
import { createDashboardService } from "../modules/dashboard/service.js";
import { createMpesaRouter } from "../modules/mpesa/routes.js";
import { createFoodRouter } from "../modules/food/routes.js";
import { createSmsInboxRouter } from "../modules/smsInbox/routes.js";
import { createSmsInboxService } from "../modules/smsInbox/service.js";
import { createReportsRouter } from "../modules/reports/routes.js";
import { createReportsService } from "../modules/reports/service.js";
import { createTransactionsRouter } from "../modules/transactions/routes.js";
import { createTransactionsService } from "../modules/transactions/service.js";

export const apiRouter: Router = Router();

apiRouter.get("/", (_req, res) => {
  res.json({
    name: "My Financial Compass API",
    version: "v1",
    status: "ready",
  });
});

// One auth service instance is shared by the auth routes and every route that
// verifies access tokens.
const authService = createAuthService();

apiRouter.use("/auth", createAuthRouter(authService));
apiRouter.use("/accounts", createAccountsRouter(createAccountsService(), authService));
apiRouter.use("/transactions", createTransactionsRouter(createTransactionsService(), authService));
apiRouter.use("/categories", createCategoriesRouter(authService));
apiRouter.use("/dashboard", createDashboardRouter(createDashboardService(), authService));
apiRouter.use("/reports", createReportsRouter(createReportsService(), authService));
apiRouter.use("/sms-inbox", createSmsInboxRouter(createSmsInboxService(), authService));
apiRouter.use("/mpesa", createMpesaRouter(authService));
apiRouter.use("/food", createFoodRouter(authService));
