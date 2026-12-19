import { z } from "zod";

/** Query string for GET /api/v1/transactions; mirrors the web page's filters. */
export const listTransactionsQuerySchema = z.object({
  limit: z.coerce.number().int().min(1).max(1000).default(25),
  offset: z.coerce.number().int().min(0).default(0),
  accountId: z.string().uuid().optional(),
  categoryId: z.string().uuid().optional(),
  direction: z.enum(["all", "in", "out"]).default("all"),
  q: z.string().trim().max(200).optional(),
});

export type ListTransactionsQuery = z.infer<typeof listTransactionsQuerySchema>;

const optionalText = (max: number) =>
  z
    .union([z.string().trim().max(max), z.null()])
    .optional()
    .transform((value) => (value ? value : null));

export const createTransactionSchema = z.object({
  accountId: z.string().uuid().nullable().optional(),
  amount: z.number().min(-1_000_000_000).max(1_000_000_000),
  description: optionalText(500),
  counterparty: optionalText(200),
  mpesaRef: optionalText(100),
  categoryId: z.string().uuid().nullable().optional(),
  occurredAt: z.string().datetime().optional(),
  source: z.enum(["manual", "parsed", "sms", "notification"]).default("manual"),
  status: z.enum(["pending", "completed"]).default("completed"),
});

export const createTransactionsBatchSchema = z.object({
  transactions: z.array(createTransactionSchema).min(1).max(500),
});

export type CreateTransactionInput = z.infer<typeof createTransactionSchema>;

export const updateTransactionSchema = z.object({
  accountId: z.string().uuid().nullable().optional(),
  amount: z.number().min(-1_000_000_000).max(1_000_000_000).optional(),
  description: optionalText(500).optional(),
  counterparty: optionalText(200).optional(),
  mpesaRef: optionalText(100).optional(),
  categoryId: z.string().uuid().nullable().optional(),
  occurredAt: z.string().datetime().optional(),
  status: z.enum(["pending", "completed"]).optional(),
});

export type UpdateTransactionInput = z.infer<typeof updateTransactionSchema>;
