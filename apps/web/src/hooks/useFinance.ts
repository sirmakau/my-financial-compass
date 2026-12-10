import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { useAuth } from "@/hooks/useAuth";
import { outbox } from "@/lib/outbox";

const isNetworkError = (err: unknown) => {
  const msg = (err as any)?.message ?? String(err ?? "");
  return /Failed to fetch|NetworkError|network|timeout|abort|ECONN|503|502|504/i.test(msg)
    || (typeof navigator !== "undefined" && navigator.onLine === false);
};

/**
 * The API speaks camelCase; the pages were written against Postgres rows, so
 * everything is mapped here and the UI keeps its existing field names.
 */

export type AccountType = "cash" | "investment" | "debt" | "receivable";
export type CategoryKind = "income" | "expense" | "transfer";
export type TxnSource = "manual" | "parsed" | "sms" | "notification";

export interface Account {
  id: string;
  user_id: string;
  name: string;
  type: AccountType;
  subtype: string | null;
  balance: number;
  credit_limit: number | null;
  interest_rate: number | null;
  notes: string | null;
  last_interest_accrued_at: string | null;
  created_at: string;
}

export interface Category {
  id: string;
  user_id: string;
  name: string;
  kind: CategoryKind;
  color: string | null;
  icon: string | null;
  created_at: string;
}

export interface Transaction {
  id: string;
  user_id: string;
  account_id: string | null;
  account_name?: string | null;
  category_id: string | null;
  description: string | null;
  counterparty: string | null;
  mpesa_ref: string | null;
  amount: number;
  source: TxnSource;
  status: "pending" | "completed";
  occurred_at: string;
  created_at: string;
}

interface ApiAccount {
  id: string;
  name: string;
  type: AccountType;
  subtype: string | null;
  balance: number;
  creditLimit: number | null;
  interestRate: number | null;
  notes: string | null;
  lastInterestAccruedAt: string | null;
  createdAt: string;
}

interface ApiTransaction {
  id: string;
  accountId: string | null;
  accountName: string | null;
  categoryId: string | null;
  description: string | null;
  counterparty: string | null;
  mpesaRef: string | null;
  amount: number;
  source: TxnSource;
  status: "pending" | "completed";
  occurredAt: string;
}

interface ApiCategory {
  id: string;
  name: string;
  kind: CategoryKind;
  color: string | null;
  icon: string | null;
  createdAt: string;
}

const toAccount = (row: ApiAccount): Account => ({
  id: row.id,
  user_id: "",
  name: row.name,
  type: row.type,
  subtype: row.subtype,
  balance: Number(row.balance),
  credit_limit: row.creditLimit === null ? null : Number(row.creditLimit),
  interest_rate: row.interestRate === null ? null : Number(row.interestRate),
  notes: row.notes,
  last_interest_accrued_at: row.lastInterestAccruedAt,
  created_at: row.createdAt,
});

const toTransaction = (row: ApiTransaction): Transaction => ({
  id: row.id,
  user_id: "",
  account_id: row.accountId,
  account_name: row.accountName,
  category_id: row.categoryId,
  description: row.description,
  counterparty: row.counterparty,
  mpesa_ref: row.mpesaRef,
  amount: Number(row.amount),
  source: row.source,
  status: row.status,
  occurred_at: row.occurredAt,
  created_at: row.occurredAt,
});

const toCategory = (row: ApiCategory): Category => ({
  id: row.id,
  user_id: "",
  name: row.name,
  kind: row.kind,
  color: row.color,
  icon: row.icon,
  created_at: row.createdAt,
});

export const useAccounts = () => {
  const { user } = useAuth();
  return useQuery({
    enabled: !!user,
    queryKey: ["accounts", user?.id],
    queryFn: async (): Promise<Account[]> => {
      const data = await api<{ accounts: ApiAccount[] }>("/accounts");
      return data.accounts.map(toAccount);
    },
  });
};

export const useCategories = () => {
  const { user } = useAuth();
  return useQuery({
    enabled: !!user,
    queryKey: ["categories", user?.id],
    queryFn: async (): Promise<Category[]> => {
      const data = await api<{ categories: ApiCategory[] }>("/categories");
      return data.categories.map(toCategory);
    },
  });
};

export const useTransactions = (limit = 200) => {
  const { user } = useAuth();
  return useQuery({
    enabled: !!user,
    queryKey: ["transactions", user?.id, limit],
    queryFn: async (): Promise<Transaction[]> => {
      const data = await api<{ transactions: ApiTransaction[] }>(
        `/transactions?limit=${Math.min(limit, 1000)}&offset=0&direction=all`,
      );
      return data.transactions.map(toTransaction);
    },
  });
};

export const useCreateAccount = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (input: {
      name: string;
      type: AccountType;
      balance?: number;
      interest_rate?: number | null;
      subtype?: string | null;
      notes?: string | null;
      credit_limit?: number | null;
    }) => {
      if (!user) throw new Error("Not authenticated");
      const data = await api<{ account: ApiAccount }>("/accounts", {
        method: "POST",
        body: {
          name: input.name,
          type: input.type,
          balance: input.balance ?? 0,
          interestRate: input.interest_rate ?? null,
          subtype: input.subtype ?? null,
          notes: input.notes ?? null,
          creditLimit: input.credit_limit ?? null,
        },
      });
      return toAccount(data.account);
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};

export const useDeleteAccount = () => {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      await api(`/accounts/${id}`, { method: "DELETE" });
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["accounts"] });
      qc.invalidateQueries({ queryKey: ["transactions"] });
    },
  });
};

export const useAccrueInterest = () => {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (accountId: string) =>
      api<{ interest: number }>(`/accounts/${accountId}/accrue-interest`, { method: "POST" }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["accounts"] });
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["categories"] });
    },
  });
};

export const useEnsureCategories = () => {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const before = await api<{ categories: ApiCategory[] }>("/categories");
      return before.categories.length;
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["categories"] });
    },
  });
};

export const useGenerateInsights = () => {
  const { user } = useAuth();
  return useMutation({
    mutationFn: async () => {
      if (!user) throw new Error("Not authenticated");
      // Still deterministic placeholder copy; wiring a model is separate work.
      return [
        "Your income has increased by 15% this month compared to last month.",
        "Consider reviewing your entertainment expenses, which are 20% higher than average.",
        "Your investment in MMF is performing well with accrued interest.",
      ];
    },
  });
};

export interface TxnInput {
  account_id: string | null;
  category_id?: string | null;
  amount: number;
  occurred_at: string;
  description?: string | null;
  counterparty?: string | null;
  mpesa_ref?: string | null;
  source?: TxnSource;
  raw_message?: string | null;
  status?: "pending" | "completed";
  metadata?: any;
}

const toApiTransaction = (input: TxnInput, source: TxnSource) => ({
  accountId: input.account_id,
  categoryId: input.category_id ?? null,
  amount: input.amount,
  occurredAt: input.occurred_at,
  description: input.description ?? null,
  counterparty: input.counterparty ?? null,
  mpesaRef: input.mpesa_ref ?? null,
  source: input.source ?? source,
  status: input.status ?? "completed",
});

export const useCreateTransaction = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (input: TxnInput) => {
      if (!user) throw new Error("Not authenticated");
      const payload = toApiTransaction(input, "manual");
      try {
        const data = await api<{ transaction: ApiTransaction }>("/transactions", {
          method: "POST",
          body: payload,
        });
        return toTransaction(data.transaction);
      } catch (err) {
        if (!isNetworkError(err)) throw err;
        const entry = outbox.enqueue(user.id, {
          userId: user.id,
          kind: "insert",
          table: "transactions",
          payload,
        });
        return {
          id: entry.id,
          user_id: user.id,
          account_id: input.account_id,
          category_id: input.category_id ?? null,
          description: input.description ?? null,
          counterparty: input.counterparty ?? null,
          mpesa_ref: input.mpesa_ref ?? null,
          amount: input.amount,
          source: payload.source,
          status: payload.status,
          occurred_at: input.occurred_at,
          created_at: new Date().toISOString(),
        } satisfies Transaction;
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};

export const useCreateTransactionsBatch = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (rows: TxnInput[]) => {
      if (!user) throw new Error("Not authenticated");
      const payload = rows.map((row) => toApiTransaction({ source: "parsed", ...row }, "parsed"));
      try {
        const data = await api<{ transactions: ApiTransaction[] }>("/transactions/batch", {
          method: "POST",
          body: { transactions: payload },
        });
        return data.transactions.map(toTransaction);
      } catch (err) {
        if (!isNetworkError(err)) throw err;
        outbox.enqueue(user.id, {
          userId: user.id,
          kind: "insert",
          table: "transactions",
          payload,
        });
        return [];
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};

/** Translates a Postgres-row style patch into the API's camelCase body. */
const toApiPatch = (patch: Partial<Transaction>) => {
  const body: Record<string, unknown> = {};
  if (patch.account_id !== undefined) body.accountId = patch.account_id;
  if (patch.category_id !== undefined) body.categoryId = patch.category_id;
  if (patch.description !== undefined) body.description = patch.description;
  if (patch.counterparty !== undefined) body.counterparty = patch.counterparty;
  if (patch.mpesa_ref !== undefined) body.mpesaRef = patch.mpesa_ref;
  if (patch.amount !== undefined) body.amount = patch.amount;
  if (patch.status !== undefined) body.status = patch.status;
  if (patch.occurred_at !== undefined) body.occurredAt = patch.occurred_at;
  return body;
};

export const useUpdateTransaction = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (input: { id: string; patch: Partial<Transaction> }) => {
      if (!user) throw new Error("Not authenticated");
      qc.setQueriesData({ queryKey: ["transactions"] }, (old: any) =>
        Array.isArray(old) ? old.map((t) => (t.id === input.id ? { ...t, ...input.patch } : t)) : old,
      );
      const body = toApiPatch(input.patch);
      try {
        await api(`/transactions/${input.id}`, { method: "PATCH", body });
      } catch (err) {
        if (!isNetworkError(err)) throw err;
        outbox.enqueue(user.id, {
          userId: user.id,
          kind: "update",
          table: "transactions",
          payload: { match: { id: input.id }, patch: body },
        });
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};

export const useDeleteTransaction = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (id: string) => {
      qc.setQueriesData({ queryKey: ["transactions"] }, (old: any) =>
        Array.isArray(old) ? old.filter((t: any) => t.id !== id) : old,
      );
      if (id.startsWith("local-") && user) {
        outbox.remove(user.id, id);
        return;
      }
      try {
        await api(`/transactions/${id}`, { method: "DELETE" });
      } catch (err) {
        if (!isNetworkError(err) || !user) throw err;
        outbox.enqueue(user.id, {
          userId: user.id,
          kind: "delete",
          table: "transactions",
          payload: { id },
        });
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};

export const useMarkTransactionDone = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (id: string) => {
      qc.setQueriesData({ queryKey: ["transactions"] }, (old: any) =>
        Array.isArray(old) ? old.map((t: any) => (t.id === id ? { ...t, status: "completed" } : t)) : old,
      );
      try {
        await api(`/transactions/${id}`, { method: "PATCH", body: { status: "completed" } });
      } catch (err) {
        if (!isNetworkError(err) || !user) throw err;
        outbox.enqueue(user.id, {
          userId: user.id,
          kind: "update",
          table: "transactions",
          payload: { match: { id }, patch: { status: "completed" } },
        });
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};

export const useCreateCategory = () => {
  const qc = useQueryClient();
  const { user } = useAuth();
  return useMutation({
    mutationFn: async (input: { name: string; kind: CategoryKind }) => {
      if (!user) throw new Error("Not authenticated");
      const data = await api<{ category: ApiCategory }>("/categories", {
        method: "POST",
        body: { name: input.name.trim(), kind: input.kind },
      });
      return toCategory(data.category);
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["categories"] });
    },
  });
};
