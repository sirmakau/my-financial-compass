import { db } from "../../db/client.js";
import { createDrizzleSmsInboxStore } from "./drizzleStore.js";

export interface SmsInboxStore {
  listPending(userId: string): Promise<import("./schemas.js").SmsInboxItem[]>;
  dismiss(userId: string, id: string): Promise<boolean>;
  approve(userId: string, id: string): Promise<boolean>;
  getKey(userId: string): Promise<string | null>;
  createKey(userId: string): Promise<string>;
  receiveByKey(token: string, body: string, sender: string | null): Promise<string | null>;
}

export function createSmsInboxService(): SmsInboxStore | null {
  return db ? createDrizzleSmsInboxStore(db) : null;
}
