import { db } from "../../db/client.js";
import { createDrizzleSmsInboxStore } from "./drizzleStore.js";

/**
 * Result of an inbox hand-off. A repeat of an M-Pesa transaction is reported as
 * "duplicate" rather than as an error, so the phone can stop retrying it.
 */
export interface ReceiveResult {
  outcome: "created" | "duplicate" | "unknown_key";
  id: string | null;
}

export interface SmsInboxStore {
  listPending(userId: string): Promise<import("./schemas.js").SmsInboxItem[]>;
  dismiss(userId: string, id: string): Promise<boolean>;
  approve(userId: string, id: string): Promise<boolean>;
  getKey(userId: string): Promise<string | null>;
  createKey(userId: string): Promise<string>;
  receiveByKey(token: string, body: string, sender: string | null): Promise<ReceiveResult>;
}

export function createSmsInboxService(): SmsInboxStore | null {
  return db ? createDrizzleSmsInboxStore(db) : null;
}
