import { z } from "zod";

const optionalText = (max: number) =>
  z
    .string()
    .trim()
    .max(max)
    .optional()
    .nullable()
    .transform((value) => (value ? value : null));

/**
 * Account fields mirror the web form (apps/web/src/pages/Accounts.tsx).
 * Interest rate only applies to investments and credit limit to debt, but the
 * API stores both so the Android client can round-trip every field.
 */
export const createAccountSchema = z.object({
  name: z.string().trim().min(1, "Name is required").max(80),
  type: z.enum(["cash", "investment", "debt", "receivable"]),
  balance: z.number().min(-1_000_000_000).max(1_000_000_000).default(0),
  interestRate: z.number().min(0).max(100).optional().nullable(),
  creditLimit: z.number().min(0).max(1_000_000_000).optional().nullable(),
  subtype: optionalText(50),
  notes: optionalText(500),
});

export type CreateAccountInput = z.infer<typeof createAccountSchema>;
