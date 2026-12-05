import { and, desc, eq } from "drizzle-orm";
import { randomBytes } from "node:crypto";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { smsInbox, smsWebhookKeys } from "../../db/schema.js";
import type { SmsInboxStore } from "./service.js";

export function createDrizzleSmsInboxStore(db: NeonHttpDatabase): SmsInboxStore {
  return {
    async listPending(userId) {
      const rows = await db
        .select()
        .from(smsInbox)
        .where(and(eq(smsInbox.userId, userId), eq(smsInbox.status, "pending")))
        .orderBy(desc(smsInbox.receivedAt));
      return rows.map((row) => ({
        id: row.id,
        body: row.body,
        sender: row.sender,
        status: row.status,
        receivedAt: row.receivedAt.toISOString(),
      }));
    },

    async dismiss(userId, id) {
      const updated = await db
        .update(smsInbox)
        .set({ status: "dismissed", processedAt: new Date() })
        .where(and(eq(smsInbox.id, id), eq(smsInbox.userId, userId)))
        .returning({ id: smsInbox.id });
      return updated.length > 0;
    },

    async approve(userId, id) {
      const updated = await db
        .update(smsInbox)
        .set({ status: "approved", processedAt: new Date() })
        .where(and(eq(smsInbox.id, id), eq(smsInbox.userId, userId)))
        .returning({ id: smsInbox.id });
      return updated.length > 0;
    },

    async getKey(userId) {
      const [row] = await db
        .select({ token: smsWebhookKeys.token })
        .from(smsWebhookKeys)
        .where(eq(smsWebhookKeys.userId, userId))
        .limit(1);
      return row?.token ?? null;
    },

    async createKey(userId) {
      const token = randomBytes(24).toString("hex");
      await db
        .insert(smsWebhookKeys)
        .values({ userId, token })
        .onConflictDoUpdate({
          target: smsWebhookKeys.userId,
          set: { token, createdAt: new Date() },
        });
      return token;
    },

    async receiveByKey(token, body, sender) {
      const [key] = await db
        .select({ userId: smsWebhookKeys.userId })
        .from(smsWebhookKeys)
        .where(eq(smsWebhookKeys.token, token))
        .limit(1);
      if (!key) return null;

      try {
        const [row] = await db
          .insert(smsInbox)
          .values({ userId: key.userId, body, sender })
          .returning({ id: smsInbox.id });
        return row?.id ?? null;
      } catch {
        // Duplicate (user_id, md5(body)) — treat as already received.
        return null;
      }
    },
  };
}
