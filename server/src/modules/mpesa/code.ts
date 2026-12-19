/**
 * M-Pesa transaction codes (e.g. "SKQ1ABC2DE") are the identity of a single
 * M-Pesa movement. The Android client posts raw SMS text, so the code is
 * extracted here — one implementation, used for inbox dedupe — rather than
 * trusting a code supplied by the client.
 */

const LABELLED = /(?:TRANSACTION\s+CODE|MPESA\s+CODE|M-PESA\s+CODE|CODE)\s*[:#]?\s*([A-Z0-9]{8,12})\b/;
const LEADING = /^\s*([A-Z0-9]{8,12})\b/;
const STANDALONE = /\b([A-Z0-9]{10})\b/g;

/** A code is exactly ten alphanumerics mixing letters and digits. */
function looksLikeCode(token: string): boolean {
  if (token.length !== 10) return false;
  if (!/[A-Z]/.test(token)) return false;
  if (!/[0-9]/.test(token)) return false;
  // Amounts, dates and phone numbers are digits only; these are words.
  return !/^(KSH|KES|MPESA|FULIZA)$/.test(token);
}

export function extractMpesaCode(body: string): string | null {
  if (!body) return null;
  const text = body.toUpperCase();

  // Standard confirmation SMS: the code is the first token.
  const leading = text.match(LEADING);
  if (leading && looksLikeCode(leading[1])) return leading[1];

  const labelled = text.match(LABELLED);
  if (labelled && looksLikeCode(labelled[1])) return labelled[1];

  for (const match of text.matchAll(STANDALONE)) {
    if (looksLikeCode(match[1])) return match[1];
  }

  return null;
}
