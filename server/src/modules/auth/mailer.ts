import { env } from "../../config/env.js";

/**
 * Sends the signup verification code through Resend's HTTP API. No SDK: the
 * REST call is one POST, so the server keeps a single dependency surface.
 */

export interface VerificationEmail {
  to: string;
  code: string;
  expiresInMinutes: number;
}

export const isEmailDeliveryConfigured = Boolean(env.RESEND_API_KEY && env.RESEND_FROM_EMAIL);

const textBody = ({ code, expiresInMinutes }: VerificationEmail) =>
  [
    "Your Ledger verification code is:",
    "",
    `    ${code}`,
    "",
    `It expires in ${expiresInMinutes} minutes. If you did not create a Ledger account, ignore this email.`,
    "",
    "— Ledger, My Financial Compass",
  ].join("\n");

const htmlBody = ({ code, expiresInMinutes }: VerificationEmail) => `
  <div style="font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;line-height:1.6;color:#111">
    <p>Your Ledger verification code is:</p>
    <p style="font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:28px;letter-spacing:6px;font-weight:600;margin:16px 0">${code}</p>
    <p style="color:#555">It expires in ${expiresInMinutes} minutes. If you did not create a Ledger account, ignore this email.</p>
    <p style="color:#555">— Ledger, My Financial Compass</p>
  </div>
`;

export async function sendVerificationEmail(email: VerificationEmail): Promise<void> {
  if (!isEmailDeliveryConfigured) {
    throw new Error("Email delivery is not configured (RESEND_API_KEY / RESEND_FROM_EMAIL)");
  }

  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${env.RESEND_API_KEY}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      from: env.RESEND_FROM_EMAIL,
      to: [email.to],
      subject: `${email.code} is your Ledger verification code`,
      text: textBody(email),
      html: htmlBody(email),
    }),
  });

  if (!response.ok) {
    const detail = await response.text().catch(() => "");
    throw new Error(`Resend rejected the verification email (${response.status}): ${detail.slice(0, 300)}`);
  }
}
