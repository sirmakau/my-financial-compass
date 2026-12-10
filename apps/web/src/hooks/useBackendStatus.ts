import { useEffect, useState } from "react";
import { api, ApiError } from "@/lib/api";

export type BackendStatus = "online" | "offline" | "degraded" | "checking";

const PING_INTERVAL_MS = 25_000;

async function ping(): Promise<BackendStatus> {
  if (typeof navigator !== "undefined" && navigator.onLine === false) return "offline";
  try {
    // The API root answers { status: "ready" } without needing auth.
    await api("/", { auth: false });
    return "online";
  } catch (err) {
    if (err instanceof ApiError) return "degraded";
    const msg = (err as Error).message ?? "";
    if (/abort|network|fetch/i.test(msg)) return "offline";
    return "degraded";
  }
}

export function useBackendStatus() {
  const [status, setStatus] = useState<BackendStatus>("checking");

  useEffect(() => {
    let alive = true;
    let timer: ReturnType<typeof setTimeout>;

    const check = async () => {
      const s = await ping();
      if (!alive) return;
      setStatus(s);
      timer = setTimeout(check, PING_INTERVAL_MS);
    };

    const onOnline = () => check();
    const onOffline = () => setStatus("offline");

    window.addEventListener("online", onOnline);
    window.addEventListener("offline", onOffline);
    check();

    return () => {
      alive = false;
      clearTimeout(timer);
      window.removeEventListener("online", onOnline);
      window.removeEventListener("offline", onOffline);
    };
  }, []);

  return status;
}
