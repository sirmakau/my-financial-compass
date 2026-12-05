export interface SmsInboxItem {
  id: string;
  body: string;
  sender: string | null;
  status: string;
  receivedAt: string;
}

export interface SmsWebhookKey {
  token: string;
  createdAt: string;
}
