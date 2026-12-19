"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { api, ApiError, errorMessage } from "@/lib/api";
import type { AuthUser, RoleName } from "@/lib/types";

interface AuthContextValue {
  user: AuthUser | null;
  loading: boolean;
  /** Set when the session check failed for a reason other than "not signed in". */
  serverError: string | null;
  retry: () => void;
  login: (email: string, password: string) => Promise<AuthUser>;
  logout: () => Promise<void>;
  hasRole: (role: RoleName) => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [loading, setLoading] = useState(true);
  const [serverError, setServerError] = useState<string | null>(null);

  const checkSession = useCallback(() => {
    setLoading(true);
    api
      .get<AuthUser>("/api/auth/me")
      .then((me) => {
        setUser(me);
        setServerError(null);
      })
      .catch((err) => {
        setUser(null);
        // 401 simply means "not signed in". Anything else is a server/connectivity problem
        // that the login page shows to the user instead of failing silently.
        setServerError(err instanceof ApiError && err.status === 401 ? null : errorMessage(err));
      })
      .finally(() => setLoading(false));
  }, []);

  useEffect(checkSession, [checkSession]);

  const login = useCallback(async (email: string, password: string) => {
    const me = await api.post<AuthUser>("/api/auth/login", { email, password });
    setUser(me);
    setServerError(null);
    return me;
  }, []);

  const logout = useCallback(async () => {
    try {
      await api.post<void>("/api/auth/logout");
    } finally {
      setUser(null);
    }
  }, []);

  const hasRole = useCallback((role: RoleName) => !!user?.roles.includes(role), [user]);

  const value = useMemo(
    () => ({ user, loading, serverError, retry: checkSession, login, logout, hasRole }),
    [user, loading, serverError, checkSession, login, logout, hasRole],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
}
