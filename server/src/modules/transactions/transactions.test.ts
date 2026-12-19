import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import type { AddressInfo } from "node:net";
import { after, before, test } from "node:test";
import express from "express";
import { errorHandler } from "../../middleware/errorHandler.js";
import { AuthService } from "../auth/service.js";
import type { AuthStore } from "../auth/store.js";
import { signAccessToken } from "../auth/tokens.js";
import { createTransactionsRouter } from "./routes.js";
import { listTransactionsQuerySchema } from "./schemas.js";
import type {
  Transaction,
  TransactionFilters,
  TransactionStore,
} from "./service.js";

test("transaction query defaults to the first page of all directions", () => {
  const parsed = listTransactionsQuerySchema.parse({});

  assert.equal(parsed.limit, 25);
  assert.equal(parsed.offset, 0);
  assert.equal(parsed.direction, "all");
  assert.equal(parsed.accountId, undefined);
});

test("transaction query coerces string limits and trims search", () => {
  const parsed = listTransactionsQuerySchema.parse({
    limit: "50",
    offset: "25",
    direction: "out",
    q: "  Naivas  ",
  });

  assert.equal(parsed.limit, 50);
  assert.equal(parsed.offset, 25);
  assert.equal(parsed.direction, "out");
  assert.equal(parsed.q, "Naivas");
});

test("transaction query rejects unknown directions and invalid account ids", () => {
  assert.equal(listTransactionsQuerySchema.safeParse({ direction: "sideways" }).success, false);
  assert.equal(listTransactionsQuerySchema.safeParse({ accountId: "not-a-uuid" }).success, false);
  assert.equal(listTransactionsQuerySchema.safeParse({ limit: "0" }).success, false);
  assert.equal(listTransactionsQuerySchema.safeParse({ limit: "1001" }).success, false);
});

const ACCESS_SECRET = "test-access-secret-0123456789abcdef";
const userId = randomUUID();
const accountId = randomUUID();

let lastFilters: TransactionFilters | null = null;
let lastLimit = 0;
let lastOffset = 0;

const row: Transaction = {
  id: randomUUID(),
  accountId,
  accountName: "M-Pesa",
  categoryId: null,
  description: "Groceries",
  counterparty: "Naivas",
  mpesaRef: "SDA123",
  amount: -1200,
  source: "manual",
  status: "completed",
  occurredAt: "2026-12-03T08:00:00.000Z",
};

const store: TransactionStore = {
  async listTransactions(_userId, filters, limit, offset) {
    lastFilters = filters;
    lastLimit = limit;
    lastOffset = offset;
    return [row];
  },
  async countTransactions(_userId, filters) {
    return filters.accountId ? 1 : 3;
  },
  async createTransaction(_userId, input) {
    return { ...row, ...input, id: randomUUID() };
  },
  async updateTransaction(_userId, transactionId, input) {
    return { ...row, ...input, id: transactionId };
  },
  async deleteTransaction() {
    return true;
  },
};

const authService = new AuthService({} as AuthStore, {
  accessSecret: ACCESS_SECRET,
  refreshSecret: "test-refresh-secret-0123456789ab",
  accessTtlSeconds: 900,
  refreshTtlDays: 30,
  requireEmailVerification: false,
  codeTtlMinutes: 15,
  codeMaxAttempts: 5,
  codeResendSeconds: 60,
});

const app = express();
app.use(express.json());
app.use("/api/v1/transactions", createTransactionsRouter(store, authService));
app.use(errorHandler);

let server: ReturnType<typeof app.listen>;
let baseUrl = "";
let token = "";

before(async () => {
  await new Promise<void>((resolve) => {
    server = app.listen(0, "127.0.0.1", () => resolve());
  });
  const address = server.address() as AddressInfo;
  baseUrl = `http://127.0.0.1:${address.port}/api/v1/transactions`;
  token = signAccessToken(
    { userId, sessionId: randomUUID(), ttlSeconds: 900 },
    ACCESS_SECRET,
  );
});

after(async () => {
  await new Promise<void>((resolve, reject) => {
    server.close((error) => (error ? reject(error) : resolve()));
  });
});

test("GET /transactions applies filters, pagination and returns account names", async () => {
  const categoryId = randomUUID();
  const response = await fetch(
    `${baseUrl}?limit=10&offset=10&direction=out&q=Naivas&accountId=${accountId}&categoryId=${categoryId}`,
    { headers: { authorization: `Bearer ${token}` } },
  );

  assert.equal(response.status, 200);
  const body = (await response.json()) as {
    transactions: Transaction[];
    total: number;
    allTotal: number;
    limit: number;
    offset: number;
  };

  assert.equal(body.total, 1);
  assert.equal(body.allTotal, 3);
  assert.equal(body.limit, 10);
  assert.equal(body.offset, 10);
  assert.equal(body.transactions[0]?.accountName, "M-Pesa");
  assert.deepEqual(lastFilters, { accountId, categoryId, direction: "out", q: "Naivas" });
  assert.equal(lastLimit, 10);
  assert.equal(lastOffset, 10);
});

test("GET /transactions requires an access token", async () => {
  const response = await fetch(baseUrl);
  assert.equal(response.status, 401);
});

test("GET /transactions rejects an invalid query", async () => {
  const response = await fetch(`${baseUrl}?direction=sideways`, {
    headers: { authorization: `Bearer ${token}` },
  });
  assert.equal(response.status, 400);
});
