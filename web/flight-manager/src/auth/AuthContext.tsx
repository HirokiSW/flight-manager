import { useEffect, useState } from 'react';
import type { ReactNode } from 'react';
import { useNavigate } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { getMe, loginRequest } from '../api/auth';
import { ApiRequestError, setUnauthorizedHandler } from '../api/client';
import type { LoginRequest, MeResponse } from '../api/types';
import { clearTrip } from '../features/search/searchTrip';
import { clearToken, getToken, setToken } from './token';
import { AuthContext } from './useAuth';

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<MeResponse | null>(null);
  const [isRestoring, setIsRestoring] = useState(() => getToken() !== null);
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  useEffect(() => {
    setUnauthorizedHandler(() => {
      clearToken();
      queryClient.clear();
      setUser(null);
      const from = window.location.pathname + window.location.search;
      navigate('/login', { replace: true, state: { from, expired: true } });
    });

    return () => {
      setUnauthorizedHandler(null);
    };
  }, [navigate, queryClient]);

  useEffect(() => {
    if (!getToken()) {
      return;
    }

    let cancelled = false;

    getMe()
      .then((me) => {
        if (!cancelled) {
          setUser(me);
        }
      })
      .catch((error: unknown) => {
        if (cancelled) {
          return;
        }
        setUser(null);
        if (!(error instanceof ApiRequestError && error.status === 401)) {
          clearToken();
        }
      })
      .finally(() => {
        if (!cancelled) {
          setIsRestoring(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  async function signIn(credentials: LoginRequest): Promise<void> {
    const response = await loginRequest(credentials);
    queryClient.clear();
    setToken(response.token);
    try {
      const me = await getMe();
      setUser(me);
    } catch (error) {
      clearToken();
      throw error;
    }
  }

  function signOut(): void {
    clearToken();
    clearTrip();
    queryClient.clear();
    setUser(null);
    navigate('/login', { replace: true });
  }

  return (
    <AuthContext.Provider value={{ user, isRestoring, signIn, signOut }}>
      {children}
    </AuthContext.Provider>
  );
}
