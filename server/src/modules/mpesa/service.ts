export interface ParsedMpesaTransaction {
  mpesaRef: string | null;
  type: string;
  subtype: "expense" | "income" | "transfer";
  amount: number;
  counterparty: string | null;
  occurredAt: string;
  description: string;
  suggestedCategory: string;
  rawMessage: string;
  confidence: number;
  target: "mpesa";
  sourceAccountHint: string;
}

export function parseMpesaMessages(messages: string, categories: string[]): {
  transactions: ParsedMpesaTransaction[];
  warnings: string[];
  errors: string[];
} {
  const transactions: ParsedMpesaTransaction[] = [];
  const warnings: string[] = [];
  const errors: string[] = [];

  const blocks = messages
    .split(/\n\s*\n/)
    .map((block) => block.trim())
    .filter(Boolean);

  for (const block of blocks) {
    const refMatch = block.match(/^\s*([A-Z0-9]{8,12})\b/);
    const amountMatch = block.match(/Ksh\s?([\d,]+\.\d{2})/i);
    if (!amountMatch) {
      errors.push(`No amount found in: ${block.slice(0, 60)}...`);
      continue;
    }
    const amount = Number(amountMatch[1].replace(/,/g, ""));
    if (!Number.isFinite(amount) || amount <= 0) {
      errors.push(`Invalid amount in: ${block.slice(0, 60)}...`);
      continue;
    }

    const received = /received/i.test(block);
    const sent = /sent|paid|withdraw|bought|transfer/i.test(block);
    const subtype: "expense" | "income" | "transfer" = received
      ? "income"
      : sent
        ? "expense"
        : "expense";
    const signedAmount = subtype === "income" ? amount : -amount;

    let counterparty: string | null = null;
    const sentTo = block.match(/sent to (.+?)(?:\s+\d{9,10})?\s+on/i);
    const receivedFrom = block.match(/from (.+?)(?:\s+\d{9,10})?\s+on/i);
    const paidTo = block.match(/paid to (.+?)(?:\s+\d{9,10})?\s+on/i);
    if (sentTo) counterparty = sentTo[1].trim();
    else if (receivedFrom) counterparty = receivedFrom[1].trim();
    else if (paidTo) counterparty = paidTo[1].trim();

    let occurredAt = new Date().toISOString();
    const dateMatch = block.match(/on (\d{1,2})\/(\d{1,2})\/(\d{2,4}) at (\d{1,2}):(\d{2})\s*(AM|PM)/i);
    if (dateMatch) {
      const [, dd, mm, yy, hh, min, ampm] = dateMatch;
      const year = yy.length === 2 ? `20${yy}` : yy;
      let hour = Number(hh);
      if (ampm.toUpperCase() === "PM" && hour < 12) hour += 12;
      if (ampm.toUpperCase() === "AM" && hour === 12) hour = 0;
      const iso = `${year}-${mm.padStart(2, "0")}-${dd.padStart(2, "0")}T${String(hour).padStart(2, "0")}:${min}:00.000Z`;
      const parsed = new Date(iso);
      if (!Number.isNaN(parsed.getTime())) occurredAt = parsed.toISOString();
    } else {
      warnings.push(`No date found; used current time for: ${block.slice(0, 60)}...`);
    }

    const suggestedCategory =
      categories.find((c) => /misc/i.test(c)) ||
      categories.find((c) => /other/i.test(c)) ||
      (categories.length ? categories[0] : "Miscellaneous");

    transactions.push({
      mpesaRef: refMatch ? refMatch[1] : null,
      type: "parsed",
      subtype,
      amount: signedAmount,
      counterparty,
      occurredAt,
      description: block.split("\n")[0].slice(0, 200),
      suggestedCategory,
      rawMessage: block,
      confidence: 0.8,
      target: "mpesa",
      sourceAccountHint: "mpesa",
    });
  }

  return { transactions, warnings, errors };
}
