import dns from "node:dns";
import { createApp } from "./app.js";
import { env } from "./config/env.js";

// Prefer IPv4 for outbound connections. On hosts without an IPv6 route, Neon's
// dual-stack endpoint resolves to IPv6 first and every query fails with
// ENETUNREACH, which made the local API return 503 to the browser and app.
dns.setDefaultResultOrder("ipv4first");

const app = createApp();

const server = app.listen(env.PORT, () => {
  console.log(`API listening on port ${env.PORT} (${env.NODE_ENV})`);
  if (!env.DATABASE_URL) {
    console.warn("DATABASE_URL is not set; database-backed endpoints are unavailable.");
  }
});

for (const signal of ["SIGINT", "SIGTERM"] as const) {
  process.on(signal, () => {
    server.close(() => process.exit(0));
  });
}
