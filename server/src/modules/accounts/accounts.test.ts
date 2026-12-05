import assert from "node:assert/strict";
import { test } from "node:test";
import { createAccountSchema } from "./schemas.js";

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
