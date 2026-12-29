import { createContext, useContext } from 'react';
import type { LoginRequest, MeResponse } from '../api/types';

export interface AuthContextValue {
  user: MeResponse | null;
  isRestoring: boolean;
  signIn: (credentials: LoginRequest) => Promise<void>;
  signOut: () => void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext);
  if (value === null) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return value;
}
