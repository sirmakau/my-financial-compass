import { createHmac, randomBytes, timingSafeEqual } from "node:crypto";

export const ACCESS_TOKEN_ISSUER = "my-financial-compass";

export interface AccessClaims {
  sub: string;
  sid: string;
  iat: number;
  exp: number;
  iss: string;
}

interface AccessTokenInput {
  userId: string;
  sessionId: string;
  ttlSeconds: number;
  now?: Date;
}

const base64url = (value: Buffer | string): string => Buffer.from(value).toString("base64url");

const signature = (payload: string, secret: string): Buffer =>
  createHmac("sha256", secret).update(payload).digest();

/** Compact HS256 JWT for access tokens; no external dependency. */
export function signAccessToken(input: AccessTokenInput, secret: string): string {
  const issuedAt = Math.floor((input.now ?? new Date()).getTime() / 1000);
  const header = base64url(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const claims: AccessClaims = {
    sub: input.userId,
    sid: input.sessionId,
    iat: issuedAt,
    exp: issuedAt + input.ttlSeconds,
    iss: ACCESS_TOKEN_ISSUER,
  };
  const body = base64url(JSON.stringify(claims));
  const payload = `${header}.${body}`;
  return `${payload}.${signature(payload, secret).toString("base64url")}`;
}

export function verifyAccessToken(token: string, secret: string, now = new Date()): AccessClaims | null {
  const segments = token.split(".");
  if (segments.length !== 3) {
    return null;
  }

  let header: unknown;
  let claims: AccessClaims;
  try {
    header = JSON.parse(Buffer.from(segments[0], "base64url").toString("utf8"));
    claims = JSON.parse(Buffer.from(segments[1], "base64url").toString("utf8")) as AccessClaims;
  } catch {
    return null;
  }

  if (
    typeof header !== "object" ||
    header === null ||
    (header as { alg?: unknown }).alg !== "HS256"
  ) {
    return null;
  }

  const provided = Buffer.from(segments[2], "base64url");
  const expected = signature(`${segments[0]}.${segments[1]}`, secret);
  if (provided.length !== expected.length || !timingSafeEqual(provided, expected)) {
    return null;
  }

  if (
    claims.iss !== ACCESS_TOKEN_ISSUER ||
    typeof claims.sub !== "string" ||
    typeof claims.sid !== "string" ||
    typeof claims.exp !== "number"
  ) {
    return null;
  }

  if (claims.exp <= Math.floor(now.getTime() / 1000)) {
    return null;
  }

  return claims;
}

/**
 * Refresh tokens are opaque secrets; only a keyed hash is persisted, so a database
 * leak alone cannot be replayed against the API.
 */
export function createRefreshToken(secret: string): { token: string; hash: string } {
  const token = randomBytes(32).toString("base64url");
  return { token, hash: hashRefreshToken(token, secret) };
}

export function hashRefreshToken(token: string, secret: string): string {
  return createHmac("sha256", secret).update(token).digest("hex");
}
