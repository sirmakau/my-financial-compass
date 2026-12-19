/**
 * Applies the SQL migrations in drizzle/migrations to the Neon database in
 * order, recording what ran in public._app_migrations.
 *
 * Runs directly through @neondatabase/serverless so it does not depend on
 * drizzle-kit, which refuses to run against drizzle-orm 0.45.
 *
 *   node scripts/migrate.mjs            # apply
 *   node scripts/migrate.mjs --dry-run  # show the plan only
 */
import { readdir, readFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";
import dns from "node:dns";
import { config } from "dotenv";
import { neon } from "@neondatabase/serverless";

// Avoid IPv6 ENETUNREACH on hosts without an IPv6 route (Neon is dual-stack).
dns.setDefaultResultOrder("ipv4first");

const here = path.dirname(fileURLToPath(import.meta.url));
const serverDir = path.resolve(here, "..");
config({ path: path.resolve(serverDir, "../.env") });
config({ path: path.resolve(serverDir, ".env"), override: true });

const dryRun = process.argv.includes("--dry-run");
if (!process.env.DATABASE_URL) {
  console.error("DATABASE_URL is not set");
  process.exit(1);
}

const migrationsDir = path.join(serverDir, "drizzle", "migrations");
const files = (await readdir(migrationsDir)).filter((f) => f.endsWith(".sql")).sort();

// These predate the tracker; a database that already has `users` ran them.
const LEGACY = new Set([
  "0000_account_snapshots.sql",
  "0001_sms_inbox_and_keys.sql",
  "0002_fuliza_mirror_mpesa.sql",
  "0003_slippery_scalphunter.sql",
  "0004_fearless_vargas.sql",
  "0005_lean_umar.sql",
]);

const sql = neon(process.env.DATABASE_URL);

/**
 * Splits a .sql file into statements. Tracks single quotes, double quotes and
 * dollar-quoted blocks so function bodies are not cut in half.
 */
const splitStatements = (text) => {
  const statements = [];
  let current = "";
  let inSingle = false;
  let inDouble = false;
  let dollarTag = null;

  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    const rest = text.slice(i);

    if (dollarTag) {
      if (rest.startsWith(dollarTag)) {
        current += dollarTag;
        i += dollarTag.length - 1;
        dollarTag = null;
      } else {
        current += ch;
      }
      continue;
    }

    if (!inSingle && !inDouble && ch === "$") {
      const match = rest.match(/^\$[A-Za-z_]*\$/);
      if (match) {
        dollarTag = match[0];
        current += dollarTag;
        i += dollarTag.length - 1;
        continue;
      }
    }

    // Line comments may contain semicolons; consume them whole.
    if (!inSingle && !inDouble && ch === "-" && text[i + 1] === "-") {
      const newline = text.indexOf("\n", i);
      const end = newline === -1 ? text.length : newline;
      current += text.slice(i, end);
      i = end - 1;
      continue;
    }

    if (ch === "'" && !inDouble) inSingle = !inSingle;
    else if (ch === '"' && !inSingle) inDouble = !inDouble;

    if (ch === ";" && !inSingle && !inDouble) {
      if (current.trim()) statements.push(current.trim());
      current = "";
      continue;
    }

    current += ch;
  }

  if (current.trim()) statements.push(current.trim());
  return statements;
};

const ensureTracker = async () => {
  await sql.query(`
    CREATE TABLE IF NOT EXISTS public._app_migrations (
      filename text PRIMARY KEY,
      applied_at timestamp with time zone NOT NULL DEFAULT now()
    )`);
};

const applied = async () => {
  const rows = await sql.query("SELECT filename FROM public._app_migrations");
  return new Set(rows.map((r) => r.filename));
};

await ensureTracker();
const done = await applied();

const usersExists = await sql.query("SELECT to_regclass('public.users') AS t");
if (usersExists[0]?.t && done.size === 0) {
  for (const file of LEGACY) {
    if (!dryRun) {
      await sql.query("INSERT INTO public._app_migrations (filename) VALUES ($1) ON CONFLICT DO NOTHING", [file]);
    }
    done.add(file);
    console.log(`baseline  ${file}`);
  }
}

const pending = files.filter((f) => !done.has(f));
if (pending.length === 0) {
  console.log("Database is up to date.");
  process.exit(0);
}

for (const file of pending) {
  const text = await readFile(path.join(migrationsDir, file), "utf8");
  if (dryRun) {
    console.log(`would apply  ${file}`);
    continue;
  }
  console.log(`applying  ${file}`);
  for (const statement of splitStatements(text)) {
    await sql.query(statement);
  }
  await sql.query("INSERT INTO public._app_migrations (filename) VALUES ($1)", [file]);
}

console.log(dryRun ? `Plan: ${pending.length} pending migration(s).` : "Done.");
