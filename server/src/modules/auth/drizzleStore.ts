import { and, eq, isNull } from "drizzle-orm";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { devices, sessions, users } from "../../db/schema.js";
import type {
  AuthStore,
  CreateSessionInput,
  DeviceInput,
  SessionRecord,
  UserRecord,
} from "./store.js";

const toUser = (row: typeof users.$inferSelect): UserRecord => ({
  id: row.id,
  email: row.email,
  passwordHash: row.passwordHash,
  emailVerifiedAt: row.emailVerifiedAt,
  verificationCodeHash: row.verificationCodeHash,
  verificationExpiresAt: row.verificationExpiresAt,
  verificationSentAt: row.verificationSentAt,
  verificationAttempts: row.verificationAttempts,
  createdAt: row.createdAt,
});

const toSession = (row: typeof sessions.$inferSelect): SessionRecord => ({
  id: row.id,
  userId: row.userId,
  familyId: row.familyId,
  tokenHash: row.tokenHash,
  deviceId: row.deviceId,
  userAgent: row.userAgent,
  ip: row.ip,
  createdAt: row.createdAt,
  lastUsedAt: row.lastUsedAt,
  expiresAt: row.expiresAt,
  revokedAt: row.revokedAt,
});

export function createDrizzleAuthStore(db: NeonHttpDatabase): AuthStore {
  return {
    async findUserByEmail(email) {
      const [row] = await db.select().from(users).where(eq(users.email, email)).limit(1);
      return row ? toUser(row) : null;
    },

    async findUserById(id) {
      const [row] = await db.select().from(users).where(eq(users.id, id)).limit(1);
      return row ? toUser(row) : null;
    },

    async createUser({ email, passwordHash }) {
      const [row] = await db.insert(users).values({ email, passwordHash }).returning();
      return toUser(row);
    },

    async setVerificationCode(userId, { codeHash, expiresAt, sentAt }) {
      await db
        .update(users)
        .set({
          verificationCodeHash: codeHash,
          verificationExpiresAt: expiresAt,
          verificationSentAt: sentAt,
          verificationAttempts: 0,
          updatedAt: sentAt,
        })
        .where(eq(users.id, userId));
    },

    async markVerificationFailed(userId, attempts) {
      await db.update(users).set({ verificationAttempts: attempts }).where(eq(users.id, userId));
    },

    async markEmailVerified(userId, at) {
      await db
        .update(users)
        .set({
          emailVerifiedAt: at,
          verificationCodeHash: null,
          verificationExpiresAt: null,
          verificationAttempts: 0,
          updatedAt: at,
        })
        .where(eq(users.id, userId));
    },

    async createSession(input: CreateSessionInput) {
      const [row] = await db
        .insert(sessions)
        .values({
          userId: input.userId,
          familyId: input.familyId,
          tokenHash: input.tokenHash,
          expiresAt: input.expiresAt,
          deviceId: input.deviceId ?? null,
          userAgent: input.userAgent ?? null,
          ip: input.ip ?? null,
        })
        .returning();
      return toSession(row);
    },

    async findSessionByTokenHash(tokenHash) {
      const [row] = await db
        .select()
        .from(sessions)
        .where(eq(sessions.tokenHash, tokenHash))
        .limit(1);
      return row ? toSession(row) : null;
    },

    async touchSession(sessionId, at) {
      await db.update(sessions).set({ lastUsedAt: at }).where(eq(sessions.id, sessionId));
    },

    async revokeSession(sessionId, at) {
      await db
        .update(sessions)
        .set({ revokedAt: at })
        .where(and(eq(sessions.id, sessionId), isNull(sessions.revokedAt)));
    },

    async revokeFamily(familyId, at) {
      await db
        .update(sessions)
        .set({ revokedAt: at })
        .where(and(eq(sessions.familyId, familyId), isNull(sessions.revokedAt)));
    },

    async upsertDevice(input: DeviceInput) {
      await db
        .insert(devices)
        .values({
          userId: input.userId,
          deviceId: input.deviceId,
          platform: input.platform ?? null,
          label: input.label ?? null,
        })
        .onConflictDoUpdate({
          target: [devices.userId, devices.deviceId],
          set: {
            platform: input.platform ?? null,
            label: input.label ?? null,
            lastSeenAt: new Date(),
          },
        });
    },
  };
}
