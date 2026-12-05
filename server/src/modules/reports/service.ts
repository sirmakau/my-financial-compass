import { db } from "../../db/client.js";
import { createDrizzleReportsStore } from "./drizzleStore.js";
import type { ReportsSummary } from "./schemas.js";

export interface ReportsStore {
  loadReports(userId: string): Promise<ReportsSummary>;
}

export function createReportsService(): ReportsStore | null {
  return db ? createDrizzleReportsStore(db) : null;
}
