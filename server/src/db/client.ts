import { neon } from "@neondatabase/serverless";
import { drizzle } from "drizzle-orm/neon-http";
import { env } from "../config/env.js";

/**
 * Database access is configured lazily: a missing DATABASE_URL keeps the
 * process bootable for local frontend work while /health reports the database
 * as "not_configured" instead of pretending to be connected.
 */
export const sql = env.DATABASE_URL ? neon(env.DATABASE_URL) : null;

export const db = sql ? drizzle(sql) : null;
