export interface UserRecord {
  id: string;
  email: string;
  passwordHash: string;
  emailVerifiedAt: Date | null;
  verificationCodeHash: string | null;
  verificationExpiresAt: Date | null;
  verificationSentAt: Date | null;
  verificationAttempts: number;
  createdAt: Date;
}

export interface SessionRecord {
  id: string;
  userId: string;
  familyId: string;
  tokenHash: string;
  deviceId: string | null;
  userAgent: string | null;
  ip: string | null;
  createdAt: Date;
  lastUsedAt: Date;
  expiresAt: Date;
  revokedAt: Date | null;
}

export interface CreateSessionInput {
  userId: string;
  familyId: string;
  tokenHash: string;
  expiresAt: Date;
  deviceId?: string | null;
  userAgent?: string | null;
  ip?: string | null;
}

export interface DeviceInput {
  userId: string;
  deviceId: string;
  platform?: string | null;
  label?: string | null;
}

export interface AuthStore {
  findUserByEmail(email: string): Promise<UserRecord | null>;
  findUserById(id: string): Promise<UserRecord | null>;
  createUser(input: { email: string; passwordHash: string }): Promise<UserRecord>;
  setVerificationCode(
    userId: string,
    input: { codeHash: string; expiresAt: Date; sentAt: Date },
  ): Promise<void>;
  markVerificationFailed(userId: string, attempts: number): Promise<void>;
  markEmailVerified(userId: string, at: Date): Promise<void>;
  createSession(input: CreateSessionInput): Promise<SessionRecord>;
  findSessionByTokenHash(tokenHash: string): Promise<SessionRecord | null>;
  touchSession(sessionId: string, at: Date): Promise<void>;
  revokeSession(sessionId: string, at: Date): Promise<void>;
  revokeFamily(familyId: string, at: Date): Promise<void>;
  upsertDevice(input: DeviceInput): Promise<void>;
}
