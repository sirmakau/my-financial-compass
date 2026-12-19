import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import type { AddressInfo } from "node:net";
import { after, before, test } from "node:test";
import express from "express";
import { errorHandler } from "../../middleware/errorHandler.js";
import type { AuthService } from "../auth/service.js";
import { extractMpesaCode } from "../mpesa/code.js";
import { createSmsInboxRouter } from "./routes.js";
import type { ReceiveResult, SmsInboxStore } from "./service.js";

test("the confirmation code is read from the leading token", () => {
  assert.equal(
    extractMpesaCode("SKQ1ABC2DE Confirmed. Ksh1,000.00 sent to NAIVAS 0712345678 on 1/12/26 at 9:15 AM."),
    "SKQ1ABC2DE",
  );
});

test("a labelled code is found when the message does not start with one", () => {
  assert.equal(
    extractMpesaCode("You have received Ksh500.00 from JANE DOE. Transaction code: TJK7R2M9QX."),
    "TJK7R2M9QX",
  );
});

test("amounts, phone numbers and dates are never mistaken for a code", () => {
  assert.equal(extractMpesaCode("You have received Ksh1,000.00 from JANE DOE 0712345678 on 1/12/26"), null);
  assert.equal(extractMpesaCode("0712345678 Ksh250.00"), null);
  assert.equal(extractMpesaCode(""), null);
});

test("M-Pesa transaction codes are uppercased and length checked", () => {
  assert.equal(extractMpesaCode("skq1abc2de Confirmed. Ksh20.00 paid to MATATU."), "SKQ1ABC2DE");
  // Eleven characters is not an M-Pesa code.
  assert.equal(extractMpesaCode("SKQ1ABC2DEZ Confirmed. Ksh20.00 paid to MATATU."), null);
});

/** Mirrors the SQL uniqueness: one row per (user, transaction code). */
class MemoryInboxStore implements SmsInboxStore {
  rows: Array<{ id: string; userId: string; body: string; code: string | null }> = [];
  token = "ledger-key-1";
  userId = randomUUID();

  async listPending() {
    return [];
  }
  async dismiss() {
    return false;
  }
  async approve() {
    return false;
  }
  async getKey() {
    return this.token;
  }
  async createKey() {
    return this.token;
  }

  async receiveByKey(token: string, body: string, _sender: string | null): Promise<ReceiveResult> {
    if (token !== this.token) return { outcome: "unknown_key", id: null };

    const code = extractMpesaCode(body);
    const existing = this.rows.find(
      (row) => (code && row.code === code) || row.body === body,
    );
    if (existing) return { outcome: "duplicate", id: existing.id };

    const id = randomUUID();
    this.rows.push({ id, userId: this.userId, body, code });
    return { outcome: "created", id };
  }
}

const store = new MemoryInboxStore();
const app = express();
app.use(express.json());
app.use("/api/v1/sms-inbox", createSmsInboxRouter(store, {} as unknown as AuthService));
app.use(errorHandler);

let server: ReturnType<typeof app.listen>;
let baseUrl = "";

before(async () => {
  await new Promise<void>((resolve) => {
    server = app.listen(0, "127.0.0.1", () => resolve());
  });
  const address = server.address() as AddressInfo;
  baseUrl = `http://127.0.0.1:${address.port}/api/v1/sms-inbox/webhook`;
});

after(async () => {
  await new Promise<void>((resolve, reject) => {
    server.close((error) => (error ? reject(error) : resolve()));
  });
});

const post = (message: string, key: string | null = store.token) =>
  fetch(baseUrl, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(key ? { "x-ledger-key": key } : {}),
    },
    body: JSON.stringify({ message, sender: "MPESA" }),
  });

test("the first delivery of a transaction is created", async () => {
  const response = await post("SKQ1ABC2DE Confirmed. Ksh1,000.00 sent to NAIVAS on 1/12/26 at 9:15 AM.");

  assert.equal(response.status, 201);
  const body = (await response.json()) as { id: string };
  assert.ok(body.id);
  assert.equal(store.rows.length, 1);
});

test("the same transaction sent again succeeds without a second row", async () => {
  const response = await post("SKQ1ABC2DE Confirmed. Ksh1,000.00 sent to NAIVAS on 1/12/26 at 9:15 AM.");

  assert.equal(response.status, 200);
  const body = (await response.json()) as { duplicate: boolean; id: string };
  assert.equal(body.duplicate, true);
  assert.equal(store.rows.length, 1, "a repeat must not create a row");
  assert.equal(body.id, store.rows[0]?.id);
});

test("a different code with identical wording is a different transaction", async () => {
  const response = await post("TJ9XK2LM4P Confirmed. Ksh1,000.00 sent to NAIVAS on 1/12/26 at 9:15 AM.");

  assert.equal(response.status, 201);
  assert.equal(store.rows.length, 2);
});

test("an unknown ledger key is rejected instead of silently dropped", async () => {
  const response = await post("QAB1X2Y3Z4 Confirmed. Ksh5.00 paid to KIOSK.", "not-a-real-key");

  assert.equal(response.status, 401);
  assert.equal(store.rows.length, 2);
});

test("an empty message is rejected", async () => {
  const response = await fetch(baseUrl, {
    method: "POST",
    headers: { "content-type": "application/json", "x-ledger-key": store.token },
    body: JSON.stringify({ message: "   " }),
  });

  assert.equal(response.status, 400);
});
