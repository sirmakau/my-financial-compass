import assert from "node:assert/strict";
import { test } from "node:test";
import { createAccountSchema } from "./schemas.js";
import { reconcileAccountBalances, type Account } from "./service.js";

const account = (overrides: Partial<Account>): Account => ({
  id: overrides.id ?? crypto.randomUUID(),
  name: "Account",
  type: "cash",
  subtype: null,
  balance: 0,
  creditLimit: null,
  interestRate: null,
  notes: null,
  lastInterestAccruedAt: null,
  createdAt: "2026-12-19T00:00:00.000Z",
  ...overrides,
});

test("account list mirrors a negative M-Pesa balance in Fuliza debt", () => {
  const mpesa = account({ name: "M-Pesa", type: "cash", balance: -308 });
  const fuliza = account({ name: "Fuliza", type: "debt", balance: 0, creditLimit: 1000 });

  const [reconciledMpesa, reconciledFuliza] = reconcileAccountBalances([mpesa, fuliza]);

  assert.equal(reconciledMpesa?.balance, -308);
  assert.equal(reconciledFuliza?.balance, -308);
  assert.equal(mpesa.balance, -308);
  assert.equal(fuliza.balance, 0);
});

test("account list keeps M-Pesa at or above zero when Fuliza owes nothing", () => {
  const mpesa = account({ name: "M-Pesa", type: "cash", balance: -250 });

  const [reconciled] = reconcileAccountBalances([mpesa]);

  assert.equal(reconciled?.balance, 0);
});

test("account creation defaults balance and clears empty optional text", () => {
  const parsed = createAccountSchema.parse({
    name: "  M-Pesa  ",
    type: "cash",
    notes: "  ",
  });

  assert.equal(parsed.name, "M-Pesa");
  assert.equal(parsed.balance, 0);
  assert.equal(parsed.notes, null);
  assert.equal(parsed.subtype, null);
});

test("account creation carries investment and debt fields", () => {
  const parsed = createAccountSchema.parse({
    name: "Ziidi MMF",
    type: "investment",
    balance: 2500.5,
    interestRate: 7.25,
  });

  assert.equal(parsed.type, "investment");
  assert.equal(parsed.balance, 2500.5);
  assert.equal(parsed.interestRate, 7.25);
});

test("account creation rejects unknown types and blank names", () => {
  assert.equal(createAccountSchema.safeParse({ name: "Loan", type: "loan" }).success, false);
  assert.equal(createAccountSchema.safeParse({ name: "   ", type: "cash" }).success, false);
});

test("account creation rejects out-of-range interest rates", () => {
  assert.equal(
    createAccountSchema.safeParse({ name: "MMF", type: "investment", interestRate: 101 }).success,
    false,
  );
});
