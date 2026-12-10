-- Email verification for signup/login.
-- Codes are stored as SHA-256 hashes; the plain code only ever exists in the email.
ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "email_verified_at" timestamp with time zone;
ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "verification_code_hash" text;
ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "verification_expires_at" timestamp with time zone;
ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "verification_sent_at" timestamp with time zone;
ALTER TABLE "users" ADD COLUMN IF NOT EXISTS "verification_attempts" integer DEFAULT 0 NOT NULL;

-- Accounts created before verification existed are treated as already confirmed.
UPDATE "users" SET "email_verified_at" = "created_at" WHERE "email_verified_at" IS NULL;
