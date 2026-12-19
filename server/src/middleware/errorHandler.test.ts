import assert from "node:assert/strict";
import { test } from "node:test";
import type { NextFunction, Request, Response } from "express";
import { HttpError, errorHandler } from "./errorHandler.js";

const run = (err: unknown) => {
  let status = 0;
  let body: unknown;
  const res = {
    status(code: number) {
      status = code;
      return this;
    },
    json(payload: unknown) {
      body = payload;
      return this;
    },
  } as unknown as Response;

  const originalError = console.error;
  console.error = () => {};
  try {
    errorHandler(err, {} as Request, res, (() => {}) as NextFunction);
  } finally {
    console.error = originalError;
  }

  return { status, body: body as { error: { message: string } } };
};

test("an unexpected failure is logged but not disclosed to the client", () => {
  // Shaped like the driver errors that leaked SQL text and bound parameters.
  const dbError = new Error(
    'Failed query: select "email" from "users" where "users"."email" = $1 limit $2\nparams: a@b.com,1',
  );

  const { status, body } = run(dbError);

  assert.equal(status, 500);
  assert.equal(body.error.message, "Internal server error");
  assert.equal(JSON.stringify(body).includes("users"), false);
});

test("deliberate errors keep their message and details", () => {
  const { status, body } = run(
    new HttpError(503, "Email verification is not configured on this server", { code: "EMAIL_OFF" }),
  );

  assert.equal(status, 503);
  assert.deepEqual(body.error, {
    message: "Email verification is not configured on this server",
    details: { code: "EMAIL_OFF" },
  });
});

test("non-Error values do not reach the response", () => {
  const { status, body } = run("SELECT * FROM users");

  assert.equal(status, 500);
  assert.equal(body.error.message, "Internal server error");
});
