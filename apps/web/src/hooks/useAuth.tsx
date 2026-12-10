import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { api, tokens, type ApiUser } from "@/lib/api";

interface SessionPayload {
  user: ApiUser;
  accessToken: string;
  refreshToken: string;
}

interface VerificationRequired {
  verificationRequired: true;
  email: string;
  expiresInMinutes: number;
}

type RegisterOutcome = { verificationRequired: false } | VerificationRequired;

interface AuthCtx {
  /** Kept for existing consumers that only check whether someone is signed in. */
  session: { user: ApiUser } | null;
  user: ApiUser | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string) => Promise<RegisterOutcome>;
  verifyEmail: (email: string, code: string) => Promise<void>;
  resendVerification: (email: string) => Promise<void>;
  signOut: () => Promise<void>;
}

const Ctx = createContext<AuthCtx | undefined>(undefined);

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<ApiUser | null>(() => tokens.user());
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const sync = () => setUser(tokens.user());
    window.addEventListener("auth:change", sync);
    window.addEventListener("storage", sync);

    // Restore the profile if a token pair survived a reload.
    if (tokens.access()) {
      api<{ user: ApiUser }>("/auth/me")
        .then((data) => {
          tokens.save(tokens.access()!, tokens.refresh()!, data.user);
          setUser(data.user);
        })
        .catch(() => tokens.clear())
        .finally(() => setLoading(false));
    } else {
      setLoading(false);
    }

    return () => {
      window.removeEventListener("auth:change", sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  const applySession = useCallback((data: SessionPayload) => {
    tokens.save(data.accessToken, data.refreshToken, data.user);
    setUser(data.user);
  }, []);

  const login = useCallback(
    async (email: string, password: string) => {
      const data = await api<SessionPayload>("/auth/login", {
        method: "POST",
        body: { email, password },
        auth: false,
      });
      applySession(data);
    },
    [applySession],
  );

  const register = useCallback(async (email: string, password: string): Promise<RegisterOutcome> => {
    const data = await api<SessionPayload & Partial<VerificationRequired>>("/auth/register", {
      method: "POST",
      body: { email, password },
      auth: false,
    });
    if (data.verificationRequired) {
      return data as VerificationRequired;
    }
    applySession(data as SessionPayload);
    return { verificationRequired: false };
  }, [applySession]);

  const verifyEmail = useCallback(
    async (email: string, code: string) => {
      const data = await api<SessionPayload>("/auth/verify-email", {
        method: "POST",
        body: { email, code },
        auth: false,
      });
      applySession(data);
    },
    [applySession],
  );

  const resendVerification = useCallback(async (email: string) => {
    await api("/auth/resend-verification", { method: "POST", body: { email }, auth: false });
  }, []);

  const signOut = useCallback(async () => {
    const refreshToken = tokens.refresh();
    tokens.clear();
    setUser(null);
    if (refreshToken) {
      await api("/auth/logout", { method: "POST", body: { refreshToken }, auth: false }).catch(() => {
        /* signing out locally is enough */
      });
    }
  }, []);

  return (
    <Ctx.Provider
      value={{
        session: user ? { user } : null,
        user,
        loading,
        login,
        register,
        verifyEmail,
        resendVerification,
        signOut,
      }}
    >
      {children}
    </Ctx.Provider>
  );
};

export const useAuth = () => {
  const value = useContext(Ctx);
  if (!value) throw new Error("useAuth must be used within AuthProvider");
  return value;
};
