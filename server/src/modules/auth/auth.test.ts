import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import type { AddressInfo } from "node:net";
import { after, before, test } from "node:test";
import express from "express";
import { errorHandler } from "../../middleware/errorHandler.js";
import { createAuthRouter } from "./routes.js";
import { AuthService } from "./service.js";
import type {
  AuthStore,
  CreateSessionInput,
  DeviceInput,
  SessionRecord,
  UserRecord,
} from "./store.js";

class MemoryAuthStore implements AuthStore {
  users: UserRecord[] = [];
  sessions: SessionRecord[] = [];
  devices: Array<DeviceInput & { lastSeenAt: Date }> = [];

  async findUserByEmail(email: string) {
    return this.users.find((user) => user.email === email) ?? null;
  }

  async findUserById(id: string) {
    return this.users.find((user) => user.id === id) ?? null;
  }

  async createUser(input: { email: string; passwordHash: string }) {
    if (this.users.some((user) => user.email === input.email)) {
      throw Object.assign(new Error("duplicate email"), { code: "23505" });
    }
    const user: UserRecord = {
      id: randomUUID(),
      email: input.email,
      passwordHash: input.passwordHash,
      emailVerifiedAt: null,
      verificationCodeHash: null,
      verificationExpiresAt: null,
      verificationSentAt: null,
      verificationAttempts: 0,
      createdAt: new Date(),
    };
    this.users.push(user);
    return user;
  }

  async setVerificationCode(userId: string, input: { codeHash: string; expiresAt: Date; sentAt: Date }) {
    const user = this.users.find((candidate) => candidate.id === userId);
    if (!user) return;
    user.verificationCodeHash = input.codeHash;
    user.verificationExpiresAt = input.expiresAt;
    user.verificationSentAt = input.sentAt;
    user.verificationAttempts = 0;
  }

  async markVerificationFailed(userId: string, attempts: number) {
    const user = this.users.find((candidate) => candidate.id === userId);
    if (user) user.verificationAttempts = attempts;
  }

  async markEmailVerified(userId: string, at: Date) {
    const user = this.users.find((candidate) => candidate.id === userId);
    if (!user) return;
    user.emailVerifiedAt = at;
    user.verificationCodeHash = null;
    user.verificationExpiresAt = null;
    user.verificationAttempts = 0;
  }

  async createSession(input: CreateSessionInput) {
    const now = new Date();
    const session: SessionRecord = {
      id: randomUUID(),
      userId: input.userId,
      familyId: input.familyId,
      tokenHash: input.tokenHash,
      deviceId: input.deviceId ?? null,
      userAgent: input.userAgent ?? null,
      ip: input.ip ?? null,
      createdAt: now,
      lastUsedAt: now,
      expiresAt: input.expiresAt,
      revokedAt: null,
    };
    this.sessions.push(session);
    return session;
  }

  async findSessionByTokenHash(tokenHash: string) {
    return this.sessions.find((session) => session.tokenHash === tokenHash) ?? null;
  }

  async touchSession(sessionId: string, at: Date) {
    const session = this.sessions.find((candidate) => candidate.id === sessionId);
    if (session) {
      session.lastUsedAt = at;
    }
  }

  async revokeSession(sessionId: string, at: Date) {
    const session = this.sessions.find((candidate) => candidate.id === sessionId);
    if (session) {
      session.revokedAt = session.revokedAt ?? at;
    }
  }

  async revokeFamily(familyId: string, at: Date) {
    for (const session of this.sessions) {
      if (session.familyId === familyId) {
        session.revokedAt = session.revokedAt ?? at;
      }
    }
  }

  async upsertDevice(input: DeviceInput) {
    const existing = this.devices.find(
      (device) => device.userId === input.userId && device.deviceId === input.deviceId,
    );
    if (existing) {
      existing.platform = input.platform ?? existing.platform;
      existing.label = input.label ?? existing.label;
      existing.lastSeenAt = new Date();
      return;
    }
    this.devices.push({ ...input, lastSeenAt: new Date() });
  }
}

const store = new MemoryAuthStore();
const service = new AuthService(store, {
  accessSecret: "test-access-secret-0123456789abcdef",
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
app.use("/api/v1/auth", createAuthRouter(service, { rateLimitMax: 1000 }));
app.use(errorHandler);

let server: ReturnType<typeof app.listen>;
let baseUrl = "";

before(async () => {
  await new Promise<void>((resolve) => {
    server = app.listen(0, "127.0.0.1", () => resolve());
  });
  const address = server.address() as AddressInfo;
  baseUrl = `http://127.0.0.1:${address.port}/api/v1/auth`;
});

after(async () => {
  await new Promise<void>((resolve, reject) => {
    server.close((error) => (error ? reject(error) : resolve()));
  });
});

const post = (path: string, body: unknown, token?: string) =>
  fetch(`${baseUrl}${path}`, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token ? { authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify(body),
  });

const email = () => `user-${randomUUID()}@example.com`;

test("register returns tokens and /me resolves the account", async () => {
  const address = email();
  const response = await post("/register", {
    email: address,
    password: "correct horse battery",
    device: { id: "pixel-8", platform: "android", label: "Pixel 8" },
  });

  assert.equal(response.status, 201);
  const body = (await response.json()) as {
    user: { id: string; email: string };
    accessToken: string;
    refreshToken: string;
    expiresIn: number;
  };
  assert.equal(body.user.email, address);
  assert.equal(body.expiresIn, 900);
  assert.ok(body.accessToken.split(".").length === 3);

  const me = await fetch(`${baseUrl}/me`, {
    headers: { authorization: `Bearer ${body.accessToken}` },
  });
  assert.equal(me.status, 200);
  const meBody = (await me.json()) as { user: { email: string } };
  assert.equal(meBody.user.email, address);

  assert.equal(store.devices.length, 1);
  assert.equal(store.devices[0].deviceId, "pixel-8");
});

test("register rejects a duplicate email", async () => {
  const address = email();
  const first = await post("/register", { email: address, password: "password123" });
  assert.equal(first.status, 201);

  const second = await post("/register", { email: address.toUpperCase(), password: "password123" });
  assert.equal(second.status, 409);
});

test("login rejects a wrong password without revealing the account", async () => {
  const address = email();
  await post("/register", { email: address, password: "password123" });

  const response = await post("/login", { email: address, password: "wrong-password" });
  assert.equal(response.status, 401);
  const body = (await response.json()) as { error: { message: string } };
  assert.equal(body.error.message, "Invalid email or password");
});

test("refresh rotates the token and replay revokes the whole family", async () => {
  const address = email();
  const registered = (await (
    await post("/register", { email: address, password: "password123" })
  ).json()) as { refreshToken: string };

  const rotated = await post("/refresh", { refreshToken: registered.refreshToken });
  assert.equal(rotated.status, 200);
  const next = (await rotated.json()) as { refreshToken: string; accessToken: string };
  assert.notEqual(next.refreshToken, registered.refreshToken);

  // Replaying the retired token must fail and kill the rotated one too.
  const replay = await post("/refresh", { refreshToken: registered.refreshToken });
  assert.equal(replay.status, 401);

  const afterReplay = await post("/refresh", { refreshToken: next.refreshToken });
  assert.equal(afterReplay.status, 401);
});

test("logout invalidates the refresh token", async () => {
  const address = email();
  const registered = (await (
    await post("/register", { email: address, password: "password123" })
  ).json()) as { refreshToken: string };

  const logout = await post("/logout", { refreshToken: registered.refreshToken });
  assert.equal(logout.status, 204);

  const refreshed = await post("/refresh", { refreshToken: registered.refreshToken });
  assert.equal(refreshed.status, 401);
});

test("registration validates input", async () => {
  const response = await post("/register", { email: "not-an-email", password: "short" });
  assert.equal(response.status, 400);
  const body = (await response.json()) as { error: { details?: { issues?: unknown[] } } };
  assert.ok(Array.isArray(body.error.details?.issues));
  assert.equal(body.error.details?.issues?.length, 2);
});

test("/me requires a valid access token", async () => {
  const missing = await fetch(`${baseUrl}/me`);
  assert.equal(missing.status, 401);

  const invalid = await fetch(`${baseUrl}/me`, {
    headers: { authorization: "Bearer not-a-token" },
  });
  assert.equal(invalid.status, 401);
});
