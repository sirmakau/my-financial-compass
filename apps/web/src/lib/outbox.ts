// Offline write queue. Every queued payload is already in the API's shape, so
// replaying is a straight call against the Express/Neon backend.
import { api } from "@/lib/api";

export type OutboxKind = "insert" | "update" | "delete";
export type OutboxTable = "transactions" | "accounts" | "categories";

export interface OutboxEntry {
  id: string; // local uuid
  userId: string;
  kind: OutboxKind;
  table: OutboxTable;
  payload: any; // insert: body or body[]; update: { match, patch }; delete: { id }
  createdAt: number;
  attempts: number;
  lastError?: string;
}

// v2 — payload shape changed from Postgres rows to API bodies.
const KEY = (userId: string) => `finance-outbox-v2:${userId}`;

export const outbox = {
  read(userId: string): OutboxEntry[] {
    try {
      const raw = localStorage.getItem(KEY(userId));
      return raw ? (JSON.parse(raw) as OutboxEntry[]) : [];
    } catch {
      return [];
    }
  },
  write(userId: string, entries: OutboxEntry[]) {
    try {
      localStorage.setItem(KEY(userId), JSON.stringify(entries));
      window.dispatchEvent(new CustomEvent("outbox:change", { detail: { userId, count: entries.length } }));
    } catch {
      /* quota */
    }
  },
  enqueue(userId: string, entry: Omit<OutboxEntry, "id" | "createdAt" | "attempts">) {
    const all = outbox.read(userId);
    const e: OutboxEntry = {
      ...entry,
      id: `local-${crypto.randomUUID()}`,
      createdAt: Date.now(),
      attempts: 0,
    };
    all.push(e);
    outbox.write(userId, all);
    return e;
  },
  remove(userId: string, id: string) {
    outbox.write(userId, outbox.read(userId).filter((e) => e.id !== id));
  },
  update(userId: string, id: string, patch: Partial<OutboxEntry>) {
    outbox.write(
      userId,
      outbox.read(userId).map((e) => (e.id === id ? { ...e, ...patch } : e)),
    );
  },
  clear(userId: string) {
    try {
      localStorage.removeItem(KEY(userId));
      window.dispatchEvent(new CustomEvent("outbox:change", { detail: { userId, count: 0 } }));
    } catch {
      /* noop */
    }
  },
  count(userId: string): number {
    return outbox.read(userId).length;
  },
};

const MAX_ATTEMPTS = 8;

async function runEntry(e: OutboxEntry): Promise<void> {
  if (e.table === "transactions") {
    if (e.kind === "insert") {
      if (Array.isArray(e.payload)) {
        await api("/transactions/batch", { method: "POST", body: { transactions: e.payload } });
      } else {
        await api("/transactions", { method: "POST", body: e.payload });
      }
      return;
    }
    if (e.kind === "update") {
      const { match, patch } = e.payload as { match: { id: string }; patch: Record<string, unknown> };
      await api(`/transactions/${match.id}`, { method: "PATCH", body: patch });
      return;
    }
    const { id } = e.payload as { id: string };
    await api(`/transactions/${id}`, { method: "DELETE" });
    return;
  }

  if (e.table === "accounts") {
    if (e.kind === "insert") {
      await api("/accounts", { method: "POST", body: e.payload });
      return;
    }
    const { id } = e.payload as { id: string };
    await api(`/accounts/${id}`, { method: "DELETE" });
    return;
  }

  if (e.kind === "insert") {
    await api("/categories", { method: "POST", body: e.payload });
  }
}

export async function flushOutbox(userId: string): Promise<{ ok: number; failed: number; remaining: number }> {
  const entries = outbox.read(userId);
  let ok = 0;
  let failed = 0;
  for (const e of entries) {
    try {
      await runEntry(e);
      outbox.remove(userId, e.id);
      ok++;
    } catch (err) {
      const msg = (err as Error).message ?? String(err);
      const attempts = e.attempts + 1;
      outbox.update(userId, e.id, { attempts, lastError: msg });
      failed++;
      // stop early on likely-network errors to avoid hammering
      if (/network|fetch|timeout|Failed to fetch/i.test(msg)) break;
    }
  }
  return { ok, failed, remaining: outbox.count(userId) };
}
