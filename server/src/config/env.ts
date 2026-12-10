import path from "node:path";
import { fileURLToPath } from "node:url";
import { config as loadEnv } from "dotenv";
import { z } from "zod";

// The repository keeps a single .env at the workspace root so the web app and
// the server read the same configuration. A server-local .env may override it.
const moduleDir = path.dirname(fileURLToPath(import.meta.url));
const rootEnvPath = path.resolve(moduleDir, "../../../.env");
const serverEnvPath = path.resolve(moduleDir, "../../.env");

loadEnv({ path: [rootEnvPath, serverEnvPath], override: true });

const envSchema = z.object({
  NODE_ENV: z.enum(["development", "test", "production"]).default("development"),
  PORT: z.coerce.number().int().positive().default(3001),
  DATABASE_URL: z.string().url().optional(),
  CORS_ORIGIN: z.string().default("http://localhost:8080"),
  APP_BASE_URL: z.string().url().default("http://localhost:3001"),
  JWT_ACCESS_SECRET: z.string().min(16).optional(),
  JWT_REFRESH_SECRET: z.string().min(16).optional(),
  AUTH_ACCESS_TTL_SECONDS: z.coerce.number().int().positive().default(900),
  AUTH_REFRESH_TTL_DAYS: z.coerce.number().int().positive().default(30),
  // Signup verification. Enforced whenever Resend is configured; left off so
  // local development and tests do not need an email provider.
  AUTH_REQUIRE_EMAIL_VERIFICATION: z
    .enum(["true", "false"])
    .optional()
    .transform((value) => (value === undefined ? undefined : value === "true")),
  AUTH_CODE_TTL_MINUTES: z.coerce.number().int().positive().default(15),
  AUTH_CODE_MAX_ATTEMPTS: z.coerce.number().int().positive().default(5),
  AUTH_CODE_RESEND_SECONDS: z.coerce.number().int().positive().default(60),
  RESEND_API_KEY: z.string().optional(),
  RESEND_FROM_EMAIL: z.string().optional(),
  WEBHOOK_SECRET: z.string().optional(),
});

const parsed = envSchema.safeParse(process.env);

if (!parsed.success) {
  console.error("Invalid environment configuration", z.treeifyError(parsed.error));
  process.exit(1);
}

export const env = parsed.data;
