import { and, desc, eq } from "drizzle-orm";
import { randomBytes } from "node:crypto";
import type { NeonHttpDatabase } from "drizzle-orm/neon-http";
import { smsInbox, smsWebhookKeys } from "../../db/schema.js";
import { extractMpesaCode } from "../mpesa/code.js";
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
      if (!key) return { outcome: "unknown_key", id: null };

      const mpesaCode = extractMpesaCode(body);

      // Two unique constraints can reject this insert: (user_id, mpesa_code) for
      // the same M-Pesa transaction, and the older (user_id, md5(body)) index for
      // an identical message. Either way the row is already stored, so an empty
      // RETURNING means "duplicate", not "failure".
      const [row] = await db
        .insert(smsInbox)
        .values({ userId: key.userId, body, sender, mpesaCode })
        .onConflictDoNothing()
        .returning({ id: smsInbox.id });

      if (row) return { outcome: "created", id: row.id };

      if (mpesaCode) {
        const [existing] = await db
          .select({ id: smsInbox.id })
          .from(smsInbox)
          .where(and(eq(smsInbox.userId, key.userId), eq(smsInbox.mpesaCode, mpesaCode)))
          .limit(1);
        return { outcome: "duplicate", id: existing?.id ?? null };
      }

      return { outcome: "duplicate", id: null };
    },
  };
}
