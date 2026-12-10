-- Categories and account snapshots move from Supabase into the Neon schema so
-- the web app can drop its Supabase dependency.
CREATE TABLE IF NOT EXISTS "categories" (
  "id" uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  "user_id" uuid NOT NULL REFERENCES "users"("id") ON DELETE CASCADE,
  "name" text NOT NULL,
  "kind" text NOT NULL DEFAULT 'expense',
  "color" text,
  "icon" text,
  "created_at" timestamp with time zone NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS "categories_user_id_idx" ON "categories" ("user_id");

CREATE TABLE IF NOT EXISTS "account_snapshots" (
  "id" uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  "user_id" uuid NOT NULL REFERENCES "users"("id") ON DELETE CASCADE,
  "snapshot_at" timestamp with time zone NOT NULL DEFAULT now(),
  "note" text,
  "total_net_worth" numeric(14, 2) NOT NULL DEFAULT '0',
  "accounts_data" jsonb NOT NULL DEFAULT '[]'::jsonb
);
CREATE INDEX IF NOT EXISTS "account_snapshots_user_id_idx" ON "account_snapshots" ("user_id");
