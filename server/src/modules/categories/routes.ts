import { Router } from "express";
import { asc, eq } from "drizzle-orm";
import { z } from "zod";

import { db } from "../../db/client.js";
import { categories } from "../../db/schema.js";
import { asyncHandler } from "../../middleware/asyncHandler.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { requireAuth, type AuthContext } from "../../middleware/requireAuth.js";
import { validateBody } from "../../middleware/validate.js";
import type { AuthService } from "../auth/service.js";

/** Same defaults the Supabase signup trigger used to insert. */
const DEFAULT_CATEGORIES = [
  { name: "Salary", kind: "income", color: "#10b981", icon: "briefcase" },
  { name: "Business", kind: "income", color: "#22c55e", icon: "store" },
  { name: "Gift", kind: "income", color: "#84cc16", icon: "gift" },
  { name: "Food & Drinks", kind: "expense", color: "#f59e0b", icon: "utensils" },
  { name: "Transport", kind: "expense", color: "#3b82f6", icon: "bus" },
  { name: "Rent", kind: "expense", color: "#ef4444", icon: "home" },
  { name: "Utilities", kind: "expense", color: "#06b6d4", icon: "zap" },
  { name: "Airtime & Data", kind: "expense", color: "#8b5cf6", icon: "smartphone" },
  { name: "Shopping", kind: "expense", color: "#ec4899", icon: "shopping-bag" },
  { name: "Health", kind: "expense", color: "#f43f5e", icon: "heart-pulse" },
  { name: "Entertainment", kind: "expense", color: "#a855f7", icon: "clapperboard" },
  { name: "Fees & Charges", kind: "expense", color: "#94a3b8", icon: "receipt" },
  { name: "Loan Repayment", kind: "expense", color: "#dc2626", icon: "landmark" },
  { name: "Investment", kind: "transfer", color: "#14b8a6", icon: "trending-up" },
  { name: "Transfer", kind: "transfer", color: "#64748b", icon: "arrow-left-right" },
  { name: "Other", kind: "expense", color: "#6b7280", icon: "circle" },
] as const;

const createCategorySchema = z.object({
  name: z.string().trim().min(1).max(80),
  kind: z.enum(["income", "expense", "transfer"]).optional(),
});

export function createCategoriesRouter(authService: AuthService | null): Router {
  const router = Router();

  if (!db || !authService) {
    router.use((_req, _res, next) => {
      next(new HttpError(503, "Categories are not configured on this server (DATABASE_URL is required)."));
    });
    return router;
  }

  const database = db;
  const list = (userId: string) =>
    database.select().from(categories).where(eq(categories.userId, userId)).orderBy(asc(categories.name));

  router.get(
    "/",
    requireAuth(authService),
    asyncHandler(async (_req, res) => {
      const auth = res.locals.auth as AuthContext;
      let rows = await list(auth.userId);

      // First visit: give the account the standard categories once.
      if (rows.length === 0) {
        await database
          .insert(categories)
          .values(DEFAULT_CATEGORIES.map((c) => ({ ...c, userId: auth.userId })))
          .onConflictDoNothing();
        rows = await list(auth.userId);
      }

      res.status(200).json({ categories: rows });
    }),
  );

  router.post(
    "/",
    requireAuth(authService),
    validateBody(createCategorySchema),
    asyncHandler(async (req, res) => {
      const auth = res.locals.auth as AuthContext;
      const input = req.body as z.infer<typeof createCategorySchema>;
      const [row] = await database
        .insert(categories)
        .values({ userId: auth.userId, name: input.name, kind: input.kind ?? "expense" })
        .returning();
      res.status(201).json({ category: row });
    }),
  );

  return router;
}
