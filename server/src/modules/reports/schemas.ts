// Reports are derived from accounts and transactions; no request body is required.
export interface ReceivableAgingRow {
  id: string;
  name: string;
  subtype: string | null;
  balance: number;
  daysOutstanding: number;
}

export interface ReportsSummary {
  buckets: { "0-30": number; "31-60": number; "61-90": number; "90+": number };
  receivables: ReceivableAgingRow[];
  insights: string[];
}
