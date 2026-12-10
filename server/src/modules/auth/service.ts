import { createHash, randomInt, randomUUID, timingSafeEqual } from "node:crypto";
import { env } from "../../config/env.js";
import { db } from "../../db/client.js";
import { HttpError } from "../../middleware/errorHandler.js";
import { createDrizzleAuthStore } from "./drizzleStore.js";
import { hashPassword, verifyPassword } from "./password.js";
import { isEmailDeliveryConfigured, sendVerificationEmail } from "./mailer.js";
import type { AuthStore, UserRecord } from "./store.js";
import {
  createRefreshToken,
  hashRefreshToken,
  signAccessToken,
  verifyAccessToken,
} from "./tokens.js";

export interface DeviceContext {
  id: string;
  platform?: string;
  label?: string;
}

export interface RequestContext {
  userAgent?: string | null;
  ip?: string | null;
  device?: DeviceContext;
}

export interface AuthResult {
  user: { id: string; email: string };
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
  refreshExpiresAt: string;
}

export interface AuthConfig {
  accessSecret: string;
  refreshSecret: string;
  accessTtlSeconds: number;
  refreshTtlDays: number;
  requireEmailVerification: boolean;
  codeTtlMinutes: number;
  codeMaxAttempts: number;
  codeResendSeconds: number;
}

export interface VerificationRequiredResult {
  verificationRequired: true;
  email: string;
  expiresInMinutes: number;
}

export type RegisterResult = AuthResult | VerificationRequiredResult;

// Used so a missing account still pays the scrypt cost, keeping login timing uniform.
const DUMMY_HASH = `scrypt$16384$8$1$${Buffer.alloc(16).toString("base64url")}$${Buffer.alloc(64).toString("base64url")}`;

const normalizeEmail = (email: string): string => email.trim().toLowerCase();

const isUniqueViolation = (error: unknown): boolean =>
  typeof error === "object" &&
  error !== null &&
  (error as { code?: unknown }).code === "23505";

export class AuthService {
  constructor(
    private readonly store: AuthStore,
    private readonly config: AuthConfig,
  ) {}

  async register(email: string, password: string, context: RequestContext): Promise<RegisterResult> {
    const normalized = normalizeEmail(email);
    const existing = await this.store.findUserByEmail(normalized);
    if (existing) {
      throw new HttpError(409, "An account with this email already exists");
    }

    const passwordHash = await hashPassword(password);

    let user: UserRecord;
    try {
      user = await this.store.createUser({ email: normalized, passwordHash });
    } catch (error) {
      if (isUniqueViolation(error)) {
        throw new HttpError(409, "An account with this email already exists");
      }
      throw error;
    }

    if (!this.config.requireEmailVerification) {
      await this.store.markEmailVerified(user.id, new Date());
      return this.issueSession(user, context, randomUUID());
    }

    await this.sendVerificationCode(user);
    return {
      verificationRequired: true,
      email: user.email,
      expiresInMinutes: this.config.codeTtlMinutes,
    };
  }

  /** Confirms the emailed one-time code and, on success, signs the user in. */
  async verifyEmail(email: string, code: string, context: RequestContext): Promise<AuthResult> {
    const user = await this.store.findUserByEmail(normalizeEmail(email));
    if (!user) {
      throw new HttpError(400, "Invalid or expired verification code");
    }

    if (user.emailVerifiedAt) {
      return this.issueSession(user, context, randomUUID());
    }

    const expiresAt = user.verificationExpiresAt;
    if (!user.verificationCodeHash || !expiresAt || expiresAt.getTime() <= Date.now()) {
      throw new HttpError(400, "Invalid or expired verification code");
    }

    if (user.verificationAttempts >= this.config.codeMaxAttempts) {
      throw new HttpError(429, "Too many incorrect codes. Request a new one.");
    }

    const expected = Buffer.from(user.verificationCodeHash, "hex");
    const provided = Buffer.from(this.hashCode(user.id, code), "hex");
    const matches = expected.length === provided.length && timingSafeEqual(expected, provided);

    if (!matches) {
      await this.store.markVerificationFailed(user.id, user.verificationAttempts + 1);
      throw new HttpError(400, "Invalid or expired verification code");
    }

    await this.store.markEmailVerified(user.id, new Date());
    return this.issueSession(user, context, randomUUID());
  }

  /** Reissues a code, with a cooldown so the endpoint cannot be used to spam an inbox. */
  async resendVerification(email: string): Promise<void> {
    const user = await this.store.findUserByEmail(normalizeEmail(email));
    if (!user || user.emailVerifiedAt) {
      return;
    }

    const lastSent = user.verificationSentAt?.getTime() ?? 0;
    const waitMs = this.config.codeResendSeconds * 1000;
    if (Date.now() - lastSent < waitMs) {
      throw new HttpError(429, "Please wait before requesting another code");
    }

    await this.sendVerificationCode(user);
  }

  async login(email: string, password: string, context: RequestContext): Promise<AuthResult> {
    const user = await this.store.findUserByEmail(normalizeEmail(email));
    const valid = await verifyPassword(password, user?.passwordHash ?? DUMMY_HASH);

    if (!user || !valid) {
      throw new HttpError(401, "Invalid email or password");
    }

    if (this.config.requireEmailVerification && !user.emailVerifiedAt) {
      throw new HttpError(403, "Email not verified", { code: "EMAIL_NOT_VERIFIED" });
    }

    return this.issueSession(user, context, randomUUID());
  }

  async refresh(refreshToken: string, context: RequestContext): Promise<AuthResult> {
    const hash = hashRefreshToken(refreshToken, this.config.refreshSecret);
    const session = await this.store.findSessionByTokenHash(hash);
    const now = new Date();

    if (!session) {
      throw new HttpError(401, "Invalid refresh token");
    }

    if (session.revokedAt) {
      // A replayed token means the chain leaked; retire every token in the family.
      await this.store.revokeFamily(session.familyId, now);
      throw new HttpError(401, "Refresh token already used");
    }

    if (session.expiresAt.getTime() <= now.getTime()) {
      await this.store.revokeSession(session.id, now);
      throw new HttpError(401, "Refresh token expired");
    }

    const user = await this.store.findUserById(session.userId);
    if (!user) {
      throw new HttpError(401, "Invalid refresh token");
    }

    await this.store.revokeSession(session.id, now);
    return this.issueSession(user, context, session.familyId);
  }

  async logout(refreshToken: string): Promise<void> {
    const hash = hashRefreshToken(refreshToken, this.config.refreshSecret);
    const session = await this.store.findSessionByTokenHash(hash);
    if (session && !session.revokedAt) {
      await this.store.revokeSession(session.id, new Date());
    }
  }

  async getUser(userId: string): Promise<{ id: string; email: string; createdAt: Date }> {
    const user = await this.store.findUserById(userId);
    if (!user) {
      throw new HttpError(401, "Account no longer exists");
    }
    return { id: user.id, email: user.email, createdAt: user.createdAt };
  }

  verifyAccessToken(token: string): { userId: string; sessionId: string } | null {
    const claims = verifyAccessToken(token, this.config.accessSecret);
    return claims ? { userId: claims.sub, sessionId: claims.sid } : null;
  }

  private hashCode(userId: string, code: string): string {
    return createHash("sha256")
      .update(`${userId}:${code}:${this.config.accessSecret}`)
      .digest("hex");
  }

  private async sendVerificationCode(user: UserRecord): Promise<void> {
    if (!isEmailDeliveryConfigured) {
      throw new HttpError(503, "Email verification is not configured on this server");
    }

    const code = randomInt(0, 1_000_000).toString().padStart(6, "0");
    const now = new Date();
    const expiresAt = new Date(now.getTime() + this.config.codeTtlMinutes * 60_000);

    await this.store.setVerificationCode(user.id, {
      codeHash: this.hashCode(user.id, code),
      expiresAt,
      sentAt: now,
    });

    await sendVerificationEmail({
      to: user.email,
      code,
      expiresInMinutes: this.config.codeTtlMinutes,
    });
  }

  private async issueSession(
    user: UserRecord,
    context: RequestContext,
    familyId: string,
  ): Promise<AuthResult> {
    const now = new Date();
    const { token: refreshToken, hash } = createRefreshToken(this.config.refreshSecret);
    const expiresAt = new Date(now.getTime() + this.config.refreshTtlDays * 86_400_000);

    const session = await this.store.createSession({
      userId: user.id,
      familyId,
      tokenHash: hash,
      expiresAt,
      deviceId: context.device?.id ?? null,
      userAgent: context.userAgent ?? null,
      ip: context.ip ?? null,
    });

    if (context.device) {
      await this.store.upsertDevice({
        userId: user.id,
        deviceId: context.device.id,
        platform: context.device.platform ?? null,
        label: context.device.label ?? null,
      });
    }

    const accessToken = signAccessToken(
      {
        userId: user.id,
        sessionId: session.id,
        ttlSeconds: this.config.accessTtlSeconds,
        now,
      },
      this.config.accessSecret,
    );

    return {
      user: { id: user.id, email: user.email },
      accessToken,
      refreshToken,
      expiresIn: this.config.accessTtlSeconds,
      refreshExpiresAt: expiresAt.toISOString(),
    };
  }
}

/**
 * Auth stays disabled (endpoints answer 503) until a database and both secrets are
 * configured, matching the rest of the server's "no env, no pretending" behaviour.
 */
export function createAuthService(): AuthService | null {
  if (!db || !env.JWT_ACCESS_SECRET || !env.JWT_REFRESH_SECRET) {
    return null;
  }

  return new AuthService(createDrizzleAuthStore(db), {
    accessSecret: env.JWT_ACCESS_SECRET,
    refreshSecret: env.JWT_REFRESH_SECRET,
    accessTtlSeconds: env.AUTH_ACCESS_TTL_SECONDS,
    refreshTtlDays: env.AUTH_REFRESH_TTL_DAYS,
    // Enforce verification automatically once mail delivery is configured.
    requireEmailVerification:
      env.AUTH_REQUIRE_EMAIL_VERIFICATION ?? isEmailDeliveryConfigured,
    codeTtlMinutes: env.AUTH_CODE_TTL_MINUTES,
    codeMaxAttempts: env.AUTH_CODE_MAX_ATTEMPTS,
    codeResendSeconds: env.AUTH_CODE_RESEND_SECONDS,
  });
}
