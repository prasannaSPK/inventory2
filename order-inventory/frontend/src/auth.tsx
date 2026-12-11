import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError, rawRequest, request, type RequestOptions } from './api';
import type { TokenResponse, User } from './types';

interface AuthState {
  user: User | null;
  token: string | null;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  /** Authenticated request; transparently refreshes the access token once on 401. */
  api: <T>(path: string, opts?: Omit<RequestOptions, 'token'>) => Promise<T>;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  // Access token is kept in memory only; the refresh token lives in an HttpOnly cookie.
  const [token, setToken] = useState<string | null>(null);
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);

  const refresh = useCallback(async (): Promise<string | null> => {
    const r = await rawRequest<TokenResponse>('/api/auth/refresh', { method: 'POST' }).catch(() => null);
    if (r && r.status === 200) {
      setToken(r.data.accessToken);
      setUser(r.data.user);
      return r.data.accessToken;
    }
    setToken(null);
    setUser(null);
    return null;
  }, []);

  useEffect(() => { refresh().finally(() => setReady(true)); }, [refresh]);

  const login = useCallback(async (email: string, password: string) => {
    const r = await request<TokenResponse>('/api/auth/login', { method: 'POST', body: { email, password } });
    setToken(r.accessToken);
    setUser(r.user);
  }, []);

  const logout = useCallback(async () => {
    await rawRequest('/api/auth/logout', { method: 'POST' }).catch(() => undefined);
    setToken(null);
    setUser(null);
  }, []);

  const api = useCallback(async <T,>(path: string, opts: Omit<RequestOptions, 'token'> = {}) => {
    try {
      return await request<T>(path, { ...opts, token });
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        const fresh = await refresh();
        if (fresh) return request<T>(path, { ...opts, token: fresh });
      }
      throw e;
    }
  }, [token, refresh]);

  const value = useMemo(() => ({ user, token, login, logout, api }), [user, token, login, logout, api]);
  if (!ready) return <div className="container muted">Loading…</div>;
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
